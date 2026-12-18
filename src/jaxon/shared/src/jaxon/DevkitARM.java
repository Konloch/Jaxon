package jaxon;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import sjc.compbase.Context;
import sjc.output.ARMObject;
import sjc.output.ARM64Object;
import sjc.output.MIPSObject;
import sjc.output.PPCObject;

/**
 * @author Konloch
 * @date 12/18/2026
 */
class DevkitARM
{
	static final String PREFIX = "<devkitARM>/";
	private static final String[] TYPES = {"Object", "String", "SArray",
			"SClassDesc", "SIntfDesc", "SIntfMap", "SMthdBlock", "DynamicAri", "Kernel", "Input", "Video"};
	private static final String[] SOURCE = {
			"package java.lang; public class Object { public rte.SClassDesc _r_type; }",
			"package java.lang; public class String { public byte[] value; public int count; "
					+ "public int length() { return count; } public char charAt(int index) { return (char) (value[index] & 255); } }",
			"package rte; public class SArray { public int length, _r_dim, _r_stdType; public Object _r_unitType; }",
			"package rte; public class SClassDesc { public SClassDesc parent; public SIntfMap implementations; }",
			"package rte; public class SIntfDesc {}",
			"package rte; public class SIntfMap { public SIntfDesc owner; public SIntfMap next; }",
			"package rte; public class SMthdBlock {}",
			"package rte; public class DynamicAri { @Link(\"__aeabi_idiv\") private static native int divide(int a, int b); "
					+ "public static int binInt(int a, int b, byte op) { int quotient = divide(a, b); return op == 47 ? quotient : a - quotient * b; } }",
			"package kernel; public class Kernel { public static void main() { MAGIC.doStaticInit(); ",
			"package gba; public class Input { public static final int A = 1, START = 8, RIGHT = 16, LEFT = 32; "
					+ "@Link public static native void scanKeys(); @Link public static native char keysHeld(); "
					+ "@Link public static native char keysDown(); }",
			"package gba; public class Video { public static void mode3() { MAGIC.wMem16(0x04000000, (short) 0x403); } "
					+ "public static void waitForVBlank() { while (MAGIC.rMem16(0x04000006) >= 160) {} while (MAGIC.rMem16(0x04000006) < 160) {} } "
					+ "public static void fill(int x, int y, int width, int height, int color) { "
					+ "int row = 0x06000000 + (y * 240 + x) * 2; for (int i = 0; i < height; i++) { "
					+ "for (int j = 0; j < width; j++) MAGIC.wMem16(row + j * 2, (short) color); row += 480; } } }"
	};

	private File gcc, objcopy, fix, library, specs, calico, arm7, icon, nacptool, root;
	private final String target;
	private ConsoleSDK console;

	private DevkitARM(String target)
	{
		this.target = target;
	}

	static void starter(File root) throws IOException
	{
		File src = new File(root, "src/app");
		if (!src.isDirectory() && !src.mkdirs())
			throw new IOException("Could not create " + src.getPath());

		String source = "package app;\n\nimport java.platform.GameCanvas;\n\npublic class Main extends GameCanvas\n{\n";
		source += "\tpublic static void main(String[] args)\n\t{\n\t\tnew Main().run(\"Hello\", 240, 160);\n\t}\n\n";
		source += "\t@Override\n\tprotected void draw()\n\t{\n\t\tfillRect(0, 0, 240, 160, 0xFF101010);\n";
		source += "\t\tfillRect(80, 60, 80, 40, 0xFFFFEE70);\n\t}\n}\n";
		DeployFiles.write(new File(src, "Main.java"), source);
	}

	static void sources(SourcePaths inputs, String target)
	{
		boolean nx = target.equals("switch");
		WebRuntime.handheld(inputs, target);

		for (String type : TYPES)
		{
			if (!target.equals("gba") && (type.equals("Input") || type.equals("Video")))
				continue;

			if (nx && type.equals("SArray") || type.equals("DynamicAri") && (nx || mips(target) || powerPC(target)))
				continue;

			inputs.add(PREFIX + type + ".java");
		}
	}

	static byte[] read(String path, String mainClass)
	{
		for (int i = 0; i < TYPES.length; i++)
		{
			if (!path.equals(PREFIX + TYPES[i] + ".java"))
				continue;

			String source = SOURCE[i];
			if (TYPES[i].equals("Kernel"))
				source += mainClass + ".main(null); } }";

			return source.getBytes(StandardCharsets.UTF_8);
		}

		return null;
	}

	private static boolean mips(String target)
	{
		return target.equals("psp") || target.equals("n64") || target.equals("ps1") || target.equals("ps2");
	}

	private static boolean powerPC(String target)
	{
		return target.equals("gamecube") || target.equals("wii") || target.equals("wiiu");
	}

	private static String processor(String target)
	{
		if (target.equals("switch"))
			return "arm64";

		if (powerPC(target))
			return "ppc";

		if (target.equals("psp"))
			return "allegrex";

		if (target.equals("n64"))
			return "vr4300";

		if (target.equals("ps1"))
			return "r3000";

		if (target.equals("ps2"))
			return "r5900";

		return "arm7";
	}

	private static String variable(String target)
	{
		if (target.equals("vita"))
			return "VITASDK";

		if (target.equals("psp"))
			return "PSPDEV";

		if (target.equals("n64"))
			return "N64_INST";

		if (target.equals("ps1"))
			return "PSN00BSDK";

		if (target.equals("ps2"))
			return "PS2DEV";

		return "DEVKITPRO";
	}

	private static String kit(String target)
	{
		return target.equals("n64") ? "libdragon" : Jaxon.lower(variable(target));
	}

	private static File config(String kit)
	{
		return new File(Host.home(), ".jaxon/" + kit + ".txt");
	}

	static int toolchain(String[] args)
	{
		if (args.length == 2 && args[1].equals("list"))
		{
			String[] targets = {"", "vita", "psp", "n64", "ps1", "ps2"};
			for (String target : targets)
			{
				DevkitARM sdk = new DevkitARM(target);

				try
				{
					sdk.locate();
					System.out.println(kit(target) + " at " + sdk.root);
				}
				catch (IOException e)
				{
					System.out.println(kit(target) + ": " + e.getMessage());
				}
			}

			return 0;
		}

		boolean check = args.length == 3 && args[1].equals("check") && ProjectBuild.handheld(args[2]);
		boolean set = args.length == 4 && args[1].equals("set");
		String target = check ? args[2] : "";

		if (set && !args[2].equals("devkitpro"))
		{
			if (args[2].equals("vitasdk"))
				target = "vita";
			else if (args[2].equals("pspdev"))
				target = "psp";
			else if (args[2].equals("libdragon"))
				target = "n64";
			else if (args[2].equals("psn00bsdk"))
				target = "ps1";
			else if (args[2].equals("ps2dev"))
				target = "ps2";
			else
				return Jaxon.error("Unknown toolchain " + args[2]);
		}

		DevkitARM sdk = new DevkitARM(target);

		try
		{
			if (set)
			{
				File root = new File(args[3]);
				if (!root.isAbsolute())
					throw new IOException("Expected an absolute " + args[2] + " directory");

				sdk.check(root, target.length() == 0 ? new File(root, "devkitARM") : root);

				File config = config(args[2]);
				File folder = config.getParentFile();
				if (!folder.isDirectory() && !folder.mkdirs())
					throw new IOException("Cannot create " + folder);

				DeployFiles.write(config, root.getPath());
			}
			else if (check)
				sdk.locate();
			else
				return Jaxon.error("Usage: jaxon toolchain list | check <toolchain> | set <toolchain> <folder>");

			System.out.println(check ? sdk.target + " toolchain ready at " + sdk.root : kit(target) + " at " + sdk.root);
			return 0;
		}
		catch (IOException e)
		{
			return Jaxon.error(e.getMessage());
		}
	}

	private File require(File root, String path) throws IOException
	{
		File file = new File(root, path);
		if (!file.isFile())
			throw new IOException("Missing " + file + ". Install " + (target.length() == 0 ? "devkitARM" : target + "-dev") + " or run jaxon toolchain set devkitpro <folder>");

		return file;
	}

	private void locate() throws IOException
	{
		boolean windows = Host.separator().equals("\\");
		boolean nx = target.equals("switch");
		String kit = kit(target);
		File config = config(kit);
		boolean devkit = kit.equals("devkitpro");
		String variable = variable(target);
		String path = Host.environment(variable);
		String bin = nx ? "devkitA64" : powerPC(target) ? "devkitPPC" : "devkitARM";
		String arm = devkit ? Host.environment(nx ? "DEVKITA64" : powerPC(target) ? "DEVKITPPC" : "DEVKITARM") : null;

		if (target.length() == 0 && arm == null)
			arm = Host.environment("DEVKITA64");

		if (target.length() == 0 && arm == null)
			arm = Host.environment("DEVKITPPC");

		if (config.isFile())
		{
			byte[] data = Files.readAllBytes(config.toPath());
			path = HostIO.decodeUTF8(data).trim();
			arm = null;
		}

		if (path == null && arm != null)
			path = new File(arm).getParent();

		if (path == null && !devkit)
			throw new IOException("Set " + variable + " or run jaxon toolchain set " + kit + " <folder>");

		File root = new File(path == null ? windows ? "C:/devkitPro" : "/opt/devkitpro" : path);
		File tools = !devkit ? root : arm == null ? new File(root, bin) : new File(arm);
		check(root, tools);
	}

	private void check(File root, File tools) throws IOException
	{
		this.root = root;
		String suffix = Host.separator().equals("\\") ? ".exe" : "";

		if (target.length() == 0)
		{
			if (!new File(tools, "bin/arm-none-eabi-gcc" + suffix).isFile() && !new File(root, "devkitA64/bin/aarch64-none-elf-gcc" + suffix).isFile() &&
					!new File(root, "devkitPPC/bin/powerpc-eabi-gcc" + suffix).isFile())
				throw new IOException("Missing devkitARM, devkitA64 or devkitPPC in " + root);

			return;
		}

		if (target.equals("3ds"))
			console = new ThreeDS();
		else if (target.equals("vita"))
			console = new Vita();
		else if (target.equals("psp"))
			console = new PSP();
		else if (target.equals("n64"))
			console = new N64();
		else if (target.equals("ps1"))
			console = new PS1();
		else if (target.equals("ps2"))
			console = new PS2();
		else if (target.equals("wiiu"))
			console = new WiiU();
		else if (powerPC(target))
			console = new DevkitPPC(target.equals("wii"));

		if (console != null)
		{
			console.check(root, tools, suffix);
			return;
		}

		if (target.equals("switch"))
		{
			gcc = require(tools, "bin/aarch64-none-elf-gcc" + suffix);
			fix = require(root, "tools/bin/elf2nro" + suffix);
			nacptool = require(root, "tools/bin/nacptool" + suffix);
			library = require(root, "libnx/lib/libnx.a");
			specs = require(root, "libnx/switch.specs");
			require(root, "libnx/switch.ld");
			icon = require(root, "libnx/default_icon.jpg");
			return;
		}

		gcc = require(tools, "bin/arm-none-eabi-gcc" + suffix);

		if (target.equals("nds"))
		{
			fix = require(root, "tools/bin/ndstool" + suffix);
			library = require(root, "libnds/lib/libnds9.a");
			specs = require(root, "calico/share/ds9.specs");
			calico = require(root, "calico/lib/libcalico_ds9.a");
			require(root, "calico/lib/ds9.ld");
			arm7 = require(root, "calico/bin/ds7_maine.elf");
			icon = require(root, "calico/share/nds-icon.bmp");
			return;
		}

		objcopy = require(tools, "bin/arm-none-eabi-objcopy" + suffix);
		fix = require(root, "tools/bin/gbafix" + suffix);
		library = require(root, "libgba/lib/libgba.a");
		require(tools, "arm-none-eabi/lib/gba.specs");
		require(tools, "arm-none-eabi/lib/gba_crt0.o");
		require(tools, "arm-none-eabi/lib/gba_cart.ld");
	}

	static int build(String target, SourcePaths inputs, String mainClass, File output, boolean analyze, String version) throws IOException
	{
		DevkitARM sdk = new DevkitARM(target);
		sdk.locate();

		File folder = output.getParentFile();
		if (folder == null)
			folder = new File(".");

		Host.checkPath(folder);
		Host.checkPath(output);

		if (!folder.isDirectory() && !folder.mkdirs())
			throw new IOException("Cannot create " + folder);

		HostIO host = new HostIO();
		host.mainClass = mainClass;
		host.targetPlatform = target;
		host.output = folder;
		Context compiler = new DesktopContext(host);
		boolean nds = target.equals("nds"), nx = target.equals("switch");
		int size = target.equals("gba") ? 256 : nds ? 2048 : 4096;

		String arch = processor(target);
		int base = nx ? ARM64Object.BASE : ARMObject.BASE;

		if (powerPC(target))
		{
			base = PPCObject.BASE;
			compiler.imgOut = new PPCObject(size * 1024, target.equals("wiiu"));
		}
		else if (mips(target))
		{
			base = MIPSObject.BASE;
			compiler.imgOut = new MIPSObject(size * 1024, target);
		}
		else if (nx)
			compiler.imgOut = new ARM64Object();
		else if (target.equals("3ds") || target.equals("vita"))
			compiler.imgOut = new ARMObject(size * 1024, target);
		else
			compiler.imgOut = new ARMObject(nds, size * 1024);

		String[] flags = {"-t", arch, "-s", size + "k", "-a", String.valueOf(base),
				"-P", "none", nx ? "-L" : "-l", "-y", "-B", "-C"};
		String[] options = new String[flags.length + inputs.size()];
		int index = 0;
		for (String flag : flags)
			options[index++] = flag;

		for (String source : inputs.array())
			options[index++] = source;

		int status = compiler.compile(options, target);
		if (status != 0 || host.failed)
			return 1;

		byte[] data;

		if (powerPC(target))
			data = ((PPCObject) compiler.imgOut).data;
		else if (mips(target))
			data = ((MIPSObject) compiler.imgOut).data;
		else
			data = nx ? ((ARM64Object) compiler.imgOut).data : ((ARMObject) compiler.imgOut).data;

		if (data == null)
			return 1;

		if (analyze)
		{
			BinaryAnalysis analysis = new BinaryAnalysis();
			analysis.measure(compiler, host);
			analysis.print(data.length);
		}

		return sdk.link(output, data, version);
	}

	private int link(File output, byte[] data, String version) throws IOException
	{
		File object = new File(output.getPath() + ".o");
		File elf = target.equals("ps2") ? output : new File(output.getPath() + ".elf");
		Host.checkPath(object);
		Host.checkPath(elf);

		FileOutputStream out = new FileOutputStream(object);

		try
		{
			out.write(data, 0, data.length);
		}
		finally
		{
			out.close();
		}

		if (console != null)
			return console.link(output, object, elf, version);

		if (target.equals("switch"))
			return linkSwitch(output, object, elf, version);

		if (target.equals("nds"))
		{
			String[] args = {"-mcpu=arm946e-s", "-mthumb", "-mthumb-interwork", "-L" + calico.getParentFile(),
					"-specs=" + specs.getPath(), object.getPath(), library.getPath(), calico.getPath(), "-o", elf.getPath()};
			int status = Host.run(gcc, args);
			if (status != 0)
				return status;

			return Host.run(fix, new String[]{"-c", output.getPath(), "-9", elf.getPath(), "-7", arm7.getPath(),
					"-b", icon.getPath(), output.getName() + ";Built with Jaxon;devkitPro"});
		}

		String[] args = {"-mcpu=arm7tdmi", "-mthumb", "-mthumb-interwork", "-specs=gba.specs",
				object.getPath(), library.getPath(), "-o", elf.getPath()};
		int status = Host.run(gcc, args);
		if (status != 0)
			return status;

		status = Host.run(objcopy, new String[]{"-O", "binary", elf.getPath(), output.getPath()});
		if (status != 0)
			return status;

		return Host.run(fix, new String[]{output.getPath(), "-tJAXON", "-cJAXN", "-m00"});
	}

	private int linkSwitch(File output, File object, File elf, String version) throws IOException
	{
		File local = new File(output.getPath() + ".specs");
		File nacp = new File(output.getPath() + ".nacp");
		Host.checkPath(local);
		Host.checkPath(nacp);

		// Pass the configured SDK script as a separate argument so paths can contain spaces.
		String source = HostIO.decodeUTF8(Files.readAllBytes(specs.toPath()));
		String lookup = "-T %:getenv(DEVKITPRO /libnx/switch.ld)";
		int offset = source.indexOf(lookup);
		if (offset < 0)
			throw new IOException("Unrecognized linker script setting in " + specs);

		DeployFiles.write(local, source.substring(0, offset) + source.substring(offset + lookup.length()));
		File script = new File(specs.getParentFile(), "switch.ld");
		String[] args = {"-march=armv8-a+crc+crypto", "-mtune=cortex-a57", "-mtp=soft", "-fPIE",
				"-specs=" + local.getPath(), "-T", script.getPath(), object.getPath(), library.getPath(), "-o", elf.getPath()};
		int status = Host.run(gcc, args);
		if (status != 0)
			return status;

		String title = output.getName();
		if (title.endsWith(".nro"))
			title = title.substring(0, title.length() - 4);

		status = Host.run(nacptool, new String[]{"--create", title, "Jaxon", version == null ? "1.0.0" : version, nacp.getPath()});
		if (status != 0)
			return status;

		return Host.run(fix, new String[]{elf.getPath(), output.getPath(), "--icon=" + icon.getPath(), "--nacp=" + nacp.getPath()});
	}
}
