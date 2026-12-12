package jaxon;

import jaxon.SourceCatalog.Pin;
import jaxon.SourceCatalog.Release;
import json.Json;
import yaml.Yaml;

import java.io.*;

/**
 * @author Konloch
 * @since 12/10/2026
 */
class Deploy
{
	private SourceCatalog catalog, projectCatalog;
	private final SourceRepository repository;
	private Release resolved;

	private Deploy(SourceCatalog catalog) throws IOException
	{
		this.catalog = catalog;
		repository = new SourceRepository();
	}

	static Deploy restore(String manifest, String target) throws IOException
	{
		DeployFiles files = new DeployFiles(null);

		try
		{
			if(!manifest.equals(files.originalYaml))
				throw new IOException("The project manifest changed during build. Retry with the current manifest.");

			Deploy resolver = new Deploy(null);
			resolver.install(new String[0], files, null, false, target);

			return resolver;
		}
		finally
		{
			files.close();
		}
	}

	static int run(String[] args)
	{
		try
		{
			boolean create = args[0].equals("new");
			String name = null;

			if(create)
			{
				if(args.length < 2)
					throw new IOException("Usage: jaxon new <project-name> [targets and libraries]");

				name = args[1];

				for (int i = 0; i < name.length(); i++)
					if (name.charAt(i) > 126)
						throw new IOException("Project names must use printable ASCII characters");

				if (name.length() == 0 || name.endsWith(".") || name.endsWith(" ") || ProjectBuild.badPathChar(name))
					throw new IOException("Use a single project folder name with printable ASCII characters");

				if(new File(name).exists())
					throw new IOException("Project folder already exists: " + name);
			}
			else
			{
				if(args.length != 2)
					throw new IOException("Usage: jaxon " + args[0] + " <library>");

				SourceCatalog.checkName(args[1]);
				if(ProjectBuild.targetName(args[1]) != null || args[1].equals("shared"))
					throw new IOException("Expected a library, got SDK: " + args[1]);

				if(!new File("jaxon.yaml").isFile())
					throw new IOException("Missing jaxon.yaml. Run this command inside a Jaxon project.");
			}

			boolean remove = args[0].equals("remove");
			String[] selections = selections(args, create ? 2 : 1);
			SourceCatalog catalog = create && SourceCatalog.local() ? new SourceCatalog() : null;

			//check the selections before creating project files
			for(String selection : selections)
			{
				String target = ProjectBuild.targetName(selection);
				if(selection.equals("shared"))
					throw new IOException("The target SDK selects shared. Use jaxon new MyApp windows to select Windows.");

				if(catalog != null)
					catalog.find(target == null ? selection : ProjectBuild.platform(target), null);
			}

			File stage = null;
			if(create)
			{
				stage = new File(".jaxon-new-" + Host.processId());
				if(!stage.mkdir())
					throw new IOException("Could not create project staging folder");
			}

			try
			{
				java.io.Closeable handle = Host.lockProject(stage);

				try
				{
					DeployFiles files = new DeployFiles(stage);

					try
					{
						new Deploy(catalog).install(selections, files, name, remove, null);
					}
					finally
					{
						files.close();
					}
				}
				finally
				{
					handle.close();
				}

				if(create)
				{
					DeployFiles.write(new File(stage, ".gitignore"), DeployFiles.IGNORE);
					if(!Host.move(stage, new File(name), false))
						throw new IOException("Could not create project folder: " + name);

					System.out.println("Created " + name);
				}
				else
					System.out.println((remove ? "Removed " : "Added ") + args[1]);
			}
			finally
			{
				if(stage != null && stage.exists())
					SourceRepository.discard(stage);
			}

			return 0;
		}
		catch (IOException e)
		{
			System.out.println(e.getMessage());
		}
		catch (IllegalArgumentException e)
		{
			System.out.println(e.getMessage());
		}

		return 1;
	}

	private static String[] selections(String[] args, int first) throws IOException
	{
		SourcePaths items = new SourcePaths();

		if(args.length == first)
		{
			System.out.print("Select targets (windows-x86, windows-amd64, linux-x86, linux-amd64, macos-amd64, macos-arm64, baremetal-x86, baremetal-amd64, atmega) and optional libraries: ");

			String line = Host.readLine();
			int start = 0;
			for(int i = 0; i <= line.length(); i++)
				if(i == line.length() || line.charAt(i) <= ' ' || line.charAt(i) == ',')
				{
					if(i > start)
						items.add(line.substring(start, i));

					start = i + 1;
				}
		}
		else
			for(int i = first; i < args.length; i++)
				items.add(args[i]);

		if(items.size() == 0)
			throw new IOException("Choose a target, for example jaxon new MyApp windows json.");

		return items.array();
	}

	private void install(String[] selections, DeployFiles files, String projectName, boolean remove, String selectedTarget) throws IOException
	{
		projectCatalog = SourceCatalog.project(files.root);

		String original = files.originalYaml;
		if(original == null)
		{
			if(projectName == null)
				throw new IOException("Missing jaxon.yaml");

			if (plainName(projectName))
				original = "name: " + projectName;
			else
			{
				StringBuilder header = new StringBuilder("name: ");
				quoted(header, projectName);
				original = header.toString();
			}

			for (String selection : selections)
			{
				if (ProjectBuild.desktop(selection))
				{
					original += "\nmain: " + ProjectBuild.DEFAULT_MAIN;
					break;
				}
			}

			original += "\nversion: 1.0.0\nsymbols: false\n\nsources:\n  - src\n\ntargets: {}\n\ndependencies: {}\n";
		}

		ManifestPins manifest = new ManifestPins(original, files.originalYaml == null);
		boolean useCache = selections.length > 0 && projectCatalog == null && !SourceCatalog.local();
		for(String selection : selections)
		{
			if(remove)
			{
				manifest.remove(selection);
				continue;
			}

			String target = ProjectBuild.targetName(selection);
			String packageName = target == null ? selection : ProjectBuild.platform(target);
			if(useCache)
			{
				Yaml deps = ProjectBuild.manifest(original).get("dependencies");
				if(deps != null && deps.type() == Yaml.MAPPING && deps.get(selection) != null)
					continue;

				String known = repository.latest(packageName);
				if(known != null)
				{
					manifest.select(target == null ? selection : target, known, target != null);
					continue;
				}
			}

			Release release = projectCatalog == null ? null : projectCatalog.lookup(packageName, null);
			if(release == null)
				release = catalog().find(packageName, null);

			manifest.select(target == null ? release.name : target, release.version, target != null);
		}

		Yaml project = ProjectBuild.manifest(manifest.source);
		ProjectBuild[] targets = ProjectBuild.targets(project);
		Yaml deps = project.get("dependencies");

		boolean desktop = false;
		SourcePaths backends = new SourcePaths();
		for(ProjectBuild target : targets)
		{
			if(selectedTarget != null && !target.id.equals(selectedTarget))
				continue;

			if(target.version == null)
			{
				Release local = projectCatalog == null ? null : projectCatalog.lookup(target.name, null);
				target.version = local == null ? repository.latest(target.name) : local.version;
				if(target.version == null)
					target.version = catalog().find(target.name, null).version;

				manifest.select(target.id, target.version, true);
			}

			resolve(target.name, target.version, target.id);
			if(projectName == null)
				continue;

			if (target.name.equals("baremetal") || target.name.equals("atmega"))
			{
				File backend = ProjectBuild.projectPath(files.root, target.backend);

				if (backends.add(backend.getPath()))
				{
					File root = find(target.id).root;
					File starter = new File(root, "starter");

					if (starter.isDirectory())
						files.starters(starter, backend);
					else if (target.name.equals("atmega"))
						files.starters(new File(root, "src/atmega/src/kernel"), new File(backend, "kernel"));
					else
						files.starters(new File(root, "src/operating-system/src/kernel"), new File(backend, "kernel"));
				}
			}
			else
				desktop = true;
		}

		if(deps != null && deps.type() == Yaml.MAPPING)
			for(int i = 0; i < deps.size(); i++)
			{
				String name = deps.keyAt(i);
				if(ProjectBuild.targetName(name) != null || name.equals("shared"))
					throw new IOException("Reserved SDK name in dependencies: " + name);

				resolve(name, deps.get(name).stringValue(), name);
			}

		if(desktop)
		{
			Release shared = null;
			for (Release release = resolved; release != null; release = release.next)
				if (release.name.equals("shared") && (shared == null || SourceCatalog.newer(release.version, shared.version)))
					shared = release;
			if(shared == null)
				throw new IOException("The selected desktop SDK does not declare its shared runtime dependency");

			File starter = new File(shared.root, "starter");
			File app = new File(starter, "app");
			Yaml main = project.get("main");
			files.starters(starter, new File(files.root, "src"), app.getPath(), main == null ? null : main.stringValue());
		}

		files.save(manifest.source);

		if(selections.length > 0)
			for(Release release = resolved; release != null; release = release.next)
				System.out.println("  " + (release.name.equals("shared") ? release.name : release.key) + ' ' + release.version);
	}

	void addSources(String name, String target, SourcePaths paths, SourcePaths selected, boolean amd64) throws IOException
	{
		String sdk = ProjectBuild.targetName(name);
		if ((sdk != null && !ProjectBuild.platform(sdk).equals(target)) ||
				((target.equals("baremetal") || target.equals("atmega")) && name.startsWith("shared@")))
			throw new IOException("Incompatible SDK for " + target + ": " + name);

		if(!selected.add(name))
			return;

		if (name.startsWith("shared@") && !selected.add("shared"))
			throw new IOException("Conflicting versions of shared for " + target);

		Release release = find(name);
		if(release == null)
			throw new IOException("Unresolved package: " + name);

		File src = new File(release.root, "src");

		if (amd64)
			addAMD64Sources(src, target, paths);
		else if (release.name.equals("shared") && new File(src, "app").isDirectory())
			addRuntimeSources(src, null, "app", paths);
		else if (release.name.equals("atmega"))
		{
			paths.add(new File(src, "atmega/src/rte").getPath());
			paths.add(new File(src, "shared/src").getPath());
		}
		else if (release.name.equals("baremetal") && new File(src, "shared/src").isDirectory())
		{
			paths.add(new File(src, "shared/src").getPath());
			paths.add(new File(src, "operating-system/src/rte").getPath());
			paths.add(new File(src, "operating-system/src/video").getPath());
		}
		else
			paths.add(src.isDirectory() ? src.getPath() : release.root.getPath());

		for(Pin dep = release.dependencies; dep != null; dep = dep.next)
			addSources(dependencyKey(dep), target, paths, selected, false);
	}

	static void addAMD64Sources(File src, String target, SourcePaths paths) throws IOException
	{
		File arch = new File(src.getParentFile(), "arch/amd64/src");

		if (!arch.isDirectory())
		{
			String platform = target.equals("linux") ? "Linux" : "Windows";
			throw new IOException("The pinned " + platform + " SDK has no amd64 runtime. Select a " + platform + " SDK that includes arch/amd64/src.");
		}

		paths.add(arch.getPath());

		if (src.isDirectory())
			addRuntimeSources(src, arch, null, paths);
	}

	private static void addRuntimeSources(File src, File arch, String excluded, SourcePaths paths) throws IOException
	{
		File[] files = src.listFiles();
		if (files == null)
			throw new IOException("Cannot list SDK sources in " + src.getPath());

		for (File file : files)
		{
			String name = file.getName();
			if (name.startsWith(".") || name.equals(excluded))
				continue;

			File variant = arch == null ? null : new File(arch, name);

			if (variant != null && variant.exists())
			{
				if (file.isDirectory() && variant.isDirectory())
					addRuntimeSources(file, variant, null, paths);
			}
			else if (file.isDirectory() || name.endsWith(".java") || name.endsWith(".pob") || name.endsWith(".clt") ||
					name.endsWith(".bib") || name.endsWith(".bim"))
				paths.add(file.getPath());
		}
	}

	File root(String key)
	{
		return find(key).root;
	}

	static File profilePackage(String name) throws IOException
	{
		Deploy resolver = new Deploy(null);
		resolver.projectCatalog = SourceCatalog.project(null);
		Release local = resolver.projectCatalog == null ? null : resolver.projectCatalog.lookup(name, null);
		String version = local == null ? resolver.repository.latest(name) : local.version;
		if(version == null)
			version = resolver.catalog().find(name, null).version;

		resolver.resolve(name, version, name);
		return resolver.root(name);
	}

	private static String dependencyKey(Pin dependency)
	{
		if (dependency.name.equals("shared"))
			return "shared@" + dependency.version;

		return dependency.name;
	}

	private Release find(String key)
	{
		for(Release release = resolved; release != null; release = release.next)
			if (release.key.equals(key))
				return release;

		return null;
	}

	private SourceCatalog catalog() throws IOException
	{
		if(catalog == null)
			catalog = new SourceCatalog();

		return catalog;
	}

	private void resolve(String name, String version, String key) throws IOException
	{
		SourceCatalog.checkName(name);
		SourceCatalog.checkVersion(version);

		Release release = find(key);
		if(release != null)
		{
			if(!version.equals(release.version))
				throw new IOException("Conflicting versions of " + name + ": " + release.version + " and " + version);

			if(release.root == null)
				throw new IOException("Circular dependency on " + name);

			return;
		}

		release = new Release();
		release.name = name;
		release.key = key;
		release.version = version;
		release.next = resolved;
		resolved = release;

		SourceCatalog origin = projectCatalog == null ? catalog : projectCatalog;
		Json receipt = repository.receipt(name, version);
		boolean cached = valid(receipt, name, version);
		Release selected = origin == null || (cached && origin.published) ? null : origin.lookup(name, version);

		if(selected != null && !SourceCatalog.remote(name, version, selected.source) && !origin.sourceDirectory(selected).isDirectory())
			selected = null;

		if(selected == null && !cached)
		{
			origin = catalog();
			selected = origin.find(name, version);
		}

		String source = selected == null ? null : origin.sourceUri(selected);
		File snapshot = null;

		if (cached && source != null && SourceCatalog.remote(name, version, source))
		{
			String previous = receipt.get("source").stringValue();
			String digest = receipt.get("sha256").stringValue();

			if (source.equals(previous))
				release.sha256 = digest;
			else
			{
				if (previous.startsWith("file:"))
					snapshot = repository.snapshot(name, version, previous, digest);
				else
					snapshot = repository.cached(name, version, digest);

				if (snapshot != null)
					selected = null;
			}
		}

		if (selected != null)
		{
			release.dependencies = selected.dependencies;
			release.source = source;
		}
		else
		{
			release.source = receipt.get("source").stringValue();
			release.sha256 = receipt.get("sha256").stringValue();

			Json deps = receipt.get("dependencies");
			for(int i = deps.size() - 1; i >= 0; i--)
			{
				String dep = deps.keyAt(i);
				release.dependencies = new Pin(dep, deps.get(dep).stringValue(), release.dependencies);
			}
		}

		for(Pin dependency = release.dependencies; dependency != null; dependency = dependency.next)
			resolve(dependency.name, dependency.version, dependencyKey(dependency));

		release.root = snapshot == null ? repository.snapshot(name, version, release.source, release.sha256) : snapshot;
		if (release.root == null)
		{
			String missing = "Missing package source: " + release.source;
			Release alternate = null;
			try
			{
				alternate = catalog().find(name, version);
			}
			catch (IOException unavailable)
			{
				throw new IOException(missing + ". " + unavailable.getMessage());
			}

			String location = catalog.sourceUri(alternate);
			if (!location.equals(release.source))
			{
				release.root = repository.snapshot(name, version, location, release.sha256);
				release.source = location;
			}

			if (release.root == null)
				throw new IOException(missing);
		}

		if(release.sha256 != null && (name.equals("linux") || name.equals("baremetal") || name.equals("atmega")) &&
				!new File(release.root, "boot/bootconf.txt").isFile())
		{
			boolean local = release.source.startsWith("file:");
			if (!local || !new File(new File(SourceRepository.decodeUri(release.source)), "boot/bootconf.txt").isFile())
			{
				if (source != null)
					release.source = source;
				else if (local)
				{
					SourceCatalog current = catalog();
					release.source = current.sourceUri(current.find(name, version));
				}
			}

			release.root = repository.snapshot(name, version, release.source, null);
			if(release.root == null || !new File(release.root, "boot/bootconf.txt").isFile())
				throw new IOException("Missing boot configuration for " + name + ' ' + version);

			release.sha256 = null;
		}

		if(release.sha256 == null)
			release.sha256 = repository.digest(release.root);

		repository.remember(release, receipt(release));
	}

	private static String text(Json object, String key) throws IOException
	{
		Json field = object.get(key);
		if(field == null || field.type() != Json.STRING)
			throw new IOException("Missing or invalid string in cached release: " + key);

		return field.stringValue();
	}

	private boolean valid(Json pin, String name, String version)
	{
		if(pin == null || pin.type() != Json.OBJECT)
			return false;

		try
		{
			if(!version.equals(text(pin, "version")) || !SourceRepository.validDigest(text(pin, "sha256")))
				return false;

			String source = text(pin, "source");
			if (source.startsWith("file:"))
				SourceRepository.decodeUri(source);
			else if(!SourceCatalog.remote(name, version, source))
				return false;

			Json deps = pin.get("dependencies");
			if(deps == null || deps.type() != Json.OBJECT)
				return false;

			for(int i = 0; i < deps.size(); i++)
			{
				String dep = deps.keyAt(i);
				SourceCatalog.checkName(dep);
				SourceCatalog.checkVersion(text(deps, dep));
			}

			return true;
		}
		catch (IOException invalid) { return false; }
		catch (IllegalArgumentException invalid) { return false; }
	}

	private static String receipt(Release release)
	{
		StringBuilder out = new StringBuilder("{\"version\": \"").append(release.version).append("\", \"source\": ");
		quoted(out, release.source);
		out.append(", \"sha256\": \"").append(release.sha256).append("\", \"dependencies\": {");

		for(Pin dep = release.dependencies; dep != null; dep = dep.next)
		{
			out.append('"').append(dep.name).append("\": \"").append(dep.version).append('"');
			if(dep.next != null)
				out.append(", ");
		}

		return out.append("}}").toString();
	}

	private static boolean plainName(String name)
	{
		String value = Jaxon.lower(name);
		if (value.length() == 0 || value.endsWith(" ") || value.equals("true") || value.equals("false") || value.equals("null") ||
				value.equals("yes") || value.equals("no") || value.equals("on") || value.equals("off") || value.equals("y") || value.equals("n"))
			return false;

		for (int i = 0; i < value.length(); i++)
		{
			char c = value.charAt(i);
			if ((c >= 'a' && c <= 'z') || c == '_')
				continue;

			if (i == 0 || ((c < '0' || c > '9') && c != '-' && c != '.' && c != ' '))
				return false;
		}

		return true;
	}

	private static void quoted(StringBuilder out, String text)
	{
		out.append('"');

		for(int i = 0; i < text.length(); i++)
		{
			char c = text.charAt(i);
			if(c < 32)
				throw new IllegalArgumentException("Control character in package source URI");

			if(c == '"' || c == '\\')
				out.append('\\');
			out.append(c);
		}

		out.append('"');
	}
}
