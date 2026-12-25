package jaxon;

import jaxon.project.Sha256;
import java.nio.charset.StandardCharsets;
import java.io.*;
import java.util.*;

/**
 * @author Konloch
 * @since 12/10/2026
 */
class SourceCatalog
{
	static final int MAX_CATALOG_SIZE = 32 << 20;

	static class Pin
	{
		String name, version, source;

		Pin(String name, String version)
		{
			this.name = name;
			this.version = version;
		}
	}

	static class Release
	{
		String name, version, minimum, key;
		String source, sha256;
		boolean pinned;
		List<Pin> dependencies = new ArrayList<>(0);
		File root;
	}

	private static class Releases
	{
		final Map<String, Release> versions = new HashMap<>();
		Release latest, compatible;
	}

	final File index;
	private Map<String, Releases> packages = new HashMap<>();
	boolean published;
	private boolean fetched;

	SourceCatalog(boolean latest) throws IOException
	{
		File local = locate(null);

		if (!local.isFile() && Host.environment("JAXON_REGISTRY") == null)
		{
			published = true;
			local = remoteCatalog();
		}

		index = local;

		if(!published)
			read();
		else if(latest || !index.isFile())
			refresh(true);
		else if(!readCached())
			refresh(false);
	}

	private SourceCatalog(File index) throws IOException
	{
		this.index = index;
		read();
	}

	private SourceCatalog(File index, byte[] data) throws IOException
	{
		this.index = index;
		read(data);
	}

	static SourceCatalog project(File root) throws IOException
	{
		File index = locate(root);
		return index.isFile() ? new SourceCatalog(index) : null;
	}

	private static File checkout(File root) throws IOException
	{
		File directory = root == null ? new File(".") : root;
		for (File parent = directory.toPath().toRealPath().toFile(); parent != null; parent = parent.getParentFile())
		{
			File list = new File(parent, "community-projects/package.list");
			if (list.isFile())
				return list;
		}

		return null;
	}

	private static String digest(byte[] data)
	{
		Sha256 hash = new Sha256();
		hash.update(data, 0, data.length);
		return SourceRepository.hex(hash.digest());
	}

	private static boolean validTag(String tag)
	{
		int start = tag.startsWith("W/") ? 2 : 0;
		if(tag.length() < start + 2 || tag.length() > 512 || tag.charAt(start) != '"' || !tag.endsWith("\""))
			return false;

		for(int i = start + 1; i < tag.length() - 1; i++)
		{
			char c = tag.charAt(i);
			if(c < 33 || c > 126 || c == '"')
				return false;
		}

		return true;
	}

	private static String cachedTag(File metadata, byte[] data)
	{
		if(data == null || !metadata.isFile() || metadata.length() > 577)
			return null;

		try
		{
			String record = ProjectBuild.read(metadata.getPath());

			// An interrupted or concurrent refresh can leave a tag for different bytes.
			if(record.startsWith(digest(data) + " "))
			{
				String tag = record.substring(65);
				if(validTag(tag))
					return tag;
			}
		}
		catch (IOException ignored) {}
		catch (IllegalArgumentException ignored) {}

		return null;
	}

	private boolean readCached() throws IOException
	{
		Host.checkPath(index);
		if(index.length() > MAX_CATALOG_SIZE)
			return false;

		byte[] data = new HostIO().readFile(index.getPath());
		File metadata = new File(index.getParentFile(), index.getName() + ".etag");

		if(metadata.isFile() && metadata.length() > 0 && cachedTag(metadata, data) == null)
			return false;

		try
		{
			read(data);
			return true;
		}
		catch (IOException invalid)
		{
			packages.clear();
			return false;
		}
	}

	private void refresh(boolean revalidate) throws IOException
	{
		fetched = true;
		Host.checkPath(index);
		File metadata = new File(index.getParentFile(), index.getName() + ".etag");
		byte[] cached = null;
		if(revalidate && index.isFile() && metadata.isFile() && index.length() <= MAX_CATALOG_SIZE)
			cached = new HostIO().readFile(index.getPath());

		String tag = cachedTag(metadata, cached);
		File stage = new File(index.getParentFile(), ".package-list-" + Host.processId() + ".tmp");
		if(!stage.createNewFile())
			throw new IOException("Cannot stage the source catalog");

		try
		{
			System.out.println((tag == null ? "Downloading " : "Checking ") + CATALOG);
			String etag = PackageDownload.catalog(stage, tag);

			if(etag == null)
			{
				packages = new SourceCatalog(index, cached).packages;
				return;
			}

			byte[] data = new HostIO().readFile(stage.getPath());
			SourceCatalog updated = new SourceCatalog(stage, data);

			if(!Host.replace(stage, index))
				throw new IOException("Cannot update the cached source catalog");

			packages = updated.packages;

			// A successful response without an ETag invalidates any previous validator.
			try
			{
				boolean valid = validTag(etag);
				if((valid || metadata.isFile()) && stage.createNewFile())
				{
					DeployFiles.write(stage, valid ? digest(data) + " " + etag : "");
					Host.checkPath(metadata);
					Host.replace(stage, metadata);
				}
			}
			catch (IOException ignored) {}
		}
		finally
		{
			stage.delete();
		}
	}

	private void read() throws IOException
	{
		read(new HostIO().readFile(index.getPath()));
	}

	private void read(byte[] data) throws IOException
	{
		if(data == null)
			throw new IOException("Cannot read local package.list at " + index.getPath() + ". Set JAXON_REGISTRY to its path.");

		String lines = "";
		try
		{
			lines = HostIO.decodeUTF8(data);
		}
		catch (IllegalArgumentException e)
		{
			throw new IOException(index.getPath() + ": " + e.getMessage());
		}

		int start = lines.length() > 0 && lines.charAt(0) == 0xFEFF ? 1 : 0;
		int number = 1;

		try
		{
			Release current = null;
			Section section = new Section();
			Set<String> dependencies = new HashSet<>();
			for(int i = start; i <= lines.length(); i++)
				if(i == lines.length() || lines.charAt(i) == '\n' || lines.charAt(i) == '\r')
				{
					String line = trim(lines.substring(start, i));

					if(line.startsWith("[") || section.name != null)
						readSection(line, section);
					else
						current = readLine(line, current, dependencies);

					if(i + 1 < lines.length() && lines.charAt(i) == '\r' && lines.charAt(i + 1) == '\n')
						i++;

					start = i + 1;
					number++;
				}

			section.finish();

			if(current != null)
				Collections.reverse(current.dependencies);
		}
		catch (IOException e)
		{
			throw new IOException(index.getPath() + " line " + number + ": " + e.getMessage());
		}

		if(packages.isEmpty())
			throw new IOException("No releases in " + index.getPath());

		resolveMinimums();

		String compiler = Host.version();
		for(Releases releases : packages.values())
			for(Release release : releases.versions.values())
				if(!newer(release.minimum, compiler) && (releases.compatible == null || newer(release.version, releases.compatible.version)))
					releases.compatible = release;
	}

	private void resolveMinimums()
	{
		Map<Release, List<Release>> dependents = new HashMap<>();
		for(Releases releases : packages.values())
			for(Release release : releases.versions.values())
				for(Pin pin : release.dependencies)
				{
					Releases versions = packages.get(pin.name);
					Release dependency = versions == null ? null : versions.versions.get(pin.version);

					if(dependency == null)
						continue;

					List<Release> users = dependents.get(dependency);
					if(users == null)
					{
						users = new ArrayList<>(1);
						dependents.put(dependency, users);
					}

					users.add(release);
				}

		if(dependents.isEmpty())
			return;

		// Propagate the highest requirement first so each dependency edge is visited once.
		List<Release> roots = new ArrayList<>(dependents.keySet());
		Collections.sort(roots, new Comparator<Release>()
		{
			@Override
			public int compare(Release a, Release b)
			{
				if(a.minimum.equals(b.minimum))
					return 0;

				return newer(a.minimum, b.minimum) ? -1 : 1;
			}
		});

		ArrayDeque<Release> pending = new ArrayDeque<>();
		for(Release root : roots)
		{
			pending.addLast(root);
			while(!pending.isEmpty())
			{
				Release dependency = pending.removeFirst();
				List<Release> users = dependents.remove(dependency);

				if(users == null)
					continue;

				for(Release release : users)
					if(newer(dependency.minimum, release.minimum))
					{
						release.minimum = dependency.minimum;
						pending.addLast(release);
					}
			}
		}
	}

	static final String CATALOG = "https://raw.githubusercontent.com/Konloch/Jaxon/master/community-projects/package.list";
	private static final String TREE = "https://github.com/Konloch/Jaxon/tree/";
	private static final String PROJECTS = "/community-projects/";

	private static File remoteCatalog() throws IOException
	{
		String path = Host.environment("JAXON_REPOSITORY");
		File root = path == null ? new File(Host.home(), ".jaxon/repository") : new File(path);
		Host.checkPath(root);
		if(!root.isDirectory() && !root.mkdirs() && !root.isDirectory())
			throw new IOException("Cannot create the source cache");

		return new File(root, "package-v2.list");
	}

	static boolean remote(String name, String version, String source)
	{
		boolean sdk = ProjectBuild.targetName(name) != null || shared(name) || name.equals("jdk");
		if(!source.startsWith(sdk ? "https://github.com/Konloch/Jaxon/" : "https://github.com/") || source.indexOf("..") >= 0)
			return false;

		return source.indexOf("/tree/") >= 0 || (source.indexOf("/releases/download/") >= 0 &&
				source.endsWith("/" + name + '-' + version + ".zip"));
	}

	private static File locate(File root) throws IOException
	{
		String path = Host.environment("JAXON_REGISTRY");
		if(path != null)
			return path.startsWith("file:") ? SourceRepository.fileUri(path) : new File(path);

		File project = checkout(root);
		if(project != null)
			return project;

		File exe = Host.executable();
		if(exe == null)
			throw new IOException("Cannot locate package.list. Set JAXON_REGISTRY to its path.");

		File home = exe.getParentFile();
		File list = new File(home, "package.list");
		if(list.isFile())
			return list;

		File parent = home.getParentFile();
		if(parent != null)
		{
			File portable = new File(parent, "registry/package.list");
			if(portable.isFile())
				return portable;
		}

		project = checkout(home);
		return project == null ? list : project;
	}

	static String trim(String text)
	{
		int first = 0, last = text.length();
		while(first < last && text.charAt(first) <= ' ')
			first++;

		while(last > first && text.charAt(last - 1) <= ' ')
			last--;

		return text.substring(first, last);
	}

	static void checkName(String name) throws IOException
	{
		for(int i = 0; i < name.length(); i++)
		{
			char c = name.charAt(i);
			boolean letter = c >= 'a' && c <= 'z', number = c >= '0' && c <= '9';
			boolean separator = i > 0 && (c == '.' || c == '_' || c == '-');

			if(!letter && !number && !separator)
				throw new IOException("Invalid package name: " + name);
		}

		String base = name.indexOf('.') < 0 ? name : name.substring(0, name.indexOf('.'));
		if(name.length() == 0 || name.endsWith(".") || base.equals("con") || base.equals("nul") ||
				base.equals("prn") || base.equals("aux") || (base.length() == 4 && (base.startsWith("com") || base.startsWith("lpt")) &&
				base.charAt(3) >= '1' && base.charAt(3) <= '9'))
			throw new IOException("Invalid package name: " + name);
	}

	static void checkVersion(String value) throws IOException
	{
		int parts = 0, digits = 0;
		for(int i = 0; i <= value.length(); i++)
		{
			if(i == value.length() || value.charAt(i) == '.')
			{
				if(digits == 0 || (digits > 1 && value.charAt(i - digits) == '0'))
					break;

				parts++;
				if(i == value.length() && parts == 3)
					return;

				digits = 0;
			}
			else if(value.charAt(i) >= '0' && value.charAt(i) <= '9')
				digits++;
			else
				break;
		}

		throw new IOException("Expected major.minor.patch: " + value);
	}

	private static class Section
	{
		String name, path;
		boolean hasRelease;

		void finish() throws IOException
		{
			if(name != null && !hasRelease)
				throw new IOException("No releases for " + name);
		}
	}

	static void checkCommit(String commit) throws IOException
	{
		if(commit.length() != 40)
			throw new IOException("Expected a full commit ID: " + commit);

		for(int i = 0; i < commit.length(); i++)
		{
			char c = commit.charAt(i);
			if((c < '0' || c > '9') && (c < 'a' || c > 'f'))
				throw new IOException("Invalid commit: " + commit);
		}
	}

	private void readSection(String line, Section section) throws IOException
	{
		if(line.length() == 0 || line.startsWith("#"))
			return;

		if(line.startsWith("["))
		{
			section.finish();

			if(!line.endsWith("]"))
				throw new IOException("Invalid package section: " + line);

			section.name = trim(line.substring(1, line.length() - 1));
			checkName(section.name);
			section.path = null;
			section.hasRelease = false;
			return;
		}

		int cut = line.indexOf('=');
		if(cut >= 0)
		{
			if(section.path != null || !trim(line.substring(0, cut)).equals("path"))
				throw new IOException("Expected one path per package");

			String path = trim(line.substring(cut + 1));
			int start = 0;
			for(int i = 0; i <= path.length(); i++)
				if(i == path.length() || path.charAt(i) == '/')
				{
					checkName(path.substring(start, i));
					start = i + 1;
				}

			section.path = path;
			return;
		}

		if(section.path == null)
			throw new IOException("Missing path for " + section.name);

		String[] fields = new String[4];
		int count = 0, start = 0;
		for(int i = 0; i <= line.length(); i++)
			if(i == line.length() || line.charAt(i) == '|')
			{
				String field = trim(line.substring(start, i));

				if(count == fields.length || field.length() == 0)
					throw new IOException("Invalid release: " + line);

				fields[count++] = field;
				start = i + 1;
			}

		if(count < 2)
			throw new IOException("Expected version | commit");

		String version = fields[0], minimum = count == 4 ? fields[1] : version;
		String commit = fields[count - 1];
		checkCommit(commit);
		Release release = addRelease(section.name, version, minimum, TREE + commit + PROJECTS + section.path);
		section.hasRelease = true;

		if(count > 2)
			readDependencies(release, fields[count - 2]);
	}

	private static void readDependencies(Release release, String text) throws IOException
	{
		if(text.equals("-"))
			return;

		Set<String> names = new HashSet<>();
		int start = 0;
		for(int i = 0; i <= text.length(); i++)
			if(i == text.length() || text.charAt(i) <= ' ')
			{
				if(i > start)
				{
					String pin = text.substring(start, i);
					int at = pin.indexOf('@');
					String name = at < 0 ? pin : pin.substring(0, at);
					String version = at < 0 ? release.version : pin.substring(at + 1);
					checkName(name);
					checkVersion(version);

					if(!names.add(name))
						throw new IOException("Duplicate dependency: " + name);

					release.dependencies.add(new Pin(name, version));
				}

				start = i + 1;
			}
	}

	private Release readLine(String line, Release current, Set<String> dependencies) throws IOException
	{
		if(line.length() == 0 || line.startsWith("#"))
			return current;

		int cut = line.indexOf('=');
		if(cut <= 0)
			throw new IOException("Expected name=version=minimum=source or dependency=version");

		String name = trim(line.substring(0, cut)), rest = line.substring(cut + 1);
		cut = rest.indexOf('=');
		String version = trim(cut < 0 ? rest : rest.substring(0, cut));
		checkName(name);
		checkVersion(version);

		if(cut < 0)
		{
			if(current == null)
				throw new IOException("Dependency without a release: " + name);

			if(!dependencies.add(name))
				throw new IOException("Duplicate dependency: " + name);

			current.dependencies.add(new Pin(name, version));
			return current;
		}

		// Preserve the dependency order used by existing receipts and source scans.
		if(current != null)
			Collections.reverse(current.dependencies);

		dependencies.clear();
		rest = rest.substring(cut + 1);
		cut = rest.indexOf('=');
		if(cut < 0)
			throw new IOException("Expected name=version=minimum=source for " + name);

		return addRelease(name, version, trim(rest.substring(0, cut)), trim(rest.substring(cut + 1)));
	}

	private Release addRelease(String name, String version, String minimum, String source) throws IOException
	{
		checkVersion(version);
		checkVersion(minimum);

		if(source.length() == 0)
			throw new IOException("Missing source for " + name);

		Releases releases = packages.get(name);

		if(releases == null)
		{
			releases = new Releases();
			packages.put(name, releases);
		}
		else if(releases.versions.containsKey(version))
			throw new IOException("Duplicate release: " + name + " " + version);

		Release release = new Release();
		release.name = name;
		release.version = version;
		release.minimum = minimum;
		release.source = source;

		releases.versions.put(version, release);

		if(releases.latest == null || newer(version, releases.latest.version))
			releases.latest = release;

		return release;
	}

	List<String> search(String query)
	{
		List<String> matches = new ArrayList<>();
		for(String name : packages.keySet())
			if(name.indexOf(query) >= 0)
				matches.add(name);

		Collections.sort(matches);
		return matches;
	}

	Release find(String name, String version) throws IOException
	{
		Release result = lookup(name, version);
		if(result == null && published && !fetched)
		{
			refresh(true);
			result = lookup(name, version);
		}

		if(result == null)
		{
			String message = "Unknown package " + name;
			if(version != null)
				message += " " + version;
			throw new IOException(message + " in " + index.getPath());
		}

		return result;
	}

	static boolean shared(String name)
	{
		return name.equals("stdlib") || name.equals("shared") || name.equals("stdlib-shared");
	}

	private Releases releases(String name)
	{
		if (shared(name))
		{
			Releases sdk = packages.get("stdlib-shared");
			if (sdk != null && !name.equals("stdlib"))
				return sdk;

			if (packages.containsKey("stdlib"))
				return packages.get("stdlib");
		}
		else if (name.equals("windows") || name.equals("linux") || name.equals("macos") || name.equals("baremetal"))
		{
			Releases sdk = packages.get("stdlib-" + name);
			if (sdk != null)
				return sdk;

			if (name.equals("baremetal") && packages.containsKey("os-baremetal"))
				return packages.get("os-baremetal");
		}

		return packages.get(name);
	}

	Release latest(String name)
	{
		Releases releases = releases(name);
		return releases == null ? null : releases.latest;
	}

	static String requires(String name, String version, String minimum)
	{
		return name + " " + version + " requires Jaxon " + minimum + " or newer. You have " + Host.version() + ". Run jaxon upgrade.";
	}

	Release lookup(String name, String version) throws IOException
	{
		Releases releases = releases(name);
		if(releases == null)
			return null;

		Release release = version == null ? releases.compatible : releases.versions.get(version);

		if(version == null && release == null)
			throw new IOException(requires(name, releases.latest.version, releases.latest.minimum));

		if(release != null && newer(release.minimum, Host.version()))
			throw new IOException(requires(name, release.version, release.minimum));

		return release;
	}

	static boolean newer(String a, String b)
	{
		int i = 0, j = 0;
		while(i < a.length())
		{
			int end = i, other = j;
			while(end < a.length() && a.charAt(end) != '.')
				end++;

			while(other < b.length() && b.charAt(other) != '.')
				other++;

			if(end - i != other - j)
				return end - i > other - j;

			while(i < end)
			{
				if(a.charAt(i) != b.charAt(j))
					return a.charAt(i) > b.charAt(j);

				i++;
				j++;
			}

			i++;
			j++;
		}

		return false;
	}

	private static String checkoutPath(String source)
	{
		if (!source.startsWith(TREE))
			return null;

		String location = source.substring(TREE.length());
		int slash = location.indexOf('/');
		if (slash <= 0)
			return null;

		String path = location.substring(slash);
		if (!path.startsWith(PROJECTS))
			return null;

		// Published releases keep the directory name from their pinned commit.
		String relative = path.substring(PROJECTS.length());
		String previous = "libraries/standard-library/";

		if (relative.startsWith(previous))
			return "libraries/stdlib/" + relative.substring(previous.length());

		return relative;
	}

	private File checkoutDirectory(Release release) throws IOException
	{
		if (published)
			return null;

		File directory = index.toPath().toRealPath().toFile().getParentFile();
		if (!directory.getName().equals("community-projects"))
			return null;

		String path = checkoutPath(release.source);
		if (path == null)
			return null;

		// A checkout holds one revision of a directory shared by multiple package versions.
		Releases releases = packages.get(release.name);
		if (releases != null)
			for (Release other : releases.versions.values())
				if (newer(other.version, release.version) && !other.source.equals(release.source) &&
						path.equals(checkoutPath(other.source)))
					return null;

		File local = ProjectBuild.projectPath(directory, path);
		return local.isDirectory() ? local : null;
	}

	String sourceUri(Release release) throws IOException
	{
		String source = release.source;
		if (remote(release.name, release.version, source))
		{
			File local = checkoutDirectory(release);
			return local == null ? source : localUri(local);
		}

		if(published)
			throw new IOException("Invalid published source for " + release.name);

		return localUri(sourceDirectory(release));
	}

	File sourceDirectory(Release release) throws IOException
	{
		String source = release.source;
		if(source.startsWith("file:"))
			return SourceRepository.fileUri(source);

		if (source.indexOf(':') >= 0 || source.startsWith("/") || source.startsWith("\\"))
			throw new IOException("Expected a local release directory or file URI for " + release.name + ": " + source);

		return new File(index.getParentFile(), source);
	}

	static String localUri(File dir) throws IOException
	{
		String path = dir.toPath().toRealPath().toString().replace('\\', '/');
		StringBuilder uri = new StringBuilder(path.startsWith("//") ? "file:" : path.startsWith("/") ? "file://" : "file:///");
		encodePath(uri, path);

		if (!path.endsWith("/"))
			uri.append('/');

		return uri.toString();
	}

	static StringBuilder encodePath(StringBuilder uri, String path)
	{
		String hex = "0123456789ABCDEF";
		for(byte b : path.getBytes(StandardCharsets.UTF_8))
		{
			int c = b & 255;
			if((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || "/:-_.~!$&'()*+,;=@".indexOf((char) c) >= 0)
				uri.append((char) c);
			else
				uri.append('%').append(hex.charAt(c >>> 4)).append(hex.charAt(c & 15));
		}

		return uri;
	}
}
