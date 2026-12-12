package sjc.output;

import sjc.memory.ImageContainer;
import sjc.osio.BinWriter;
import sjc.osio.OsIO;
import sjc.osio.TextPrinter;

public class Win64 extends OutputFormat
{
	private static final int IMAGE_BASE = 0x400000, BOOT = 0x1000, IMAGE = 0x2000;
	private static final int FILE_ALIGN = 512, IMPORTS = 0x100, IAT = 0x200;
	private static final String[] KERNEL = {"GetProcessHeap", "HeapAlloc", "ExitProcess", "GetCommandLineW",
			"GetStdHandle", "WriteFile", "LoadLibraryA", "GetProcAddress", "LocalFree"};
	private static final String[] SHELL = {"CommandLineToArgvW"};

	private BinWriter bin;
	private TextPrinter out;
	private int subsystem = 3;

	public boolean setParameter(String parm, TextPrinter v)
	{
		if (parm.equals("console"))
			subsystem = 3;
		else if (parm.equals("gui"))
			subsystem = 2;
		else
		{
			v.println("pe64 subsystem must be console or gui");
			return false;
		}

		return true;
	}

	public boolean checkParameter(OsIO io, TextPrinter v)
	{
		bin = io.getNewBinWriter();
		out = v;
		return true;
	}

	public boolean writeOutput(ImageContainer img, ImageContainer compressed, int originalLength)
	{
		if (compressed != null || img.baseAddress != IMAGE_BASE + IMAGE || img.memBlockLen < 32 || img.memBlock[29] != 8 ||
				img.startCode < img.baseAddress || img.startCode - img.baseAddress >= img.memBlockLen)
		{
			out.println("pe64 requires an uncompressed AMD64 image at 0x402000");
			return false;
		}

		int raw = (img.memBlockLen + FILE_ALIGN - 1) & -FILE_ALIGN;
		byte[] header = new byte[FILE_ALIGN], boot = new byte[IMAGE - BOOT];
		header[0] = 'M';
		header[1] = 'Z';
		put(header, 0x3C, 0x40);
		put(header, 0x40, 0x4550);
		put(header, 0x44, 0x00028664); //AMD64, two sections
		put(header, 0x54, 0x002300F0); //executable, large address aware, fixed image base

		int opt = 0x58;
		put(header, opt, 0x20B);
		put(header, opt + 4, boot.length + raw);
		put(header, opt + 16, BOOT);
		put(header, opt + 20, BOOT);
		put(header, opt + 24, IMAGE_BASE);
		put(header, opt + 32, 4096);
		put(header, opt + 36, FILE_ALIGN);
		put(header, opt + 40, 6);
		put(header, opt + 48, 6);
		put(header, opt + 56, (IMAGE + img.memBlockLen + 4095) & -4096);
		put(header, opt + 60, FILE_ALIGN);
		put(header, opt + 68, subsystem | 0x1000000); //NX compatible
		put(header, opt + 72, 0x100000);
		put(header, opt + 80, 0x1000);
		put(header, opt + 88, 0x100000);
		put(header, opt + 96, 0x1000);
		put(header, opt + 108, 16);
		put(header, opt + 120, BOOT + IMPORTS);
		put(header, opt + 124, 60);
		put(header, opt + 208, BOOT + IAT);
		put(header, opt + 212, (KERNEL.length + SHELL.length + 2) * 8);

		int section = opt + 240;
		section(header, section, ".boot", BOOT, boot.length, FILE_ALIGN, boot.length);
		section(header, section + 40, ".sjc", IMAGE, img.memBlockLen, FILE_ALIGN + boot.length, raw);

		//Windows enters with RSP eight bytes below a 16-byte boundary.
		boot[0] = 0x48;
		boot[1] = (byte) 0x83;
		boot[2] = (byte) 0xEC;
		boot[3] = 0x28; //align stack and reserve Windows home space
		boot[4] = (byte) 0xBF; //mov edi, SJC class descriptor
		put(boot, 5, img.startUnit);
		boot[9] = (byte) 0xE8;
		put(boot, 10, img.startCode - (IMAGE_BASE + BOOT + 14));
		boot[14] = 0x31;
		boot[15] = (byte) 0xC9; //xor ecx, ecx
		boot[16] = (byte) 0xFF;
		boot[17] = 0x15; //call [rip + ExitProcess]
		put(boot, 18, IAT + 16 - 22);

		int names = imports(boot, IMPORTS, IAT, 0x300, "kernel32.dll", KERNEL);
		imports(boot, IMPORTS + 20, IAT + (KERNEL.length + 1) * 8, names, "shell32.dll", SHELL);

		if (!bin.open("OUT_WIN.EXE"))
			return false;

		boolean written = bin.write(header, 0, header.length) && bin.write(boot, 0, boot.length) &&
				img.appendImage(bin) && bin.write(new byte[FILE_ALIGN], 0, raw - img.memBlockLen);
		bin.close();
		return written;
	}

	private static void section(byte[] header, int offset, String name, int address, int size, int file, int raw)
	{
		string(header, offset, name);
		put(header, offset + 8, size);
		put(header, offset + 12, address);
		put(header, offset + 16, raw);
		put(header, offset + 20, file);
		put(header, offset + 36, 0xE0000060);
	}

	private static int imports(byte[] boot, int descriptor, int table, int names, String dll, String[] functions)
	{
		put(boot, descriptor + 12, BOOT + names);
		put(boot, descriptor + 16, BOOT + table);
		names = string(boot, names, dll);

		for (String function : functions)
		{
			names = (names + 1) & -2;
			put(boot, table, BOOT + names);
			names = string(boot, names + 2, function);
			table += 8;
		}

		return names;
	}

	private static int string(byte[] data, int offset, String value)
	{
		for (int i = 0; i < value.length(); i++)
			data[offset++] = (byte) value.charAt(i);

		return offset + 1;
	}

	private static void put(byte[] data, int offset, int value)
	{
		for (int i = 0; i < 4; i++)
			data[offset + i] = (byte) (value >>> (i * 8));
	}
}
