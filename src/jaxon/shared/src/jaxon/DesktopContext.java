package jaxon;

import java.io.File;
import java.util.HashMap;
import java.util.HashSet;
import jaxon.project.Sha256;
import sjc.compbase.*;
import sjc.backend.wasm.WasmModule;
import sjc.frontend.SScanner;
import sjc.osio.TextReader;
import sjc.output.BootOut;
import sjc.output.ELF64;
import sjc.output.SharedLibrary;
import sjc.output.Win64;
import sjc.symbols.RTESymbols;

/**
 * @author Konloch
 * @since 12/11/2026
 */
public class DesktopContext extends Context
{
	private final String mainClass, projectVersion, libraryName;
	private final NativeDependencies libraries;
	private final RuntimeSources runtime;
	private final WindowScanner window;
	private final String sdkRoot;
	private String versionHash;
	private Object hashLocation;
	private int hashOffset;

	public DesktopContext(HostIO host)
	{
		super(host);
		mainClass = host.mainClass;
		targetPlatform = host.targetPlatform;
		desktopStack = host.desktopStack;
		projectVersion = host.projectVersion;
		libraryName = host.libraryName;
		libraries = host.libraries;
		runtime = host.runtime;
		window = host.window == null ? null : new WindowScanner(host.window.array());
		sdkRoot = host.sdkRoot;
		imgOut = host.libraryOutput;

		if (host.wasm != null)
		{
			arch = host.wasm;
			imgOut = host.wasm.module;
		}
	}

	@Override
	public String importLibrary(int fileID, String name)
	{
		if (libraries == null)
			return name;

		// A bundled DLL must never replace the SDK's own loader dependencies.
		String source = getNameOfFile(fileID);

		if (source != null && (source.startsWith(WebRuntime.PREFIX) || sdkRoot != null && source.startsWith(sdkRoot)))
			return name;

		return libraries.importLibrary(name);
	}

	@Override
	public SScanner newJavaScanner()
	{
		return window == null ? super.newJavaScanner() : window;
	}

	@Override
	protected boolean beforeUnitResolving()
	{
		if (imgOut instanceof BootOut && !loadRuntimeDependencies())
			return false;

		if (window != null && window.required)
		{
			if (targetPlatform != null && targetPlatform.equals("linux"))
			{
				if (imgOut instanceof ELF64)
				{
					if (!imgOut.setParameter("dynamic", out))
						return false;
				}
				else if (imgOut instanceof BootOut)
				{
					// The x86 dynamic loader has a larger header. Set the image base before allocating objects.
					imgOut = new BootOut();

					if (!imgOut.setParameter("#llb", out) || !imgOut.checkParameter(osio, out))
						return false;

					bootMem.init(bootMem.memBlock.length, Build.LINUX_LIB_BASE, true, null, this);
				}
			}

			boolean vulkan = window.vulkan, metal = window.metal;
			for (String path : window.sources)
			{
				if (!vulkan && path.startsWith(WebRuntime.PREFIX + "vulkan/"))
					continue;

				if (!metal && path.startsWith(WebRuntime.PREFIX + "metal/"))
					continue;

				if (!fa.scanparse(path))
					return false;
			}
		}

		if (root.searchUnit(StringList.buildStringList("java.platform.FrameBuffer")) != null &&
				root.searchUnit(StringList.buildStringList("java.platform.AwtRenderer")) == null)
		{
			if (sdkRoot != null && targetPlatform != null && (targetPlatform.equals("xbox360") || Console64.supports(targetPlatform)))
			{
				if (!fa.scanparse(sdkRoot + "AwtRenderer.java") || !fa.scanparse(sdkRoot + "DrawBackend.java"))
					return false;
			}
			else if (!fa.scanparse(WebRuntime.PREFIX + "window/software/java/platform/AwtRenderer.java"))
				return false;
		}

		Unit info = root.searchUnit(StringList.buildStringList("java.platform.BuildInfo"));

		if (info != null)
		{
			Vrbl version = info.searchVariable("VERSION", this);
			Vrbl hash = info.searchVariable("VERSION_HASH", this);

			if (projectVersion != null && version != null && version.init instanceof ExStr)
				((ExStr) version.init).value = projectVersion;

			if (hash != null && hash.init instanceof ExStr)
			{
				// The patch must never change another literal with the same initial bytes.
				ExStr literal = (ExStr) hash.init;
				literal.unique = true;
				literal.value = versionHash = new String(new char[64]);
			}
		}

		return true;
	}

	@Override
	protected void writeString(String what, Object dest, int destOff)
	{
		if (what == versionHash)
		{
			hashLocation = dest;
			hashOffset = destOff;
		}

		super.writeString(what, dest, destOff);
	}

	@Override
	protected void afterImageFinalization()
	{
		if (hashLocation == null)
			return;

		// Hash the image with the reserved characters still zero, before packaging or signing.
		Sha256 hash = new Sha256();
		hash.update(bootMem.memBlock, 0, bootMem.memBlockLen);
		super.writeString(SourceRepository.hex(hash.digest()), hashLocation, hashOffset);
	}

	// Boot images may supply their own core classes alongside individual library sources.
	private boolean loadRuntimeDependencies()
	{
		HashMap<String, HashMap<String, File>> directories = new HashMap<>();
		TextReader reader = new TextReader();
		SScanner scanner = new SScanner();

		// Ignored runtime declarations have source files but no package entries.
		HashSet<String> loaded = new HashSet<>();
		for (int i = 0; getNameOfFile(i) != null; i++)
		{
			File source = new File(getNameOfFile(i));
			File directory = source.getParentFile();
			if (directory == null || !directory.getName().equals("lang"))
				continue;

			File parent = directory.getParentFile();
			if (parent != null && parent.getName().equals("java"))
				loaded.add(source.getName());
		}

		// scanparse appends units, so this pass also visits transitive dependencies.
		for (UnitList list = unitList; list != null; list = list.next)
		{
			Unit unit = list.unit;
			if (unit.outerUnit != null || unit.pack == null || unit.pack.packDest != defUnits || unit.fileID < 0)
				continue;

			File directory = new File(getNameOfFile(unit.fileID)).getParentFile();
			if (directory == null)
				continue;

			HashMap<String, File> sources = directories.get(directory.getPath());

			if (sources == null)
			{
				sources = new HashMap<>();
				directories.put(directory.getPath(), sources);
				File[] files = directory.listFiles();

				if (files != null)
				{
					for (File file : files)
					{
						String name = file.getName();
						if (name.endsWith(".java") && !loaded.contains(name) && (runtime == null || !runtime.excludedDependency(file)))
							sources.put(name.substring(0, name.length() - 5), file);
					}
				}
			}

			if (!reader.initData(getAttachedSourceOfFile(unit.fileID), true))
				continue;

			scanner.init(reader, unit.fileID, this);
			while (scanner.nxtSym.type != SScanner.S_EOF)
			{
				if (scanner.nxtSym.type == SScanner.S_ID)
				{
					String name = scanner.nxtSym.strBuf;
					File file = sources.remove(name);
					if (file != null && defUnits.searchUnit(name) == null && loaded.add(file.getName()) && !fa.scanparse(file.getPath()))
						return false;
				}

				if (!scanner.next())
					break;
			}
		}

		return true;
	}

	@Override
	protected boolean afterMethodResolving()
	{
		if (targetPlatform == null || !targetPlatform.equals("baremetal") || symGen != null)
			return true;

		// Kernels that read SPackage.root need the symbol tree inside the boot image.
		Unit pack = rte.searchUnit("SPackage");
		Vrbl field = pack == null ? null : pack.searchVariable("root", this);
		int required = Modifier.M_STAT | Modifier.MA_ACCSSD;

		if (field != null && (field.modifier & required) == required && field.type.baseType == TypeRef.T_QID &&
				field.type.arrDim == 0 && field.type.qid.unitDest == pack)
			symGen = new RTESymbols();

		return true;
	}

	@Override
	protected boolean checkEntryPoint()
	{
		// Older Windows runtimes read CommandLineToArgvW from a fixed import slot.
		if (imgOut instanceof Win64 && !((Win64) imgOut).arm64)
		{
			Unit windows = root.searchUnit(StringList.buildStringList("kernel.windows.Win64"));

			if (windows != null)
			{
				for (Mthd method = windows.mthds; method != null; method = method.nextMthd)
				{
					if (method.name.equals("simpleArguments"))
					{
						((Win64) imgOut).lazyShell = true;
						break;
					}
				}
			}
		}

		if (imgOut instanceof WasmModule && !((WasmModule) imgOut).exports(this, unitList))
			return false;

		if (imgOut instanceof SharedLibrary)
			return ((SharedLibrary) imgOut).exports(this, unitList, libraryName);

		if (mainClass == null)
			return true;

		StringList name = StringList.buildStringList(mainClass);
		Unit unit = name == null ? root.searchUnit(mainClass) : root.searchUnit(name);

		if (unit != null)
		{
			int required = Modifier.M_PUB | Modifier.M_STAT;
			for (Mthd method = unit.mthds; method != null; method = method.nextMthd)
			{
				if (!method.name.equals("main") || (method.modifier & required) != required ||
						method.retType == null || method.retType.baseType != TypeRef.T_VOID ||
						method.param == null || method.param.nextParam != null)
					continue;

				TypeRef type = method.param.type;

				if (type.baseType == TypeRef.T_QID && type.arrDim == 1 && type.qid.unitDest == langString)
					return true;
			}
		}

		out.print(mainClass);
		out.println(" must declare public static void main(String[] args)");
		return false;
	}
}
