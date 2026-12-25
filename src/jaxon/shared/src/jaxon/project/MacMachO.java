package jaxon.project;

import sjc.backend.ImageReferences;
import sjc.memory.ImageContainer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * @author Konloch
 * @since 12/10/2026
 */
class MacMachO
{
	static final int PAGE = 16384, IMAGE = PAGE * 2;
	private static final long BASE = 0x100000000L;
	private static final int ENTRY = 4096, DATA_SEGMENT = 2;
	private static final String[] IMPORTS = {
			"_calloc", "__exit", "_write", "_read", "_open", "_close", "_stat64", "_fstat64",
			"_lseek", "_mkdir", "_remove", "_rename", "_opendir$INODE64", "_readdir$INODE64", "_closedir",
			"___error", "_socket", "_setsockopt", "_bind", "_connect", "_listen", "_accept", "_getsockname",
			"_send", "_recv", "_ioctl", "_poll", "_shutdown", "_clock_gettime", "_fcntl", "_clock_gettime_nsec_np",
			"_tan", "_exp", "_log", "__NSGetExecutablePath", "_getpid", "_getenv", "_realpath", "_lstat64",
			"_access", "_chmod", "_renamex_np", "_flock", "_usleep", "_dlopen", "_dlsym", "_dlclose"
	};

	static byte[] executable(ImageContainer image, int codeOffset, ImageReferences layout, boolean ios) throws IOException
	{
		int code = IMAGE + codeOffset, end = IMAGE + image.memBlockLen;
		if (image.baseAddress != IMAGE || codeOffset <= 0 || code >= end || (code % PAGE) != 0
				|| image.startCode < code || image.startCode >= end || image.startUnit < IMAGE || image.startUnit >= code)
			throw new IOException("Invalid SJC layout for Mach-O");

		//Keep the SDK's method addresses in the zero-filled tail of __DATA.
		//Only the executable mapping needs the instructions on disk.
		boolean arm = layout != null;
		int executionBias = arm ? layout.getMethodExecutionBias() : 0;
		int dataEnd = arm ? align(end, PAGE) : code;

		if (arm && (executionBias < dataEnd - code || (executionBias % PAGE) != 0))
			throw new IOException("Invalid ARM64 executable mapping bias " + executionBias);

		String[] names = IMPORTS;
		if (arm)
		{
			names = Arrays.copyOf(names, names.length);
			names[6] = "_stat";
			names[7] = "_fstat";
			names[12] = "_opendir";
			names[13] = "_readdir";
			names[38] = "_lstat";
		}

		byte[] bind = bindings(names);
		int[] references = arm ? layout.getImageReferenceAddresses() : new int[0];
		int[] data = arm ? layout.getMethodDataAddresses() : new int[0];
		ByteBuffer methods = ByteBuffer.allocate((data.length + 2) * 4).order(ByteOrder.LITTLE_ENDIAN);
		byte[] rebase = arm ? rebases(image, code, references, data, methods) : new byte[0];

		int textAddress = code + executionBias;
		int textSize = align(end - code + methods.position(), PAGE), link = code + textSize;
		int linkAddress = textAddress + textSize;
		int rebases = link, binds = align(rebases + rebase.length, 8);
		int syms = align(binds + bind.length, 8), strings = syms + names.length * 16;

		ByteArrayOutputStream strtab = new ByteArrayOutputStream();
		strtab.write(0);
		int[] strx = new int[names.length];
		for (int i = 0; i < names.length; i++)
		{
			strx[i] = strtab.size();
			string(strtab, names[i]);
		}

		int signature = align(strings + strtab.size(), 16);
		int total = ios ? signature : signature + MacCodeSignature.length(signature);
		ByteBuffer out = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN);
		out.putInt(0xfeedfacf).putInt(arm ? 0x0100000c : 0x01000007).putInt(arm ? 0 : 3).putInt(2);
		out.putInt(14).putInt(0).putInt(0x85 | (arm ? 0x200000 : 0)).putInt(0);

		segment(out, "__PAGEZERO", 0, BASE, 0, 0, 0, 0);
		segment(out, "__TEXT", BASE, PAGE, 0, PAGE, 5, 1);
		byte[] entry = entry(arm, image.startUnit, image.startCode + executionBias, executionBias, end + executionBias);
		section(out, "__text", "__TEXT", BASE + ENTRY, ENTRY, entry.length, 4, 0x80000400);
		segment(out, "__DATA", BASE + PAGE, dataEnd - PAGE, PAGE, code - PAGE, 3, 1);
		section(out, "__data", "__DATA", BASE + PAGE, PAGE, code - PAGE, 3, 0);
		segment(out, "__TEXT_EXEC", BASE + textAddress, textSize, code, textSize, 5, 1);
		section(out, "__sjc", "__TEXT_EXEC", BASE + textAddress, code, end - code, 3, 0x400);
		segment(out, "__LINKEDIT", BASE + linkAddress, align(total - link, PAGE), link, total - link, 1, 0);

		out.putInt(0x80000022).putInt(48).putInt(rebase.length == 0 ? 0 : rebases).putInt(rebase.length);
		out.putInt(binds).putInt(bind.length);
		for (int i = 0; i < 6; i++)
			out.putInt(0);

		out.putInt(2).putInt(24).putInt(syms).putInt(names.length).putInt(strings).putInt(strtab.size());
		out.putInt(0xb).putInt(80);
		out.putInt(0).putInt(0).putInt(0).putInt(0).putInt(0).putInt(names.length);
		for (int i = 0; i < 12; i++)
			out.putInt(0);

		loadPath(out, 0xe, "/usr/lib/dyld", false);
		loadPath(out, 0xc, "/usr/lib/libSystem.B.dylib", true);

		//UIKit replaces the macOS signature command in the unsigned image.
		if (ios)
			loadPath(out, 0xc, "/System/Library/Frameworks/UIKit.framework/UIKit", true);

		out.putInt(0x1b).putInt(24);
		Sha256 digest = new Sha256();
		digest.update(image.memBlock, 0, image.memBlockLen);
		out.put(digest.digest(), 0, 16);

		int minimum = ios ? 0x000f0000 : arm ? 0x000b0000 : 0x000a0e00;
		out.putInt(0x32).putInt(24).putInt(ios ? 2 : 1).putInt(minimum).putInt(minimum).putInt(0);
		out.putInt(0x80000028).putInt(24).putLong(ENTRY).putLong(0);

		if (!ios)
			out.putInt(0x1d).putInt(16).putInt(signature).putInt(total - signature);

		if (out.position() > ENTRY)
			throw new IOException("Mach-O load commands exceed the entry page");

		out.putInt(20, out.position() - 32);
		out.position(ENTRY);
		out.put(entry);

		out.position(IMAGE);
		out.put(image.memBlock, 0, image.memBlockLen);
		out.put(methods.array(), 0, methods.position());

		out.position(rebases);
		out.put(rebase);
		out.position(binds);
		out.put(bind);

		out.position(syms);
		for (int index : strx)
			out.putInt(index).put((byte) 1).put((byte) 0).putShort((short) 0x100).putLong(0);

		out.position(strings);
		out.put(strtab.toByteArray());

		if (!ios)
			MacCodeSignature.sign(out.array(), signature, PAGE);

		return out.array();
	}

	static int align(int n, int to)
	{
		return (n + to - 1) & -to;
	}

	private static void field(ByteBuffer out, String name)
	{
		int end = out.position() + 16;
		out.put(name.getBytes(StandardCharsets.UTF_8));
		out.position(end);
	}

	static void segment(ByteBuffer out, String name, long address, long size,
			int offset, int fileSize, int protection, int sections)
	{
		out.putInt(0x19).putInt(72 + sections * 80);
		field(out, name);
		out.putLong(address).putLong(size).putLong(offset).putLong(fileSize);
		out.putInt(protection).putInt(protection).putInt(sections).putInt(0);
	}

	static void section(ByteBuffer out, String name, String segment, long address, int offset, int size, int align, int flags)
	{
		field(out, name);
		field(out, segment);
		out.putLong(address).putLong(size).putInt(offset).putInt(align).putInt(0).putInt(0);
		out.putInt(flags).putInt(0).putInt(0).putInt(0);
	}

	static void loadPath(ByteBuffer out, int command, String path, boolean library)
	{
		int start = out.position(), header = library ? 24 : 12;
		byte[] bytes = path.getBytes(StandardCharsets.UTF_8);
		int len = align(header + bytes.length + 1, 8);

		out.putInt(command).putInt(len).putInt(header);
		if (library)
			out.putInt(0).putInt(0x10000).putInt(0x10000);

		out.put(bytes);
		out.position(start + len);
	}

	private static void string(ByteArrayOutputStream out, String value) throws IOException
	{
		byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
		out.write(bytes, 0, bytes.length);
		out.write(0);
	}

	private static void uleb(ByteArrayOutputStream out, int value) throws IOException
	{
		while (value >= 128)
		{
			out.write(0x80 | (value & 127));
			value >>>= 7;
		}

		out.write(value);
	}

	private static byte[] bindings(String[] names) throws IOException
	{
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		out.write(0x11); //libSystem is the first load dylib command
		out.write(0x51); //BIND_TYPE_POINTER
		out.write(0x70 | DATA_SEGMENT);
		uleb(out, 16);

		for (String name : names)
		{
			out.write(0x40);
			string(out, name);
			out.write(0x90); //DO_BIND advances one pointer
		}

		out.write(0);
		return out.toByteArray();
	}

	private static byte[] rebases(ImageContainer image, int code, int[] locations, int[] words, ByteBuffer methods) throws IOException
	{
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ByteBuffer data = ByteBuffer.wrap(image.memBlock).order(ByteOrder.LITTLE_ENDIAN);
		int[] sorted = Arrays.copyOf(locations, locations.length);
		Arrays.sort(sorted);

		int index = 0;
		for (int where : words)
		{
			if ((where & 7) != 0 || where < code || where > IMAGE + image.memBlockLen - 8)
				throw new IOException("Invalid ARM64 method data at " + where);

			while (index < sorted.length && sorted[index] < where)
				index++;

			if (index == sorted.length || sorted[index] != where)
				methods.putInt(where);
		}

		methods.putInt(0);

		out.write(0x11); //REBASE_TYPE_POINTER

		int previous = -1, word = 0;
		for (int where : sorted)
		{
			if (where == previous)
				continue;

			if ((where & 7) != 0 || where < IMAGE || where > IMAGE + image.memBlockLen - 8)
				throw new IOException("ARM64 relocation outside SJC image at " + where);

			long ptr = data.getLong(where - IMAGE);
			if (ptr < BASE + IMAGE || ptr >= BASE + IMAGE + image.memBlockLen)
				throw new IOException("ARM64 image relocation does not reference the image at " + where);

			if (where >= code)
			{
				while (word < words.length && words[word] < where)
					word++;

				if (word == words.length || words[word] != where)
					throw new IOException("ARM64 relocation inside method instructions at " + where);

				methods.putInt(where);
			}
			else
			{
				out.write(0x20 | DATA_SEGMENT);
				uleb(out, where - PAGE);
				out.write(0x51); //REBASE_IMMEDIATE_TIMES, one pointer
			}

			previous = where;
		}

		methods.putInt(0);
		out.write(0);
		return out.toByteArray();
	}

	private static byte[] entry(boolean arm, int unit, int code, int bias, int methods)
	{
		ByteBuffer out = ByteBuffer.allocate(192).order(ByteOrder.LITTLE_ENDIAN);

		if (arm)
		{
			//Preserve Darwin's integer and floating callee-saves across the Java entry.
			for (int reg = 19; reg <= 29; reg += 2)
				out.putInt(0xa9bf0000 | ((reg + 1) << 10) | (31 << 5) | reg);

			for (int reg = 8; reg <= 14; reg += 2)
				out.putInt(0x6dbf0000 | ((reg + 1) << 10) | (31 << 5) | reg);

			adrp(out, 21, PAGE);
			out.putInt(0x2a0003e0); //mov w0,w0 zero extends argc
			out.putInt(0xa90006a0); //stp x0,x1,[x21]

			//Copy the scalar fields of interface maps into writable memory.
			adrp(out, 12, 0);
			adrp(out, 13, bias);
			adrp(out, 9, methods);
			out.putInt(0x91000129 | ((methods & 4095) << 10));
			out.putInt(0xb840452a); //ldr w10,[x9],#4
			out.putInt(0x3400008a); //cbz w10,+16
			out.putInt(0xf86a69ab); //ldr x11,[x13,x10]
			out.putInt(0xf82a698b); //str x11,[x12,x10]
			out.putInt(0x17fffffc); //b -16

			//The second list identifies pointers. Their low word is the image offset.
			out.putInt(0xb840452a); //ldr w10,[x9],#4
			out.putInt(0x340000aa); //cbz w10,+20
			out.putInt(0xb86a69ab); //ldr w11,[x13,x10]
			out.putInt(0x8b0b018b); //add x11,x12,x11
			out.putInt(0xf82a698b); //str x11,[x12,x10]
			out.putInt(0x17fffffb); //b -20

			adrp(out, 19, unit);
			out.putInt(0x91000273 | ((unit & 4095) << 10));

			int distance = code - (ENTRY + out.position());
			if (distance >= -0x08000000 && distance < 0x08000000)
				out.putInt(0x94000000 | (distance >> 2 & 0x03ffffff));
			else
			{
				adrp(out, 16, code);
				out.putInt(0x91000210 | ((code & 4095) << 10)); //add x16,x16,#lo12
				out.putInt(0xd63f0200); //blr x16
			}

			out.putInt(0x52800000); //mov w0,0

			for (int reg = 14; reg >= 8; reg -= 2)
				out.putInt(0x6cc10000 | ((reg + 1) << 10) | (31 << 5) | reg);

			for (int reg = 29; reg >= 19; reg -= 2)
				out.putInt(0xa8c10000 | ((reg + 1) << 10) | (31 << 5) | reg);

			out.putInt(0xd65f03c0);
		}
		else
		{
			//Preserve SysV callee-saves and align RSP before calling SJC.
			bytes(out, INTEL_PROLOGUE);

			out.put((byte) 0x89).put((byte) 0x3d); //mov [rip+argc],edi
			relative(out, PAGE);
			out.put((byte) 0x48).put((byte) 0x89).put((byte) 0x35);
			relative(out, PAGE + 8);

			out.put((byte) 0x48).put((byte) 0x8d).put((byte) 0x3d); //lea rdi,[rip+class]
			relative(out, unit);
			out.put((byte) 0xe8);
			relative(out, code);

			bytes(out, INTEL_EPILOGUE);
		}

		return Arrays.copyOf(out.array(), out.position());
	}

	private static void adrp(ByteBuffer out, int register, int target)
	{
		int pages = (target >>> 12) - ((ENTRY + out.position()) >>> 12);
		out.putInt(0x90000000 | ((pages & 3) << 29) | (((pages >> 2) & 0x7ffff) << 5) | register);
	}

	private static void relative(ByteBuffer out, int target)
	{
		out.putInt(target - (ENTRY + out.position() + 4));
	}

	private static final int[] INTEL_PROLOGUE = {0x53, 0x55, 0x41, 0x54, 0x41, 0x55, 0x41, 0x56, 0x41, 0x57, 0x48, 0x83, 0xec, 0x08};
	private static final int[] INTEL_EPILOGUE = {0x48, 0x83, 0xc4, 0x08, 0x41, 0x5f, 0x41, 0x5e, 0x41, 0x5d, 0x41, 0x5c, 0x5d, 0x5b, 0x31, 0xc0, 0xc3};

	private static void bytes(ByteBuffer out, int[] bytes)
	{
		for (int b : bytes)
			out.put((byte) b);
	}
}
