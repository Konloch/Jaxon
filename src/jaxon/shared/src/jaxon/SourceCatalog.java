package jaxon;

import java.nio.charset.StandardCharsets;
import java.io.*;
import java.util.*;

/**
 * @author Konloch
 * @since 12/10/2026
 */
class SourceCatalog
{
	static class Pin
	{
		String name, version;

		Pin(String name, String version)
		{
			this.name = name;
			this.version = version;
		}
	}

	static class Release
	{
		String name, version, key;
		String source, sha256;
		List<Pin> dependencies = new ArrayList<>(0);
		File root;
	}

	private static class Releases
	{
		final Map<String, Release> versions = new HashMap<>();
		Release latest;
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

		if (published && (latest || !index.isFile()))
			refresh();
		else
			read();
	}

	private SourceCatalog(File index) throws IOException
	{
		this.index = index;
		read();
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

	private void refresh() throws IOException
	{
		fetched = true;
		File stage = new File(index.getParentFile(), ".package-list-" + Host.processId() + ".tmp");
		if(!stage.createNewFile())
			throw new IOException("Cannot stage the source catalog");

		try
		{
			System.out.println("Downloading " + CATALOG);
			PackageDownload.fetch("catalog", CATALOG, stage);
			SourceCatalog updated = new SourceCatalog(stage);
			if(!Host.replace(stage, index))
				throw new IOException("Cannot update the cached source catalog");

			packages = updated.packages;
		}
		finally
		{
			stage.delete();
		}
	}

	private void read() throws IOException
	{
		byte[] data = new HostIO().readFile(index.getPath());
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
			Set<String> dependencies = new HashSet<>();
			for(int i = start; i <= lines.length(); i++)
				if(i == lines.length() || lines.charAt(i) == '\n' || lines.charAt(i) == '\r')
				{
					current = readLine(trim(lines.substring(start, i)), current, dependencies);

					if(i + 1 < lines.length() && lines.charAt(i) == '\r' && lines.charAt(i + 1) == '\n')
						i++;

					start = i + 1;
					number++;
				}

			if(current != null)
				Collections.reverse(current.dependencies);
		}
		catch (IOException e)
		{
			throw new IOException(index.getPath() + " line " + number + ": " + e.getMessage());
		}

		if(packages.isEmpty())
			throw new IOException("No releases in " + index.getPath());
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

		return new File(root, "package.list");
	}

	static boolean remote(String name, String version, String source)
	{
		boolean sdk = ProjectBuild.targetName(name) != null || name.equals("shared") || name.equals("jdk");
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

	private Release readLine(String line, Release current, Set<String> dependencies) throws IOException
	{
		if(line.length() == 0 || line.startsWith("#"))
			return current;

		int cut = line.indexOf('=');
		if(cut <= 0)
			throw new IOException("Expected name=version=source or dependency=version");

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
		release.source = trim(rest.substring(cut + 1));
		if(release.source.length() == 0)
			throw new IOException("Missing source for " + name);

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
			refresh();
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

	Release lookup(String name, String version)
	{
		Releases releases = packages.get(name);
		if(releases == null)
			return null;

		return version == null ? releases.latest : releases.versions.get(version);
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

	private static String checkoutPath(File directory, String source)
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

		path = path.substring(PROJECTS.length());
		String old = "application/standard-library", moved = "libraries/standard-library";

		if ((path.equals(old) || path.startsWith(old + "/")) && new File(directory, moved).isDirectory())
			return moved + path.substring(old.length());

		return path;
	}

	private File checkoutDirectory(Release release) throws IOException
	{
		if (published)
			return null;

		File directory = index.toPath().toRealPath().toFile().getParentFile();
		if (!directory.getName().equals("community-projects"))
			return null;

		String path = checkoutPath(directory, release.source);
		if (path == null)
			return null;

		// A checkout holds one revision of a directory shared by multiple package versions.
		Releases releases = packages.get(release.name);
		if (releases != null)
			for (Release other : releases.versions.values())
				if (newer(other.version, release.version) && !other.source.equals(release.source) &&
						path.equals(checkoutPath(directory, other.source)))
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
