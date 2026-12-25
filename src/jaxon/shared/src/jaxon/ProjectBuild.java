package jaxon;

import java.io.*;
import java.util.HashSet;
import java.util.Properties;
import java.util.Set;
import yaml.Yaml;

/**
 * @author Konloch
 * @since 12/10/2026
 */
class ProjectBuild
{
	static final String DEFAULT_MAIN = "app.Main";
	private static final String[] PROJECT_FIELDS = {"name", "main", "version", "symbols", "sources", "runtime", "targets", "dependencies", "javascript", "html", "resources"};
	private static final String[] TARGET_FIELDS = {"version", "arch", "console", "format", "profile", "backend", "sdk", "bootloader", "output", "native", "bindings", "platform", "export", "embed", "sources", "software", "libraries", "package", "versionCode", "signing", "imageSize"};
	private String imageSize;
	private int versionCode = 1;
	private AndroidSigning signing;
	private WebExport web;
	private SourcePaths window;
	String id, name, version;
	private String profile, qualified, mainClass, projectVersion, applicationName, packageName;
	private File output, map, bootloader, header;
	private File[] auxiliary = new File[0];
	private NativeDependencies libraries;
	private boolean symbols, library, analyze, release;
	private String[] sourceRoots, consoleLibraries;
	private RuntimeSources runtime;
	private String backend;
	File localSdk;
	private SourcePaths inputs = new SourcePaths();

	static int run(String selection, String[] arguments, boolean analyze, boolean release)
	{
		try
		{
			if (!new File("jaxon.yaml").isFile())
				throw new IOException("Missing jaxon.yaml. Build from the project folder, or run jaxon new MyApp windows.");

			ProjectBuild selected = null;
			Closeable handle = Host.lockProject();

			try
			{
				String source = read("jaxon.yaml");
				Yaml manifest = manifest(source);
				ProjectBuild[] builds = targets(manifest);
				selected = select(builds, selection, arguments == null ? null : Host.target());

				if (release)
				{
					if (selected == null && builds.length == 1)
						selected = builds[0];

					if (selected == null || !selected.name.equals("android"))
						throw new IOException("Usage: jaxon build android-arm64 --release");

					if (selected.signing == null)
						throw new IOException("Android release builds require signing in jaxon.yaml");

					selected.release = true;
				}

				for (ProjectBuild build : builds)
					build.analyze = analyze;

				int code = build(source, manifest, builds, selected);
				if (code != 0 || arguments == null)
					return code;
			}
			finally
			{
				handle.close();
			}

			return Host.run(selected.output, arguments);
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

	static int single(String path, String target, String[] arguments, boolean analyze)
	{
		try
		{
			File source = new File(path);
			if (!source.isFile())
				throw new IOException("Missing Java source file: " + path);

			String file = source.getName();
			String name = file.substring(0, file.length() - 5);

			if (name.indexOf('.') >= 0 || !validMain(name))
				throw new IOException("Expected a Java class name before .java: " + file);

			if (target == null)
				target = Host.target();

			if (!desktop(target) && !target.equals("android-arm64") && !target.equals("android") &&
					!target.equals("ios-arm64") && !target.equals("ios"))
				throw new IOException("Expected a desktop, Android or iOS target. Got " + target);

			ProjectBuild build = new ProjectBuild();
			build.analyze = analyze;
			build.configure(target, null);
			build.output = projectPath(null, defaultOutput(build.id, name), "Target output");
			build.map = new File(build.output.getPath() + ".sym.txt");
			build.mainClass = new HostIO().singleMain(source, name);

			build.application(name);

			Closeable handle = Host.lockProject();

			try
			{
				Deploy packages = Deploy.sdk(build.sdkName(), build.id);
				build.sources(packages, null, null, source);

				int code = compile(new ProjectBuild[]{build}, packages);
				if (code != 0 || arguments == null)
					return code;
			}
			finally
			{
				handle.close();
			}

			return Host.run(build.output, arguments);
		}
		catch (IOException e)
		{
			return Jaxon.error(e.getMessage());
		}
		catch (IllegalArgumentException e)
		{
			return Jaxon.error(e.getMessage());
		}
	}

	private static ProjectBuild select(ProjectBuild[] builds, String selection, String host) throws IOException
	{
		if (selection == null && host == null)
			return null;

		String id = selection == null ? null : targetName(selection);
		ProjectBuild selected = null;

		int best = 0;
		for (ProjectBuild build : builds)
		{
			if (selection != null && !build.id.equals(id) && !build.qualified.equals(id))
				continue;

			if (host == null)
				return build;

			int match = build.match(host);
			if (match > best)
			{
				selected = build;
				best = match;
			}
		}

		if (selected == null && selection != null)
			throw new IOException("Target is not configured in jaxon.yaml: " + selection);

		if (selected == null)
			throw new IOException("No runnable target for " + host + " in jaxon.yaml");

		return selected;
	}

	private int match(String host)
	{
		if (library)
			return 0;

		if (qualified.equals(host))
			return 2;

		if (host.endsWith("-amd64") && qualified.equals(platform(host) + "-x86"))
			return 1;

		return 0;
	}

	private static int build(String source, Yaml manifest, ProjectBuild[] builds, ProjectBuild selected) throws IOException
	{
		Yaml deps = manifest.get("dependencies");
		SourcePaths backends = new SourcePaths();
		for (ProjectBuild build : builds)
			if (build.backend != null)
				backends.add(projectPath(build.backend).getPath());

		if (selected != null)
		{
			builds = new ProjectBuild[1];
			builds[0] = selected;
		}

		for (ProjectBuild build : builds)
			if (build.libraries != null)
				build.libraries.checkFiles();

		boolean restore = deps != null;
		for (ProjectBuild build : builds)
			if (build.localSdk == null)
				restore = true;

		Deploy packages = restore ? Deploy.restore(source, selected == null ? null : selected.id) : null;
		String[] excluded = backends.array();
		for(ProjectBuild build : builds)
			build.sources(packages, deps, excluded, null);

		for (ProjectBuild build : builds)
		{
			if (build.web == null)
				continue;

			for (ProjectBuild other : builds)
			{
				build.web.check(other.output);
				build.web.check(other.map);
				build.web.check(other.header);

				for (File file : other.auxiliary)
					build.web.check(file);

				if (other.web != null)
					build.web.check(other.web);
			}
		}

		return compile(builds, packages);
	}

	private static int compile(ProjectBuild[] builds, Deploy packages) throws IOException
	{
		for(ProjectBuild build : builds)
		{
			System.out.println("Building " + build.id);

			if (handheld(build.name))
			{
				int result = DevkitARM.build(build.name, build.inputs, build.mainClass, build.output, build.analyze, build.projectVersion, build.consoleLibraries);
				if (result != 0)
					return result;

				System.out.println("Built " + build.output.getPath());
				continue;
			}

			File sdk = build.localSdk;
			if (sdk == null && !wasm(build.name))
				sdk = packages.root(build.id);

			HostIO host = new HostIO();
			host.projectVersion = build.projectVersion;
			host.applicationName = build.applicationName;
			host.packageName = build.packageName;
			host.versionCode = build.versionCode;
			host.imageSize = build.imageSize;
			host.signing = build.release ? build.signing : null;
			host.targetPlatform = build.name;
			host.desktopStack = desktop(build.name) && !build.library && build.localSdk == null && build.backend == null &&
					(build.qualified.endsWith("-x86") || build.qualified.endsWith("-amd64"));
			host.libraries = build.libraries;
			host.runtime = build.inputs.runtime;
			host.window = build.window;

			if (sdk != null && build.libraries != null)
				host.sdkRoot = sdk.getPath() + Host.separator();

			if (build.analyze)
				host.analysis = new BinaryAnalysis();

			if (build.localSdk != null)
				host.firmwareEntry = build.mainClass + ".main";
			else if (wasm(build.name))
			{
				host.mainClass = build.mainClass;
				host.bindings = build.header;
				host.wasi = build.profile.equals("wasi");
			}
			else if (build.mainClass != null || (build.backend == null && desktop(build.name)))
			{
				File root = build.backend == null ? new File(sdk, "src") : projectPath(build.backend);
				File kernel = new File(root, build.name.equals("baremetal") ? "kernel/Boot.java" : "kernel/Kernel.java");

				if (build.runtimeArch() != null)
				{
					File variant = new File(sdk, "arch/" + build.runtimeArch() + "/src/kernel/Kernel.java");
					if (variant.isFile())
						kernel = variant;
				}

				if (build.library)
				{
					host.library(kernel, build.output.getName(), build.profile);
					build.inputs.add(LibraryArena.PATH);
				}
				else if (build.mainClass != null || kernel.isFile())
					host.entrypoint(kernel, build.mainClass);
			}

			int code = Build.compile(build.profile, build.inputs.array(), build.symbols, build.output, build.map, sdk, build.bootloader, host);
			if(code != 0)
				return code;

			if (build.libraries != null)
				build.libraries.publish();

			if (build.web != null)
				build.web.publish();

			System.out.println("Built " + build.output.getPath());

			if (host.analysis != null)
				host.analysis.print((int) build.output.length());
		}

		return 0;
	}

	static Yaml manifest(String source) throws IOException
	{
		try
		{
			return Yaml.parse(source);
		}
		catch (IllegalArgumentException e)
		{
			throw new IOException("jaxon.yaml: " + e.getMessage());
		}
	}

	static ProjectBuild[] targets(Yaml manifest) throws IOException
	{
		fields(manifest, PROJECT_FIELDS);

		String mainClass = mainClass(manifest);
		String[] roots = sourceRoots(manifest.get("sources"), null);
		RuntimeSources runtime = RuntimeSources.read(manifest);
		Yaml symbols = manifest.get("symbols");
		if(symbols != null && symbols.type() != Yaml.BOOLEAN)
			throw new IOException("symbols must be true or false in jaxon.yaml");

		String projectName = option(manifest, "name");
		if(projectName != null && (projectName.equals(".") || projectName.equals("..") || badPathChar(projectName)))
			throw new IOException("Invalid project name");

		String version = option(manifest, "version");
		if(version != null)
			SourceCatalog.checkVersion(version);

		Yaml targets = manifest.get("targets"), deps = manifest.get("dependencies");
		if(targets == null || (targets.type() != Yaml.MAPPING && targets.type() != Yaml.SEQUENCE) || targets.size() == 0)
			throw new IOException("Choose at least one target, for example jaxon new MyApp windows json.");

		if(deps != null && deps.type() != Yaml.MAPPING && deps.type() != Yaml.NULL)
			throw new IOException("Expected a dependency mapping in jaxon.yaml");

		ProjectBuild[] builds = new ProjectBuild[targets.size()];
		Set<String> names = new HashSet<>();
		int i = 0;
		for(Yaml target : targets)
		{
			ProjectBuild build = new ProjectBuild();
			build.projectVersion = version;
			build.sourceRoots = roots;
			build.symbols = symbols != null && symbols.booleanValue();

			if(targets.type() == Yaml.SEQUENCE)
			{
				String key = target.stringValue();
				int dash = versionSuffix(key);
				build.configure(dash < 0 ? key : key.substring(0, dash), null);
				if(dash >= 0)
					build.version = key.substring(dash + 1);
			}
			else
				build.configure(target.key(), target);

			if (runtime != null && build.localSdk == null)
				throw new IOException("An inherited runtime requires a local sdk");

			build.runtime = runtime;

			if (target.type() == Yaml.MAPPING)
				build.web = WebExport.configure(manifest, target, build.profile, build.output, build.header);

			build.application(projectName);

			boolean application = build.name.equals("baremetal") || build.name.equals("android") || build.name.equals("ios") || build.localSdk != null;
			if (desktop(build.name) || wasm(build.name) || handheld(build.name) || application)
				build.mainClass = mainClass;

			if ((handheld(build.name) || application) && mainClass == null)
				throw new IOException("The " + build.name + " target requires a main class");

			if (build.profile.equals("wasi") && mainClass == null)
				throw new IOException("The wasi profile requires a main class");

			if (!names.add(build.qualified))
				throw new IOException("Duplicate target: " + build.qualified);

			for (int j = 0; j < i; j++)
			{
				ProjectBuild other = builds[j];
				if (build.profile.equals(other.profile))
					throw new IOException("Duplicate target: " + build.qualified);

				if (build.overlaps(other))
					throw new IOException("Overlapping target outputs: " + other.id + " and " + build.id);
			}

			builds[i++] = build;
		}

		for (ProjectBuild image : builds)
		{
			if (image.bootloader == null && image.libraries == null && image.signing == null)
				continue;

			for (ProjectBuild build : builds)
			{
				if (image.signing != null && build.overlaps(image.signing.keystore))
					throw new IOException("Target output would replace the Android keystore");

				if (image.bootloader != null && build.overlaps(image.bootloader))
					throw new IOException("Target output would replace bootloader: " + image.bootloader.getPath());

				if (image.libraries != null)
				{
					image.libraries.checkOutputs(build.output, build.map, build.bootloader, build.header, build.libraries);

					for (File file : build.auxiliary)
						image.libraries.checkOutputs(build.output, build.map, build.bootloader, file, null);
				}
			}
		}

		return builds;
	}

	static String read(String name) throws IOException
	{
		Host.checkPath(new File(name));
		byte[] data = new HostIO().readFile(name);
		if(data == null)
			throw new IOException("Could not read " + name + " in the current project");

		return HostIO.decodeUTF8(data);
	}

	static String targetName(String key)
	{
		String value = Jaxon.lower(key);

		if (value.equals("stdlib-windows") || value.equals("stdlib-linux") || value.equals("stdlib-macos") || value.equals("stdlib-baremetal"))
			return value.substring(7);

		if (value.equals("os-baremetal"))
			return "baremetal";

		if (firmwareBoard(value))
			return value;

		String name = platform(value);
		int dash = value.indexOf('-');
		if (dash >= 0)
		{
			String arch = architecture(name, value.substring(dash + 1));
			if (arch == null)
				return null;

			return name + '-' + arch;
		}

		return name;
	}

	private void application(String projectName) throws IOException
	{
		if (!name.equals("android") && !name.equals("ios"))
			return;

		applicationName = projectName == null ? "Jaxon" : projectName;
		packageName = name.equals("ios") ? IosIpa.identifier(applicationName, packageName) : AndroidApk.packageName(applicationName, packageName);
	}

	static String platform(String key)
	{
		if (wasm(key) || handheld(key) || firmwareBoard(key))
			return key;

		int dash = key.indexOf('-');
		String name = dash < 0 ? key : key.substring(0, dash);
		if (name.equals("windows") || name.equals("linux") || name.equals("macos") || name.equals("freebsd") || name.equals("android") || name.equals("ios") ||
				name.equals("baremetal") || name.equals("atmega"))
			return name;

		if(name.equals("mac"))
			return "macos";
		if(name.equals("barebones"))
			return "baremetal";

		return null;
	}

	private static boolean firmwareBoard(String name)
	{
		return name.equals("esp32-c3") || name.equals("pico2") || name.equals("rp2040");
	}

	static boolean bundled(String name)
	{
		return wasm(name) || handheld(name);
	}

	static boolean handheld(String name)
	{
		return name.equals("gba") || name.equals("nds") || name.equals("switch") || name.equals("3ds") ||
				name.equals("vita") || name.equals("psp") || name.equals("n64") || name.equals("gamecube") ||
				name.equals("wii") || name.equals("wiiu") || name.equals("ps1") || name.equals("ps2") || name.equals("ps3") ||
				name.equals("xbox") || name.equals("xbox360") || Console64.supports(name);
	}

	private static String handheldFormat(String name)
	{
		if (Console64.supports(name))
			return name.equals("ps4") ? "pkg" : "appx";

		if (name.equals("switch"))
			return "nro";

		if (name.equals("3ds"))
			return "3dsx";

		if (name.equals("vita"))
			return "vpk";

		if (name.equals("psp"))
			return "pbp";

		if (name.equals("n64"))
			return "z64";

		if (name.equals("gamecube") || name.equals("wii"))
			return "dol";

		if (name.equals("wiiu"))
			return "rpx";

		if (name.equals("ps1"))
			return "exe";

		if (name.equals("ps2") || name.equals("ps3"))
			return "elf";

		if (name.equals("xbox"))
			return "xbe";

		if (name.equals("xbox360"))
			return "xex";

		return name;
	}

	static boolean wasm(String name)
	{
		return name.equals("wasm32") || name.equals("wasm64");
	}

	static boolean desktop(String key)
	{
		String id = targetName(key);
		return id != null && (id.startsWith("windows") || id.startsWith("linux") || id.startsWith("macos") || id.startsWith("freebsd"));
	}

	static int versionSuffix(String key)
	{
		int dash = key.lastIndexOf('-');
		if (dash >= 0 && dash + 1 < key.length() && key.charAt(dash + 1) >= '0' && key.charAt(dash + 1) <= '9')
			return dash;

		return -1;
	}

	static String hostArchitecture() throws IOException
	{
		String host = Host.target();
		return host.substring(host.indexOf('-') + 1);
	}

	private static String architecture(String name, String arch)
	{
		if (name == null || wasm(name) || handheld(name))
			return null;

		if (name.equals("atmega"))
			return arch.equals("avr") ? arch : null;

		if (name.equals("android") || name.equals("ios"))
			return arch.equals("arm64") ? arch : null;

		if (firmwareBoard(name))
			return arch.equals(name.equals("rp2040") ? "thumb" : "riscv32") ? arch : null;

		if (arch.equals("riscv64") && (name.equals("linux") || name.equals("baremetal")) ||
				arch.equals("riscv32") && name.equals("baremetal"))
			return arch;

		if (arch.equals("ia32"))
			arch = "x86";
		else if (arch.equals("x86_64") || (name.equals("macos") && arch.equals("intel")))
			arch = "amd64";
		else if (arch.equals("aarch64"))
			arch = "arm64";

		if ((arch.equals("x86") && !name.equals("macos")) || arch.equals("amd64") ||
				(arch.equals("arm64") && !name.equals("baremetal")))
			return arch;

		return null;
	}

	static void fields(Yaml map, String[] allowed) throws IOException
	{
		if(map.type() != Yaml.MAPPING)
			throw new IOException("Expected a mapping in jaxon.yaml");

		for(Yaml field : map)
		{
			String key = field.key();
			boolean found = false;
			for(String name : allowed)
				if(name.equals(key))
					found = true;

			if(!found)
				throw new IOException("Unknown field in jaxon.yaml: " + key);
		}
	}

	private static String mainClass(Yaml manifest) throws IOException
	{
		Yaml field = manifest.get("main");
		if (field == null)
			return null;

		if (field.type() != Yaml.STRING)
			throw new IOException("main must name a class in jaxon.yaml, for example app.Main");

		String value = field.stringValue();
		if (!validMain(value))
			throw new IOException("Invalid main class in jaxon.yaml: " + value);

		return value;
	}

	static boolean validMain(String value)
	{
		int start = 0;
		for (int i = 0; i < value.length(); i++)
		{
			char c = value.charAt(i);
			if (c == '.' && i > start)
			{
				start = i + 1;
				continue;
			}

			boolean letter = c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z';
			boolean digit = i > start && c >= '0' && c <= '9';
			if (!letter && !digit && c != '_' && c != '$')
				return false;
		}

		return start != value.length();
	}

	static String option(Yaml map, String key) throws IOException
	{
		Yaml field = map == null ? null : map.get(key);
		if(field == null)
			return null;

		String value = field.stringValue();
		boolean blank = true;
		for(int i = 0; i < value.length(); i++)
		{
			char c = value.charAt(i);
			if(c < 32 || c == 127)
				throw new IOException("Invalid text in " + key);
			if(c != ' ')
				blank = false;
		}

		if(blank)
			throw new IOException("Empty value in " + key);

		return value;
	}

	static boolean forceSoftware() throws IOException
	{
		String value = System.getenv("JAXON_SOFTWARE");

		if (value == null)
		{
			File file = new File("jaxon.properties");
			Host.checkPath(file);

			if (!file.isFile())
				return false;

			Properties properties = new Properties();
			FileInputStream input = new FileInputStream(file);

			try
			{
				properties.load(input);
			}
			finally
			{
				input.close();
			}

			value = properties.getProperty("jaxon.software", "false");
		}

		return value.equals("1") || value.equalsIgnoreCase("true");
	}

	private Yaml renderSources(Yaml options) throws IOException
	{
		Yaml software = options.get("software"), libraries = options.get("libraries");

		if (software != null && forceSoftware())
			return software;

		if (libraries != null)
		{
			if (!handheld(name) || libraries.type() != Yaml.SEQUENCE)
				throw new IOException("libraries must be a list of console linker inputs");

			SourcePaths inputs = new SourcePaths();
			for (Yaml item : libraries)
			{
				String value = item.stringValue();

				if (value.startsWith("-l") && value.length() > 2 && !badPathChar(value))
					inputs.append(value);
				else
				{
					File file = projectPath(null, value, "Console archive");

					if (!value.endsWith(".a"))
						throw new IOException("Expected an archive or -l library: " + value);

					if (!file.isFile())
					{
						if (software == null)
							throw new IOException("Missing console archive " + file);

						System.out.println("Missing " + file + ", using software rendering for " + name);
						return software;
					}

					inputs.append(file.toPath().toRealPath().toString());
				}
			}

			consoleLibraries = inputs.array();
		}

		return options.get("sources");
	}

	private void configure(String key, Yaml options) throws IOException
	{
		id = targetName(key);
		if (id == null)
			throw new IOException("Unknown target: " + key);

		name = platform(id);

		if(options != null && options.type() == Yaml.STRING)
		{
			version = options.stringValue();
			options = null;
		}
		if(options != null && options.type() == Yaml.NULL)
			options = null;

		if(options != null)
		{
			fields(options, TARGET_FIELDS);
			version = option(options, "version");

			Yaml sources = renderSources(options);
			if (sources != null)
			{
				if (sourceRoots == null && new File("src").isDirectory())
					sourceRoots = new String[]{"src"};

				sourceRoots = sourceRoots(sources, sourceRoots);
			}
		}

		String arch = option(options, "arch"), format = option(options, "format");
		packageName = option(options, "package");

		if (packageName != null && !name.equals("android") && !name.equals("ios"))
			throw new IOException("package is only supported by Android and iOS");

		imageSize = option(options, "imageSize");
		if (imageSize != null && !name.equals("android") && !name.equals("ios"))
			throw new IOException("imageSize is only supported by Android and iOS");

		if (options != null && (options.get("versionCode") != null || options.get("signing") != null))
		{
			if (!name.equals("android"))
				throw new IOException("versionCode and signing are only supported by Android");

			versionCode = AndroidManifest.versionCode(option(options, "versionCode"));

			if (options.get("signing") != null)
				signing = new AndroidSigning(options.get("signing"));
		}

		String selected = option(options, "profile");
		String bindings = option(options, "bindings");
		String loader = option(options, "bootloader");
		backend = option(options, "backend");
		String sdk = option(options, "sdk");
		Yaml console = options == null ? null : options.get("console");
		Yaml libs = options == null ? null : options.get("native");

		if (name.equals("wasm64") && selected != null && selected.equals("wasi"))
			throw new IOException("The wasi profile requires wasm32");

		if (bindings != null && (!wasm(name) || !bindings.equals("javascript") || selected != null && selected.equals("wasi")))
			throw new IOException("Only wasm32 and wasm64 support bindings: javascript with the default profile");

		if (libs != null && (!desktop(name) || libs.type() != Yaml.SEQUENCE))
			throw new IOException("native must be a list of libraries for a desktop target");

		if (backend != null && !name.equals("windows") && !name.equals("linux"))
			throw new IOException("backend is only supported by windows and linux");

		if (sdk != null)
		{
			if (!name.equals("baremetal") && !name.equals("atmega") && !firmwareBoard(name))
				throw new IOException("A local SDK is only supported by baremetal, atmega, esp32-c3, pico2 and rp2040");

			if (version != null)
				throw new IOException("Choose either sdk or version for " + id);

			localSdk = sdk.equals(".") ? new File(".") : projectPath(null, sdk, "SDK directory");
			if (!localSdk.isDirectory())
				throw new IOException("Missing SDK directory: " + sdk);
		}

		if (console != null && !name.equals("windows"))
			throw new IOException("console is only supported by windows");

		if (console != null && console.type() != Yaml.BOOLEAN)
			throw new IOException("console must be true or false in jaxon.yaml");

		if(arch != null)
		{
			arch = architecture(name, arch);
			if (arch == null)
				throw new IOException("Unsupported architecture for " + name);
		}

		int dash = id.indexOf('-');
		if (firmwareBoard(name))
			arch = name.equals("rp2040") ? "thumb" : "riscv32";
		else if (dash >= 0)
		{
			String suffix = id.substring(dash + 1);
			if (arch != null && !arch.equals(suffix))
				throw new IOException("Conflicting arch for " + id);

			arch = suffix;
		}
		else if (wasm(name))
			arch = name;
		else if (name.equals("switch") || name.equals("android") || name.equals("ios"))
			arch = "arm64";
		else if (name.equals("3ds"))
			arch = "arm11";
		else if (name.equals("vita"))
			arch = "armv7";
		else if (name.equals("psp") || name.equals("ps1"))
			arch = "mips";
		else if (name.equals("n64") || name.equals("ps2"))
			arch = "mips64";
		else if (name.equals("gamecube") || name.equals("wii") || name.equals("wiiu") || name.equals("ps3") || name.equals("xbox360"))
			arch = "powerpc";
		else if (name.equals("xbox"))
			arch = "x86";
		else if (Console64.supports(name))
			arch = "amd64";
		else if (handheld(name))
			arch = name.equals("nds") ? "arm9" : "arm7";
		else if (arch == null && name.equals("atmega"))
			arch = "avr";
		else if (arch == null && name.equals("baremetal"))
			arch = "amd64";
		else if (arch == null)
		{
			arch = hostArchitecture();

			if (name.equals("macos") && arch.equals("x86"))
				arch = "amd64";
		}

		qualified = dash >= 0 || wasm(name) || firmwareBoard(name) ? id : name + '-' + arch;
		String required = "pe";
		library = format != null && (name.equals("windows") && format.equals("dll") ||
				name.equals("linux") && format.equals("so") || name.equals("macos") && format.equals("dylib"));

		if (arch.equals("riscv32") || arch.equals("riscv64") || arch.equals("thumb"))
		{
			if (library || libs != null)
				throw new IOException("Firmware and RISC-V targets do not support shared libraries or native dependencies");

			if (!name.equals("linux") && localSdk == null)
				throw new IOException("Specify a local sdk for " + qualified);

			required = name.equals("esp32-c3") ? "bin" : firmwareBoard(name) ? "uf2" : "elf";
			profile = name.equals("linux") ? "lin-riscv64" : name.equals("baremetal") ? "os-" + arch : name;
		}
		else if (library)
		{
			if (console != null || backend != null || libs != null)
				throw new IOException("Shared library targets do not support console, backend or native");

			required = format;

			if (name.equals("windows"))
				profile = arch.equals("arm64") ? "win-dll-arm64" : arch.equals("amd64") ? "win-dll64" : "win-dll";
			else if (name.equals("linux"))
				profile = arch.equals("arm64") ? "lin-so-arm64" : arch.equals("amd64") ? "lin-so64" : "lin-so";
			else
				profile = arch.equals("arm64") ? "mac-dylib-arm64" : "mac-dylib-amd64";
		}
		else if (name.equals("windows"))
		{
			boolean useConsole = console == null || console.booleanValue();

			if (arch.equals("arm64"))
				profile = useConsole ? "win-exe-arm64" : "win-app-arm64";
			else if (arch.equals("amd64"))
				profile = useConsole ? "win-exe64" : "win-app64";
			else
				profile = useConsole ? "win-exe" : "win-app";
		}
		else if (wasm(name))
		{
			required = "wasm";
			profile = selected != null && selected.equals("wasi") ? selected : name;
		}
		else if (name.equals("android"))
		{
			profile = "android-arm64";
			required = "apk";
		}
		else if (name.equals("ios"))
		{
			profile = "ios-arm64";
			required = "ipa";
		}
		else if (name.equals("freebsd"))
		{
			required = "elf";
			profile = "freebsd-" + arch;
		}
		else if(name.equals("linux"))
		{
			required = "elf";

			boolean amd64 = arch.equals("amd64");
			boolean arm64 = arch.equals("arm64");
			String dynamic = arm64 ? "llb-arm64" : amd64 ? "llb64" : "llb";

			if (libs != null && libs.size() > 0 || selected != null && selected.equals(dynamic))
				profile = dynamic;
			else
				profile = arm64 ? "lin-arm64" : amd64 ? "lin64" : "lin";
		}
		else if(name.equals("macos"))
		{
			required = "macho";
			if(format != null && format.equals("mach-o"))
				format = "macho";

			profile = arch.equals("amd64") ? "mac-amd64" : "mac-arm64";
		}
		else if (handheld(name))
		{
			required = handheldFormat(name);
			profile = name;
		}
		else if(name.equals("atmega"))
		{
			required = "hex";
			profile = "atmega";
		}
		else
		{
			if (format != null && format.equals("iso"))
			{
				if (!arch.equals("x86"))
					throw new IOException("ISO format requires baremetal-x86");

				if (loader == null)
					throw new IOException("ISO format requires a bootloader file");

				if (localSdk == null)
					throw new IOException("ISO format requires a local sdk");

				bootloader = projectPath(null, loader, "Bootloader");
				required = "iso";
				profile = "os-iso";
			}
			else
			{
				required = "img";
				profile = arch.equals("x86") ? "os-32" : "os-64";
			}
		}

		if (loader != null && bootloader == null)
			throw new IOException("bootloader is only supported by baremetal-x86 with format iso");

		if (selected != null && !selected.equals(profile))
			throw new IOException("Unsupported profile for " + id + ": " + selected);

		if(format != null && !format.equals(required))
			throw new IOException(name + " requires format " + required);

		String standard = bootloader == null ? defaultOutput(id, "build") : "build/" + id + "/build.iso";
		if (profile.startsWith("os-riscv"))
			standard = defaultOutput(qualified, "build");

		if (library)
			standard = "build/" + id + "/build." + required;

		String path = option(options, "output");

		if (path == null)
			path = standard;

		String token = "%version%";
		int index;
		while ((index = path.indexOf(token)) >= 0)
		{
			if (projectVersion == null)
				throw new IOException("Set the project version in jaxon.yaml to use %version% in output");

			path = path.substring(0, index) + projectVersion + path.substring(index + token.length());
		}

		path = path.replace('\\', '/');
		if (path.endsWith("/") || path.endsWith("/."))
			throw new IOException("Target output must name a file");

		output = projectPath(null, path, "Target output");

		if (handheld(name))
			handheldOutputs();

		if (library)
			header = new File(output.getPath() + ".h");
		else if (bindings != null)
		{
			String file = output.getName();
			if (file.endsWith(".wasm"))
				file = file.substring(0, file.length() - 5);

			header = new File(output.getParentFile(), file + ".mjs");
		}

		String relative = Jaxon.lower(output.getPath().replace('\\', '/'));
		if (metadata(relative))
			throw new IOException("Target output would replace project metadata");

		if (relative.equals(Jaxon.lower(standard)))
			map = new File(output.getParentFile(), "build_sym_info.txt");
		else
			map = new File(output.getPath() + ".sym.txt");

		if (libs != null && libs.size() > 0)
			libraries = new NativeDependencies(libs, name, output);
	}

	static boolean metadata(String relative)
	{
		int split = relative.indexOf('/');
		String first = split < 0 ? relative : relative.substring(0, split);
		return first.equals("jaxon.yaml") || first.equals("build.lock") || first.equals(".gitignore") ||
				first.equals(".git") || first.equals(".jaxon");
	}

	static String defaultOutput(String id, String file)
	{
		String name = platform(id);
		String folder = id.equals("baremetal") ? "operating-system" : id;

		if (name.equals("windows"))
			file += ".exe";
		else if (name.equals("android"))
			file += ".apk";
		else if (name.equals("ios"))
			file += ".ipa";
		else if (name.equals("esp32-c3"))
			file += ".bin";
		else if (name.equals("pico2") || name.equals("rp2040"))
			file += ".uf2";
		else if (id.startsWith("baremetal-riscv"))
			file += ".elf";
		else if (name.equals("baremetal"))
			file += ".img";
		else if (name.equals("atmega"))
			file += ".hex";
		else if (name.equals("psp"))
			file = "EBOOT.PBP";
		else if (name.equals("xbox"))
			file = "default.xbe";
		else if (handheld(name))
			file += "." + handheldFormat(name);
		else if (wasm(name))
			file += ".wasm";

		return "build/" + folder + '/' + file;
	}

	private void handheldOutputs()
	{
		String[] suffixes;

		if (name.equals("switch"))
			suffixes = new String[]{".o", ".elf", ".nacp", ".specs"};
		else if (name.equals("vita"))
			suffixes = new String[]{".o", ".elf", ".velf", ".self", ".sfo"};
		else if (name.equals("psp"))
			suffixes = new String[]{".o", ".elf", ".sfo", ".strip.elf"};
		else if (name.equals("n64"))
			suffixes = new String[]{".o", ".elf", ".tmp"};
		else if (name.equals("ps2"))
			suffixes = new String[]{".o"};
		else if (name.equals("ps3"))
			suffixes = new String[]{".o", ".c", ".S", ".ld", ".ppu.o"};
		else if (Console64.supports(name))
			suffixes = new String[]{".bin", ".s", ".o", ".elf", ".eboot.bin"};
		else if (name.equals("xbox"))
			suffixes = new String[]{".c", ".s", ".bin", ".obj", ".start.obj", ".exe", ".map"};
		else
			suffixes = new String[]{".o", ".elf"};

		auxiliary = new File[suffixes.length];
		for (int i = 0; i < suffixes.length; i++)
			auxiliary[i] = new File(output.getPath() + suffixes[i]);
	}

	private boolean overlaps(ProjectBuild other)
	{
		if (overlaps(other.output) || overlaps(other.map) || overlaps(other.header))
			return true;

		for (File file : other.auxiliary)
			if (overlaps(file))
				return true;

		return other.web != null && (overlaps(other.web.pageFile) || overlaps(other.web.scriptFile));
	}

	private boolean overlaps(File file)
	{
		if (file == null)
			return false;

		if (overlap(output, file) || overlap(map, file) || header != null && overlap(header, file))
			return true;

		for (File other : auxiliary)
			if (overlap(other, file))
				return true;

		return web != null && web.overlaps(file);
	}

	static boolean overlap(File first, File second)
	{
		String a = Jaxon.lower(first.getPath()), b = Jaxon.lower(second.getPath());
		return a.equals(b) || a.startsWith(b + Host.separator()) || b.startsWith(a + Host.separator());
	}

	String sdkName()
	{
		return name.equals("android") || name.equals("freebsd") ? "linux" : name.equals("ios") ? "macos" : name;
	}

	private String runtimeArch()
	{
		if (name.equals("android") || name.equals("ios"))
			return "arm64";

		if (name.equals("freebsd"))
			return profile.substring(8);

		if (backend != null || !name.equals("windows") && !name.equals("linux"))
			return null;

		if (profile.endsWith("-arm64"))
			return "arm64";

		if (profile.equals("lin-riscv64"))
			return "riscv64";

		return profile.endsWith("64") ? "amd64" : null;
	}

	private void sources(Deploy packages, Yaml deps, String[] excluded, File source) throws IOException
	{
		if (bootloader != null && !bootloader.isFile())
			throw new IOException("Missing bootloader: " + bootloader.getPath());

		Set<String> selected = new HashSet<>();

		if (wasm(name))
			WasmRuntime.sources(inputs, profile.equals("wasi"), name.equals("wasm64"));
		else if (handheld(name))
			DevkitARM.sources(inputs, name);
		else if (profile.startsWith("os-riscv") || firmwareBoard(name))
		{
			File board = new File(localSdk, "arch/" + (firmwareBoard(name) ? name : "virt") + "/src");

			if (board.isDirectory())
				inputs.add(board.getPath());
		}
		else if (localSdk == null)
			packages.addSources(id, name, backend == null ? inputs : new SourcePaths(), selected, runtimeArch());

		boolean desktop64 = profile.equals("win-exe64") || profile.equals("win-app64") ||
				profile.equals("win-exe-arm64") || profile.equals("win-app-arm64") ||
				profile.equals("lin64") || profile.equals("lin-arm64") || profile.equals("llb64") || profile.equals("llb-arm64") ||
				profile.equals("freebsd-amd64") || profile.equals("freebsd-arm64") ||
				profile.equals("mac-amd64") || profile.equals("mac-arm64");

		if (name.equals("android") || name.equals("ios"))
		{
			window = new SourcePaths();
			WebRuntime.sources(window, name, name.equals("android"));
		}
		else if (web != null)
			WebRuntime.sources(inputs, "js", false);
		else if (backend == null && (desktop64 || profile.equals("win-exe") || profile.equals("win-app") || profile.equals("llb") ||
				profile.equals("lin") || profile.equals("freebsd-x86")) && packages.desktopFrame(id))
		{
			if (desktop64 || profile.equals("lin"))
				window = new SourcePaths();

			WebRuntime.sources(window != null ? window : inputs, name, desktop64);
		}

		if (backend != null)
			addSourceDirectory(backend, "OS backend");

		if (source != null)
			inputs.append(source.toPath().toRealPath().toString());
		else if (runtime != null)
			runtime.addSources(null, sourceRoots, inputs);
		else if (sourceRoots == null)
			projectSources(new File("src"), excluded);
		else
			for (String root : sourceRoots)
			{
				File dir = new File(root);
				if (!dir.isDirectory())
					throw new IOException("Missing source directory: " + root);

				projectSources(dir, excluded);
			}

		if(deps != null && deps.type() == Yaml.MAPPING)
			for(Yaml dependency : deps)
			{
				String dep = dependency.key();
				if(targetName(dep) != null || SourceCatalog.shared(dep))
					throw new IOException("Reserved SDK dependency: " + dep);

				packages.addSources(dep, name, inputs, selected, null);
			}

		if (web != null)
			web.collect(packages, selected);

		if (name.equals("macos"))
		{
			String arch = profile.endsWith("-arm64") ? "arm64" : "amd64";
			String[] roots = inputs.array();
			inputs = new SourcePaths();

			for(String path : roots)
			{
				inputs.add(path);
				File root = new File(path);
				if(root.getName().equals("src") && root.getParentFile() != null)
				{
					File variants = new File(root.getParentFile(), "arch");
					if(variants.isDirectory())
					{
						File variant = new File(new File(variants, arch), "src");
						if(!variant.isDirectory())
							throw new IOException("Missing architecture sources: " + variant.getPath());

						inputs.add(variant.getPath());
					}
					else if(arch.equals("arm64") && new File(root, "kernel/macos/Darwin.java").isFile())
						throw new IOException("The pinned macOS SDK has no arm64 runtime");
				}
			}
		}
	}

	private void addSourceDirectory(String path, String field) throws IOException
	{
		File dir = projectPath(null, path, field);
		if (!dir.isDirectory())
			throw new IOException("Missing " + field + ": " + dir.getPath());

		inputs.addDirectory(dir.getPath());
	}

	static boolean badPathChar(String name)
	{
		for(int i = 0; i < name.length(); i++)
			if(name.charAt(i) < 32 || "\\/:*?\"<>|".indexOf(name.charAt(i)) >= 0)
				return true;

		return false;
	}

	static File projectPath(String value) throws IOException
	{
		return projectPath(null, value);
	}

	static File projectPath(File root, String value) throws IOException
	{
		return projectPath(root, value, "OS backend");
	}

	static File projectPath(File root, String value, String field) throws IOException
	{
		String path = value.replace('\\', '/');
		if(path.startsWith("/"))
			throw new IOException(field + " must be inside the project");

		File current = null;
		int start = 0;
		for(int i = 0; i <= path.length(); i++)
			if(i == path.length() || path.charAt(i) == '/')
			{
				String part = path.substring(start, i);
				start = i + 1;
				if(part.equals(".") || part.length() == 0)
					continue;

				if(part.equals("..") || part.endsWith(".") || part.endsWith(" ") || badPathChar(part))
					throw new IOException(field + " must be inside the project");

				current = new File(current == null ? root : current, part);
				Host.checkPath(current);
			}

		if(current == null)
			throw new IOException(field + " must be inside the project");

		return current;
	}

	static String[] sourceRoots(Yaml sources, String[] shared) throws IOException
	{
		if (sources == null)
			return shared;

		if (sources.type() != Yaml.SEQUENCE)
			throw new IOException("sources must be a list of project directories in jaxon.yaml");

		SourcePaths roots = new SourcePaths();
		if (shared != null)
			for (String root : shared)
				roots.addDirectory(root);

		for (Yaml item : sources)
		{
			if (item.type() != Yaml.STRING)
				throw new IOException("Each sources entry must be a project directory");

			roots.addDirectory(projectPath(null, item.stringValue(), "Source directory").getPath());
		}

		return roots.array();
	}

	private void projectSources(File root, String[] excluded) throws IOException
	{
		Host.checkPath(root);
		String path = root.getPath();
		if (!root.exists())
			return;

		boolean descend = false;
		for (String os : excluded)
		{
			if (path.equals(os) || path.startsWith(os + Host.separator()))
				return;

			if (os.startsWith(path + Host.separator()) && new File(os).isDirectory())
				descend = true;
		}

		if (descend)
		{
			File[] children = root.listFiles();
			if(children == null)
				throw new IOException("Could not read project source directory: " + path);

			for(File child : children)
				if(!child.getName().startsWith("."))
					projectSources(child, excluded);
		}
		else if(root.isDirectory() || path.endsWith(".java") || path.endsWith(".pob") || path.endsWith(".clt") ||
				path.endsWith(".bib") || path.endsWith(".bim"))
			inputs.add(path);
	}
}
