package jaxon;

import sjc.compbase.*;
import sjc.backend.wasm.WasmModule;
import sjc.output.SharedLibrary;
import sjc.output.Win64;

/**
 * @author Konloch
 * @since 12/11/2026
 */
public class DesktopContext extends Context
{
	private final String mainClass, projectVersion, libraryName;
	private final NativeDependencies libraries;
	private final String sdkRoot;

	public DesktopContext(HostIO host)
	{
		super(host);
		mainClass = host.mainClass;
		targetPlatform = host.targetPlatform;
		projectVersion = host.projectVersion;
		libraryName = host.libraryName;
		libraries = host.libraries;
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
		if (projectVersion != null)
		{
			Unit info = root.searchUnit(StringList.buildStringList("java.platform.BuildInfo"));
			Vrbl version = info == null ? null : info.searchVariable("VERSION", this);

			if (version != null && version.init instanceof ExStr)
				((ExStr) version.init).value = projectVersion;
		}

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
