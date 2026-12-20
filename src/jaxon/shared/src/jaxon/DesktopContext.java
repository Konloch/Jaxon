package jaxon;

import java.io.File;
import java.util.HashMap;
import java.util.HashSet;
import sjc.compbase.*;
import sjc.backend.wasm.WasmModule;
import sjc.frontend.SScanner;
import sjc.osio.TextReader;
import sjc.output.BootOut;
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
	private final String sdkRoot;

	public DesktopContext(HostIO host)
	{
		super(host);
		mainClass = host.mainClass;
		targetPlatform = host.targetPlatform;
		projectVersion = host.projectVersion;
		libraryName = host.libraryName;
		libraries = host.libraries;
		runtime = host.runtime;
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
	protected boolean beforeUnitResolving()
	{
		if (imgOut instanceof BootOut && !loadRuntimeDependencies())
			return false;

		if (projectVersion != null)
		{
			Unit info = root.searchUnit(StringList.buildStringList("java.platform.BuildInfo"));
			Vrbl version = info == null ? null : info.searchVariable("VERSION", this);

			if (version != null && version.init instanceof ExStr)
				((ExStr) version.init).value = projectVersion;
		}

		return true;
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
