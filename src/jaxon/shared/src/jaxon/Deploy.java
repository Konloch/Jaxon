package jaxon;

import jaxon.SourceCatalog.Pin;
import jaxon.SourceCatalog.Release;
import json.Json;
import yaml.Yaml;

import java.io.*;
import java.util.*;

/**
 * @author Konloch
 * @since 12/10/2026
 */
class Deploy
{
	private SourceCatalog catalog, projectCatalog;
	private final SourceRepository repository;
	private final Map<String, Release> resolved = new HashMap<>();
	private final List<Release> order = new ArrayList<>();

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
			resolver.install(new String[0], files, null, "build", target);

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
			boolean outdated = args[0].equals("outdated");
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
			else if(outdated)
			{
				if(args.length > 2 || args.length == 2 && !args[1].equals("-y") && !args[1].equals("--yes"))
					throw new IOException("Usage: jaxon outdated [-y]");
			}
			else
			{
				if(args.length != 2)
					throw new IOException("Usage: jaxon " + args[0] + " <library>");

				SourceCatalog.checkName(args[1]);
				if(ProjectBuild.targetName(args[1]) != null || SourceCatalog.shared(args[1]))
					throw new IOException("Expected a library, got SDK: " + args[1]);
			}

			if(!create && !new File("jaxon.yaml").isFile())
				throw new IOException("Missing jaxon.yaml. Run this command inside a Jaxon project.");

			boolean remove = args[0].equals("remove");
			String original = null;
			String[] selections;
			SourceCatalog catalog = null;

			if(outdated)
			{
				original = ProjectBuild.read("jaxon.yaml");
				catalog = new SourceCatalog(true);
				selections = Packages.outdated(catalog, original, args.length == 2);

				if(selections == null)
					return 0;
			}
			else
				selections = selections(args, create ? 2 : 1);

			boolean bundled = true;
			for (int i = 0; i < selections.length; i++)
			{
				if (SourceCatalog.shared(selections[i]))
					throw new IOException("The target SDK selects shared. Use jaxon new MyApp windows to select Windows.");

				String target = Jaxon.lower(selections[i]);

				if (ProjectBuild.bundled(target) || create && target.equals("html"))
					selections[i] = target;
				else
					bundled = false;
			}

			if(!remove && !bundled && catalog == null)
				catalog = new SourceCatalog(true);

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
						if(outdated && !original.equals(files.originalYaml))
							throw new IOException("jaxon.yaml changed. Run jaxon outdated again.");

						new Deploy(catalog).install(selections, files, name, args[0], null);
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
				else if(outdated)
					System.out.println("Updated jaxon.yaml");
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
			System.out.print("Select targets (windows-x86, windows-amd64, windows-arm64, linux-x86, linux-amd64, linux-arm64, macos-amd64, macos-arm64, wasm32, wasm64, html, gba, nds, switch, baremetal-x86, baremetal-amd64, atmega) and optional libraries: ");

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

	private void install(String[] selections, DeployFiles files, String projectName, String command, String selectedTarget) throws IOException
	{
		projectCatalog = catalog == null ? SourceCatalog.project(files.root) : catalog;
		boolean outdated = command.equals("outdated");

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

			boolean desktop = false, wasm32 = false, wasm64 = false, html = false, handheld = false, baremetal = false, window = true;
			for (String selection : selections)
			{
				if (selection.equals("wasm32"))
					wasm32 = true;
				else if (selection.equals("wasm64"))
					wasm64 = true;
				else if (selection.equals("html"))
					html = true;
				else if (ProjectBuild.handheld(selection))
					handheld = true;
				else if (ProjectBuild.desktop(selection))
				{
					desktop = true;
					String target = ProjectBuild.targetName(selection);
					if (!target.equals("windows-x86") && !target.equals("windows"))
						window = false;
				}
				else
				{
					String target = ProjectBuild.targetName(selection);
					if (target != null && ProjectBuild.platform(target).equals("baremetal"))
						baremetal = true;
				}
			}

			if (html && wasm32)
				throw new IOException("html already selects wasm32");

			original += "\nmain: " + (desktop || wasm32 || wasm64 || html || handheld || baremetal ? ProjectBuild.DEFAULT_MAIN : "kernel.Kernel");

			String targets = " {}";
			if (html)
			{
				WasmRuntime.starter(files.root, true, window && !wasm64);
				targets = "\n  wasm32:\n    platform: js\n    output: build/web/app.wasm\n    export: html";
				if (wasm64)
					targets += "\n  wasm64:\n    output: build/app64.wasm";
			}
			else if (wasm32 || wasm64)
			{
				WasmRuntime.starter(files.root, false, false);

				if (wasm32 && wasm64)
					targets = "\n  wasm32:\n    output: build/app32.wasm\n  wasm64:\n    output: build/app64.wasm";
				else
					targets = "\n  " + (wasm64 ? "wasm64" : "wasm32") + ":\n    output: build/app.wasm";
			}

			if (handheld && !desktop && !html && !wasm32 && !wasm64)
				DevkitARM.starter(files.root);

			original += "\nversion: 1.0.0\n\nsources:\n  - src\n\ntargets:" + targets + "\n\ndependencies: {}\n";
		}

		ManifestPins manifest = new ManifestPins(original, files.originalYaml == null);

		for (String selection : selections)
		{
			if (command.equals("remove"))
			{
				manifest.remove(selection);
				continue;
			}

			if (ProjectBuild.bundled(selection))
			{
				manifest.select(selection, ProjectBuild.BUNDLED_VERSION, true);
				continue;
			}

			if (projectName != null && selection.equals("html"))
				continue;

			String target = ProjectBuild.targetName(selection);
			String packageName = target == null ? selection : ProjectBuild.platform(target);
			Release release = catalog.find(packageName, null);

			manifest.select(target == null ? release.name : target, release.version, target != null);
		}

		Yaml project = ProjectBuild.manifest(manifest.source);
		ProjectBuild[] targets = ProjectBuild.targets(project);
		Yaml deps = project.get("dependencies");

		boolean desktop = false;
		File firmwareStarter = null;
		for(ProjectBuild target : targets)
		{
			if (target.localSdk != null || selectedTarget != null && !target.id.equals(selectedTarget))
				continue;

			if (ProjectBuild.bundled(target.name))
			{
				if (target.version == null)
					manifest.select(target.id, ProjectBuild.BUNDLED_VERSION, true);
				else if (!target.version.equals(ProjectBuild.BUNDLED_VERSION))
					throw new IOException(target.id + " requires SDK " + target.version + " but this Jaxon bundles " + ProjectBuild.BUNDLED_VERSION);

				continue;
			}

			if(target.version == null)
			{
				Release local = projectCatalog == null ? null : projectCatalog.lookup(target.name, null);
				target.version = local == null ? repository.latest(target.name) : local.version;
				if(target.version == null)
					target.version = catalog().find(target.name, null).version;

				if(!outdated)
					manifest.select(target.id, target.version, true);
			}

			resolve(target.name, target.version, target.id);
			if(projectName == null)
				continue;

			if (target.name.equals("baremetal") || target.name.equals("atmega"))
				firmwareStarter = new File(resolved.get(target.id).root, "starter");
			else
				desktop = true;
		}

		if(deps != null && deps.type() == Yaml.MAPPING)
			for(Yaml dependency : deps)
			{
				String name = dependency.key();
				if(ProjectBuild.targetName(name) != null || SourceCatalog.shared(name))
					throw new IOException("Reserved SDK name in dependencies: " + name);

				resolve(name, dependency.stringValue(), name);
			}

		if(desktop)
		{
			Release shared = null;
			for (Release release : order)
				if (SourceCatalog.shared(release.name) && (shared == null || SourceCatalog.newer(release.version, shared.version)))
					shared = release;

			if(shared == null)
				throw new IOException("The selected desktop SDK does not declare its shared runtime dependency");

			File starter = new File(shared.root, "starter");
			File app = new File(starter, "app");
			Yaml main = project.get("main");
			files.starters(starter, new File(files.root, "src"), app.getPath(), main == null ? null : main.stringValue());
		}
		else if (firmwareStarter != null)
			files.starters(firmwareStarter, new File(files.root, "src"));

		files.save(manifest.source);

		if(selections.length > 0 && !outdated)
			for(int i = order.size() - 1; i >= 0; i--)
			{
				Release release = order.get(i);
				System.out.println("  " + (SourceCatalog.shared(release.name) ? release.name : release.key) + ' ' + release.version);
			}
	}

	boolean desktopFrame(String target)
	{
		Release sdk = resolved.get(target);
		return sdk != null && !SourceCatalog.newer("1.1.4", sdk.version);
	}

	void addSources(String name, String target, SourcePaths paths, Set<String> selected, String arch) throws IOException
	{
		addSources(name, target, paths, selected, arch, null);
	}

	private void addSources(String name, String target, SourcePaths paths, Set<String> selected, String arch, File overlay) throws IOException
	{
		String sdk = ProjectBuild.targetName(name);
		if ((sdk != null && !ProjectBuild.platform(sdk).equals(target)) ||
				((target.equals("baremetal") || target.equals("atmega")) && overlay == null && name.startsWith("shared@")))
			throw new IOException("Incompatible SDK for " + target + ": " + name);

		if(!selected.add(name))
			return;

		if (name.startsWith("shared@") && !selected.add("shared"))
			throw new IOException("Conflicting versions of shared for " + target);

		Release release = resolved.get(name);
		if(release == null)
			throw new IOException("Unresolved package: " + name);

		File src = new File(release.root, "src");

		Yaml project = null;
		File manifest = new File(release.root, "jaxon.yaml");
		if (release.name.equals("atmega") && manifest.isFile())
			project = ProjectBuild.manifest(ProjectBuild.read(manifest.getPath()));

		RuntimeSources runtime = project == null ? null : RuntimeSources.read(project);

		if (runtime != null)
			runtime.addSources(release.root, ProjectBuild.sourceRoots(project.get("sources"), null), paths);
		else if (arch != null)
			addArchSources(src, target, arch, paths);
		else if (overlay != null)
			addRuntimeSources(src, overlay, null, "app", paths);
		else if (SourceCatalog.shared(release.name) && new File(src, "app").isDirectory())
			addRuntimeSources(src, null, null, "app", paths);
		else
			paths.add(src.isDirectory() ? src.getPath() : release.root.getPath());

		for(Pin dep : release.dependencies)
		{
			boolean firmware = release.name.equals("baremetal") && SourceCatalog.shared(dep.name);
			addSources(dependencyKey(dep), target, paths, selected, null, firmware ? src : null);
		}
	}

	void webModules(WebModules modules, Set<String> selected) throws IOException
	{
		Set<String> roots = new HashSet<>();
		for (Release release : order)
			if (selected.contains(release.key))
				addWebModule(modules, release, roots);
	}

	private void addWebModule(WebModules modules, Release release, Set<String> roots) throws IOException
	{
		if (!roots.add(release.root.getPath()))
			return;

		for (Pin dependency : release.dependencies)
			addWebModule(modules, resolved.get(dependencyKey(dependency)), roots);

		File manifest = new File(release.root, "jaxon.yaml");
		if (!manifest.isFile())
			return;

		try
		{
			modules.add(release.root, ProjectBuild.manifest(ProjectBuild.read(manifest.getPath())));
		}
		catch (IOException e)
		{
			throw new IOException(release.name + " " + release.version + ": " + e.getMessage());
		}
	}

	static void addArchSources(File src, String target, String name, SourcePaths paths) throws IOException
	{
		File arch = new File(src.getParentFile(), "arch/" + name + "/src");

		if (!arch.isDirectory())
		{
			String platform = target.equals("linux") ? "Linux" : "Windows";
			throw new IOException("The pinned " + platform + " SDK has no " + name + " runtime. Select a " + platform + " SDK that includes arch/" + name + "/src.");
		}

		paths.add(arch.getPath());
		File windows = null;

		if (name.equals("arm64") && target.equals("windows"))
		{
			//Both 64-bit Windows targets share the Win32 API declarations and file layout.
			windows = new File(src.getParentFile(), "arch/amd64/src");
			addRuntimeSources(windows, arch, null, null, paths);
		}

		if (src.isDirectory())
			addRuntimeSources(src, arch, windows, null, paths);
	}

	private static void addRuntimeSources(File src, File arch, File common, String excluded, SourcePaths paths) throws IOException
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
			File shared = common == null ? null : new File(common, name);

			if (variant != null && variant.exists() || shared != null && shared.exists())
			{
				if (file.isDirectory())
					addRuntimeSources(file, variant, shared, null, paths);
			}
			else if (file.isDirectory() || name.endsWith(".java") || name.endsWith(".pob") || name.endsWith(".clt") ||
					name.endsWith(".bib") || name.endsWith(".bim"))
				paths.add(file.getPath());
		}
	}

	File root(String key)
	{
		return resolved.get(key).root;
	}

	static File profilePackage(String name) throws IOException
	{
		return sdk(name, name).root(name);
	}

	static File runtime(String name, String version) throws IOException
	{
		Deploy resolver = new Deploy(null);
		resolver.projectCatalog = SourceCatalog.project(null);
		resolver.resolve(name, version, "runtime@" + name);
		return resolver.root("runtime@" + name);
	}

	static Deploy sdk(String name, String key) throws IOException
	{
		Deploy resolver = new Deploy(null);
		resolver.projectCatalog = SourceCatalog.project(null);
		Release local = resolver.projectCatalog == null ? null : resolver.projectCatalog.lookup(name, null);
		String version = local == null ? resolver.repository.latest(name) : local.version;

		if(version == null)
			version = resolver.catalog().find(name, null).version;

		resolver.resolve(name, version, key);
		return resolver;
	}

	private static String dependencyKey(Pin dependency)
	{
		if (SourceCatalog.shared(dependency.name))
			return "shared@" + dependency.version;

		return dependency.name;
	}

	private SourceCatalog catalog() throws IOException
	{
		if (catalog == null)
			catalog = new SourceCatalog(false);

		return catalog;
	}

	private void resolve(String name, String version, String key) throws IOException
	{
		SourceCatalog.checkName(name);
		SourceCatalog.checkVersion(version);

		Release release = resolved.get(key);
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

		// Register before descending so a dependency can detect a cycle.
		resolved.put(key, release);
		order.add(release);

		SourceCatalog origin = projectCatalog == null ? catalog : projectCatalog;
		Json receipt = repository.receipt(name, version);
		boolean cached = valid(receipt, name, version);
		Release selected = origin == null ? null : origin.lookup(name, version);

		if(selected != null)
			release.minimum = selected.minimum;
		else if(cached)
		{
			release.minimum = text(receipt, "minimum");
			SourceCatalog.checkVersion(release.minimum);

			if(SourceCatalog.newer(release.minimum, Host.version()))
				throw new IOException(SourceCatalog.requires(name, version, release.minimum));
		}

		if(cached && origin != null && origin.published)
			selected = null;

		if(selected != null && !SourceCatalog.remote(name, version, selected.source) && !origin.sourceDirectory(selected).isDirectory())
			selected = null;

		if(selected == null && !cached)
		{
			origin = catalog();
			selected = origin.find(name, version);
			release.minimum = selected.minimum;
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

			for(Json dependency : receipt.get("dependencies"))
				release.dependencies.add(new Pin(dependency.key(), dependency.stringValue()));
		}

		for(Pin dependency : release.dependencies)
			resolve(dependency.name, dependency.version, dependencyKey(dependency));

		release.root = snapshot == null ? repository.snapshot(name, version, release.source, release.sha256, key.startsWith("runtime@")) : snapshot;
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
			if(!version.equals(text(pin, "version")) || !SourceRepository.validDigest(text(pin, "sha256")) || pin.get("minimum") == null)
				return false;

			String source = text(pin, "source");
			if (source.startsWith("file:"))
				SourceRepository.decodeUri(source);
			else if(!SourceCatalog.remote(name, version, source))
				return false;

			Json deps = pin.get("dependencies");
			if(deps == null || deps.type() != Json.OBJECT)
				return false;

			for(Json dependency : deps)
			{
				SourceCatalog.checkName(dependency.key());
				SourceCatalog.checkVersion(dependency.stringValue());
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
		out.append(", \"minimum\": \"").append(release.minimum).append('"');
		out.append(", \"sha256\": \"").append(release.sha256).append("\", \"dependencies\": {");

		for(int i = 0; i < release.dependencies.size(); i++)
		{
			if(i > 0)
				out.append(", ");

			Pin dep = release.dependencies.get(i);
			out.append('"').append(dep.name).append("\": \"").append(dep.version).append('"');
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
