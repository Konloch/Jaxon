package jaxon;

import java.io.*;
import java.nio.file.Files;
import jaxon.project.BootCD;
import jaxon.project.MacLibrary;
import jaxon.project.NativeMac;
import sjc.output.ELFLibrary;
import sjc.output.SharedLibrary;
import sjc.output.WinDLL;

/**
 * @author Konloch
 * @since 12/10/2026
 */
class Build
{
	static final int LINUX_LIB_BASE = 1049008;

	private static final String[] WIN_EXE = {"-s", "12m", "-a", "4198912", "-o", "pe32", "-O", "console", "-l"};
	private static final String[] WIN_APP = {"-s", "12m", "-a", "4198912", "-o", "pe32", "-O", "gui", "-l"};
	private static final String[] WIN_EXE64 = {"-t", "amd64", "-s", "12m", "-a", "4202496", "-o", "pe64", "-O", "console", "-l"};
	private static final String[] WIN_APP64 = {"-t", "amd64", "-s", "12m", "-a", "4202496", "-o", "pe64", "-O", "gui", "-l"};
	private static final String[] WIN_EXE_ARM64 = {"-t", "arm64", "-s", "12m", "-a", "4202496", "-o", "pe64", "-O", "console", "-l"};
	private static final String[] WIN_APP_ARM64 = {"-t", "arm64", "-s", "12m", "-a", "4202496", "-o", "pe64", "-O", "gui", "-l"};
	private static final String[] LIBRARY = {"-s", "12m", "-a", "4198400", "-l"};
	private static final String[] LIBRARY64 = {"-t", "amd64", "-s", "12m", "-a", "4198400", "-l"};
	private static final String[] LIBRARY_ARM64 = {"-t", "arm64", "-s", "12m", "-a", "4198400", "-l"};
	private static final String[] LINUX = {"-s", "12m", "-a", "1048736", "-o", "boot", "-O", "#lin", "-l"};
	private static final String[] LINUX64 = {"-t", "amd64", "-s", "12m", "-a", "4202496", "-o", "elf64", "-l"};
	private static final String[] LINUX_LIB = {"-s", "12m", "-a", Integer.toString(LINUX_LIB_BASE), "-o", "boot", "-O", "#llb", "-l"};
	private static final String[] LINUX_LIB64 = {"-t", "amd64", "-s", "12m", "-a", "4202496", "-o", "elf64", "-O", "dynamic", "-l"};
	private static final String[] LINUX_ARM64 = {"-t", "arm64", "-s", "12m", "-a", "4325376", "-o", "elf64", "-l"};
	private static final String[] LINUX_RISCV64 = {"-t", "riscv64", "-s", "12m", "-a", "4202496", "-o", "riscvelf", "-l"};
	private static final String[] OS_RISCV32 = {"-t", "riscv32", "-s", "12m", "-a", "0x80002000", "-o", "riscvvirt", "-l"};
	private static final String[] OS_RISCV64 = {"-t", "riscv64", "-s", "12m", "-a", "0x80002000", "-o", "riscvvirt", "-l"};
	private static final String[] ESP32_C3 = {"-t", "riscv32", "-s", "256k", "-a", "0x3FC80000", "-o", "esp32-c3", "-l"};
	private static final String[] RP2040 = {"-t", "thumb", "-s", "192k", "-a", "0x20000000", "-o", "rp2040", "-l"};
	private static final String[] PICO2 = {"-t", "riscv32", "-s", "384k", "-a", "0x20000000", "-o", "pico2", "-l"};
	private static final String[] LINUX_LIB_ARM64 = {"-t", "arm64", "-s", "12m", "-a", "4325376", "-o", "elf64", "-O", "dynamic", "-l"};
	private static final String[] OS32 = {"-t", "ia32", "-o", "boot", "-O", "#floppy32"};
	private static final String[] OS64 = {"-t", "amd64", "-o", "boot", "-O", "#floppy64"};
	private static final String[] OS_ISO = {"-t", "ia32", "-o", "raw", "-O", "BOOT_ISO.IMG", "-s", "32m",
			"-T", "nsop", "-u", "rte", "-y", "-g", "-G", "-n"};
	private static final String[] ATMEGA = {"-t", "atmega", "-P", "batmel32.bin", "-e", "0x60", "-o", "boot",
			"-a", "0", "-y", "-L", "-E", "-B", "-C", "-k"};

	static int run(String[] args, boolean analyze)
	{
		try
		{
			SourcePaths sources = new SourcePaths();
			for (int i = 2; i < args.length; i++)
			{
				File src = new File(args[i]);

				if (linux64(args[1]) && new File(src, "kernel/linux/LinClock.java").isFile())
					Deploy.addArchSources(src, "linux", args[1].endsWith("-arm64") ? "arm64" : args[1].equals("lin-riscv64") ? "riscv64" : "amd64", sources);
				else
					sources.append(args[i]);
			}

			HostIO host = new HostIO();

			if (analyze)
				host.analysis = new BinaryAnalysis();

			java.io.Closeable handle = Host.lockProject();

			try
			{
				return compile(args[1], sources.array(), true, null, new File("build", "build_sym_info.txt"), null, null, host);
			}
			finally
			{
				handle.close();
			}
		}
		catch (IOException e)
		{
			return Jaxon.error(e.getMessage());
		}
	}

	static boolean linux64(String profile)
	{
		return profile.equals("lin64") || profile.equals("llb64") || profile.equals("lin-arm64") || profile.equals("llb-arm64") || profile.equals("lin-riscv64");
	}

	static int compile(String profile, String[] sources, boolean writeSymbols, File dest, File info, File sdk, File bootloader, HostIO host)
	{
		String[] flags;
		String group, filename, result;
		boolean windows64 = profile.equals("win-exe64") || profile.equals("win-app64");
		boolean windowsArm = profile.equals("win-exe-arm64") || profile.equals("win-app-arm64");
		boolean windows = windows64 || windowsArm || profile.equals("win-exe") || profile.equals("win-app");
		boolean linux64 = linux64(profile);
		boolean linux = linux64 || profile.equals("lin") || profile.equals("llb");
		boolean os = profile.equals("os-32") || profile.equals("os-64");
		boolean project = dest != null;
		boolean library = host.libraryName != null;
		boolean mac = project && (profile.equals("mac-amd64") || profile.equals("mac-arm64"));
		boolean freebsd = project && (profile.equals("freebsd-x86") || profile.equals("freebsd-amd64") || profile.equals("freebsd-arm64"));
		boolean android = project && profile.equals("android-arm64");
		boolean ios = project && profile.equals("ios-arm64");
		boolean iso = project && profile.equals("os-iso");

		if (project && (ProjectBuild.wasm(profile) || profile.equals("wasi")))
		{
			host.wasm = new sjc.backend.wasm.WASM(profile.equals("wasm64"));
			flags = new String[]{"-s", "4m", "-a", "1048576", "-I", "0"};
			group = null;
			filename = "build.wasm";
			result = null;
		}
		else if (android)
		{
			flags = new String[]{"-t", "arm64", "-T", "android", "-l", "-s", host.imageSize == null ? "16m" : host.imageSize,
					"-a", "32768", "-Z", "4", "-K", "16383"};
			group = null;
			filename = "build.apk";
			result = null;
		}
		else if (mac || ios)
		{
			flags = new String[0];
			group = null;
			filename = ios ? "build.ipa" : "build";
			result = ios ? null : "macos/build";
		}
		else if (library)
		{
			if (profile.endsWith("arm64"))
				flags = LIBRARY_ARM64;
			else
				flags = profile.endsWith("64") ? LIBRARY64 : LIBRARY;

			if (profile.startsWith("win-"))
				host.libraryOutput = new WinDLL();
			else if (profile.startsWith("lin-"))
				host.libraryOutput = new ELFLibrary();
			else
				host.libraryOutput = new MacLibrary();

			group = null;
			filename = host.libraryOutput.filename();
			result = null;
		}
		else if(windows)
		{
			if (windowsArm)
				flags = profile.equals("win-app-arm64") ? WIN_APP_ARM64 : WIN_EXE_ARM64;
			else if(windows64)
				flags = profile.equals("win-app64") ? WIN_APP64 : WIN_EXE64;
			else
				flags = profile.equals("win-app") ? WIN_APP : WIN_EXE;

			group = null;
			filename = "OUT_WIN.EXE";
			result = "windows/build.exe";
		}
		else if (freebsd)
		{
			boolean arm64 = profile.endsWith("-arm64");

			if (profile.equals("freebsd-x86"))
				flags = new String[]{"-s", "12m", "-a", "4202496", "-o", "elf32", "-O", "freebsd", "-l"};
			else
				flags = new String[]{"-t", arm64 ? "arm64" : "amd64", "-s", "12m", "-a", arm64 ? "4325376" : "4202496", "-o", "elf64", "-O", "freebsd", "-l"};

			group = null;
			filename = "OUT_LIN.O";
			result = null;
		}
		else if(linux)
		{
			if (profile.equals("lin-riscv64"))
				flags = LINUX_RISCV64;
			else if (profile.endsWith("-arm64"))
				flags = profile.equals("llb-arm64") ? LINUX_LIB_ARM64 : LINUX_ARM64;
			else if (linux64)
				flags = profile.equals("llb64") ? LINUX_LIB64 : LINUX64;
			else
				flags = profile.equals("llb") ? LINUX_LIB : LINUX;

			group = linux64 ? null : "linux";
			filename = "OUT_LIN.O";
			result = "linux/build";
		}
		else if (profile.equals("os-riscv32") || profile.equals("os-riscv64"))
		{
			flags = profile.equals("os-riscv32") ? OS_RISCV32 : OS_RISCV64;
			group = null;
			filename = "OUT_VIRT.ELF";
			result = "baremetal-" + profile.substring(3) + "/build.elf";
		}
		else if (profile.equals("esp32-c3"))
		{
			flags = ESP32_C3;
			group = null;
			filename = "OUT_ESP.BIN";
			result = "esp32-c3/build.bin";
		}
		else if (profile.equals("rp2040") || profile.equals("pico2"))
		{
			flags = profile.equals("rp2040") ? RP2040 : PICO2;
			group = null;
			filename = "OUT_PICO.UF2";
			result = profile + "/build.uf2";
		}
		else if (iso)
		{
			flags = OS_ISO;
			group = null;
			filename = "build.iso";
			result = "operating-system/build.iso";
		}
		else if(os)
		{
			boolean amd64 = profile.equals("os-64");
			flags = amd64 ? OS64 : OS32;
			group = "baremetal";
			host.targetPlatform = group;
			filename = "BOOT_FLP.IMG";
			result = "operating-system/build.img";
		}
		else if(profile.equals("atmega"))
		{
			flags = ATMEGA;
			group = "atmega";
			filename = "BOOT_ATM.HEX";
			result = "atmega/build.hex";
		}
		else
		{
			System.out.println("Unknown build profile: " + profile);
			return 1;
		}

		if(group != null)
		{
			try
			{
				host.environment = new File(sdk == null ? Deploy.profilePackage(group) : sdk, "boot");
			}
			catch (IOException e)
			{
				return Jaxon.error(e.getMessage());
			}

			if(!new File(host.environment, "bootconf.txt").isFile())
				return Jaxon.error("Missing boot configuration in " + host.environment.getPath());
		}

		boolean application = os && host.mainClass != null;
		boolean riscv = flags == LINUX_RISCV64 || flags == OS_RISCV32 || flags == OS_RISCV64 || flags == ESP32_C3 || flags == PICO2;
		String[] options = new String[flags.length + sources.length + (application ? 5 : host.firmwareEntry != null ? 2 : 0) + (riscv ? 1 : 0)];

		int pos = 0;
		for(String flag : flags)
			options[pos++] = flag;

		if (application)
		{
			options[pos++] = "-l";
			options[pos++] = "-s";
			options[pos++] = "1400k";
			options[pos++] = "-N";
			options[pos++] = "kernel.Boot.main";
		}
		else if (host.firmwareEntry != null)
		{
			options[pos++] = "-N";
			options[pos++] = host.firmwareEntry;
		}

		if (riscv)
			options[pos++] = HostIO.SOFT_FLOAT;

		for(String source : sources)
			options[pos++] = source;

		if (dest == null)
			dest = new File("build", result);

		File folder = dest.getParentFile();
		if (folder == null)
			folder = new File(".");

		try
		{
			if (!project)
				Host.checkPath(new File("build"));
			Host.checkPath(folder);
			Host.checkPath(dest);
		}
		catch (IOException e)
		{
			System.out.println(e.getMessage());
			return 1;
		}

		if(!folder.isDirectory() && !folder.mkdirs() && !folder.isDirectory())
			return Jaxon.error("Cannot create build output directory " + folder.getPath());

		host.output = new File(folder, ".compile-" + Host.processId());
		if(!host.output.mkdir())
		{
			System.out.println("Cannot create build directory " + host.output.getPath());
			return 1;
		}

		File binary = new File(host.output, filename);
		File kernel = iso ? new File(host.output, "BOOT_ISO.IMG") : null;
		File symbols = new File(host.output, "syminfo.txt");
		File header = library ? new File(dest.getPath() + ".h") : host.bindings;
		File staged = null, saved = null;
		boolean published = false, complete = false;

		try
		{
			int code = android ? AndroidApk.compile(options, host, binary, writeSymbols) :
					mac || ios ? NativeMac.compile(sources, profile, host, writeSymbols) :
					Jaxon.compile(options, host, writeSymbols);
			if(code != 0)
			{
				System.out.println("Compilation failed for " + profile + " with exit " + code);
				return code;
			}

			if (iso)
				BootCD.write(bootloader, kernel, binary);

			if(!binary.isFile() || binary.length() == 0)
				throw new IOException("Compiler produced no binary at " + binary.getPath());
			if(writeSymbols && (!symbols.isFile() || symbols.length() == 0))
				throw new IOException("Compiler produced no symbols at " + symbols.getPath());

			if (linux || freebsd || mac)
				Host.makeExecutable(binary);

			Host.checkPath(info);
			if(info.exists() && !info.isFile())
				throw new IOException("Cannot replace compiler symbols at " + info.getPath());

			// Windows may still have an unchanged DLL mapped in a caller.
			boolean unchanged = library && dest.isFile() && NativeDependencies.same(binary, dest);
			File previous = new File(host.output, "previous-symbols");
			boolean backup = info.isFile();

			if (header != null)
			{
				Host.checkPath(header);
				String text = library ? host.libraryOutput.header : WasmLang.bindings();
				String marker = library ? SharedLibrary.HEADER_MARKER : WasmLang.JAVASCRIPT;
				String existing = header.isFile() ? ProjectBuild.read(header.getPath()) : null;

				if (header.exists() && (existing == null || !existing.startsWith(marker)))
					throw new IOException((library ? "Cannot replace user header " : "Cannot replace user bindings ") + header.getPath());

				if (!text.equals(existing))
				{
					staged = new File(host.output, "exports.h");
					DeployFiles.write(staged, text);

					if (existing != null)
					{
						saved = new File(host.output, "previous.h");
						Files.copy(header.toPath(), saved.toPath());
					}

					if (!Host.move(staged, header, existing != null))
						throw new IOException((library ? "Cannot publish library header " : "Cannot publish bindings ") + header.getPath());

					published = true;
				}
			}

			if(writeSymbols)
			{
				if(backup)
					Files.copy(info.toPath(), previous.toPath());

				if(!Host.replace(symbols, info))
				{
					if(backup)
						previous.delete();

					throw new IOException("Could not publish compiler symbols");
				}
			}
			else if(backup && !Host.move(info, previous, false))
				throw new IOException("Could not remove previous symbols at " + info.getPath());

			if (!unchanged && !Host.replace(binary, dest))
			{
				if(backup && !Host.replace(previous, info))
					throw new IOException("Previous symbols saved at " + previous.getPath());

				if(writeSymbols && !backup)
					info.delete();

				throw new IOException("Could not publish compiler output " + dest.getPath());
			}

			complete = true;

			if(backup)
				previous.delete();

			if (!project && host.analysis != null)
				host.analysis.print((int) dest.length());

			return 0;
		}
		catch (IOException e)
		{
			System.out.println(e.getMessage());
			return 1;
		}
		finally
		{
			if (published && !complete)
			{
				if (saved == null)
				{
					if (!header.delete())
						System.out.println("Could not remove unpublished header " + header.getPath());
				}
				else if (!Host.replace(saved, header))
					System.out.println("Previous header saved at " + saved.getPath());
			}
			else if (saved != null && saved.isFile())
				saved.delete();

			if (staged != null && staged.isFile())
				staged.delete();

			if (kernel != null && kernel.isFile())
				kernel.delete();
			if(binary.isFile())
				binary.delete();
			if(symbols.isFile())
				symbols.delete();

			host.output.delete();
		}
	}
}
