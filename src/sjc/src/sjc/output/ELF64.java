package sjc.output;

import sjc.memory.ImageContainer;
import sjc.osio.BinWriter;
import sjc.osio.OsIO;
import sjc.osio.TextPrinter;

/**
 * @author Konloch
 * @since 12/11/2026
 */
public class ELF64 extends OutputFormat
{
	private static final int PAGE = 4096, IMAGE = 2 * PAGE;
	private static final int LOAD = 1, DYNAMIC = 2, INTERP = 3, PHDR = 6, GNU_STACK = 0x6474E551;
	private static final int READ = 4, WRITE = 2, EXECUTE = 1;
	private static final String LOADER = "/lib64/ld-linux-x86-64.so.2";
	private BinWriter bin;
	private TextPrinter out;
	private boolean dynamic;

	@Override
	public boolean setParameter(String parm, TextPrinter v)
	{
		if (!parm.equals("dynamic"))
		{
			v.println("elf64 accepts dynamic for shared library support");
			return false;
		}

		dynamic = true;
		return true;
	}

	@Override
	public boolean checkParameter(OsIO io, TextPrinter v)
	{
		bin = io.getNewBinWriter();
		out = v;
		return true;
	}

	@Override
	public boolean writeOutput(ImageContainer img, ImageContainer compressed, int originalLength)
	{
		int base = img.baseAddress - IMAGE, code = img.codeImageOffset;

		if (compressed != null || base < 0x10000 || (base & (PAGE - 1)) != 0 || img.memBlockLen < 32 || img.memBlock[29] != 8 ||
				code <= 0 || code >= img.memBlockLen || (code & (PAGE - 1)) != 0 ||
				img.startUnit < img.baseAddress || img.startUnit - img.baseAddress >= code ||
				img.startCode - img.baseAddress < code || img.startCode - img.baseAddress >= img.memBlockLen)
		{
			out.println("elf64 requires an uncompressed, page-aligned AMD64 image");
			return false;
		}

		int entry = dynamic ? 0x200 : 0x140, count = dynamic ? 7 : 4;
		byte[] header = new byte[IMAGE];
		put(header, 0, 0x464C457F);
		put(header, 4, 0x010102); //64 bit, little endian, version 1
		put(header, 16, 0x003E0002); //ET_EXEC, EM_X86_64
		put(header, 20, 1);
		put(header, 24, base + entry);
		put(header, 32, 64);
		put(header, 52, 64 | 56 << 16);
		put(header, 56, count);

		int index = 0;
		if (dynamic)
		{
			int path = 64 + count * 56;
			segment(header, index++, PHDR, READ, 64, base + 64, count * 56);
			segment(header, index++, INTERP, READ, path, base + path, LOADER.length() + 1);
			string(header, path, LOADER);
		}

		//Keep the writable SJC descriptors separate from the executable methods.
		segment(header, index++, LOAD, READ | EXECUTE, 0, base, PAGE);
		segment(header, index++, LOAD, READ | WRITE, PAGE, base + PAGE, PAGE + code);
		segment(header, index++, LOAD, READ | EXECUTE, IMAGE + code, img.baseAddress + code, img.memBlockLen - code);

		if (dynamic)
			segment(header, index++, DYNAMIC, READ | WRITE, PAGE, base + PAGE, imports(header, base));

		segment(header, index, GNU_STACK, READ | WRITE, 0, 0, 0);

		//Save the initial stack pointer just before the image for argv and environ.
		header[entry] = 0x48;
		header[entry + 1] = (byte) 0x89;
		header[entry + 2] = 0x25; //mov [rip + displacement], rsp
		put(header, entry + 3, IMAGE - 8 - (entry + 7));
		header[entry + 7] = (byte) 0xBF; //mov edi, SJC class descriptor
		put(header, entry + 8, img.startUnit);
		header[entry + 12] = (byte) 0xE8; //call entry method
		put(header, entry + 13, img.startCode - (base + entry + 17));

		header[entry + 17] = 0x31;
		header[entry + 18] = (byte) 0xFF; //xor edi, edi
		header[entry + 19] = (byte) 0xB8;
		put(header, entry + 20, 60); //exit(0)
		header[entry + 24] = 0x0F;
		header[entry + 25] = 0x05;

		if (!bin.open("OUT_LIN.O"))
			return false;

		boolean written = bin.write(header, 0, header.length) && img.appendImage(bin);
		bin.close();
		return written;
	}

	private static void segment(byte[] header, int index, int type, int flags, int offset, int address, int size)
	{
		int pos = 64 + index * 56;
		put(header, pos, type);
		put(header, pos + 4, flags);
		put(header, pos + 8, offset);
		put(header, pos + 16, address);
		put(header, pos + 24, address);
		put(header, pos + 32, size);
		put(header, pos + 40, size);
		put(header, pos + 48, type == INTERP ? 1 : type == PHDR || type == DYNAMIC ? 8 : PAGE);
	}

	private static int imports(byte[] header, int base)
	{
		int strings = PAGE + 0x100, symbols = PAGE + 0x140, hash = PAGE + 0x190, rela = PAGE + 0x1B0;
		int libdl = strings + 1;
		int libc = string(header, libdl, "libdl.so.2");
		int open = string(header, libc, "libc.so.6");
		int lookup = string(header, open, "dlopen");
		int end = string(header, lookup, "dlsym");

		//The loader fills the two pointer slots before the saved stack pointer.
		function(header, symbols, rela, 1, open - strings, base + IMAGE - 24);
		function(header, symbols, rela, 2, lookup - strings, base + IMAGE - 16);

		//One SysV hash bucket links both imports. Symbol zero terminates the chain.
		put(header, hash, 1);
		put(header, hash + 4, 3);
		put(header, hash + 8, 1);
		put(header, hash + 16, 2);

		int offset = PAGE;
		offset = tag(header, offset, 1, libdl - strings); //DT_NEEDED
		offset = tag(header, offset, 1, libc - strings);
		offset = tag(header, offset, 4, base + hash); //DT_HASH
		offset = tag(header, offset, 5, base + strings); //DT_STRTAB
		offset = tag(header, offset, 6, base + symbols); //DT_SYMTAB
		offset = tag(header, offset, 7, base + rela); //DT_RELA
		offset = tag(header, offset, 8, 48); //DT_RELASZ
		offset = tag(header, offset, 9, 24); //DT_RELAENT
		offset = tag(header, offset, 10, end - strings); //DT_STRSZ
		offset = tag(header, offset, 11, 24); //DT_SYMENT
		return offset + 16 - PAGE; //DT_NULL
	}

	private static void function(byte[] header, int symbols, int rela, int index, int name, int address)
	{
		int symbol = symbols + index * 24;
		put(header, symbol, name);
		header[symbol + 4] = 0x12; //STB_GLOBAL, STT_FUNC

		int offset = rela + (index - 1) * 24;
		put(header, offset, address);
		put(header, offset + 8, 6); //R_X86_64_GLOB_DAT
		put(header, offset + 12, index);
	}

	private static int tag(byte[] header, int offset, int type, int value)
	{
		put(header, offset, type);
		put(header, offset + 8, value);
		return offset + 16;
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
