package jaxon.project;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/**
 * Writes an SJC BIOS boot CD with a raw kernel at CDBOOT/BOOT_ISO.IMG.
 *
 * @author Konloch
 * @since 12/11/2026
 */
public class BootCD
{
	private static final int BLOCK = 2048;
	private static final int PRIMARY = 16, BOOT = 17, TERMINATOR = 18, LITTLE_TABLE = 19, BIG_TABLE = 20;
	private static final int ROOT = 21, CDBOOT = 22, CATALOG = 23, LOADER = 24, KERNEL = 25;
	private static final byte[] SELF = {0}, PARENT = {1}, DATE = {100, 1, 1, 0, 0, 0, 0};

	public static void write(File loader, File kernel, File dest) throws IOException
	{
		if (!loader.isFile() || loader.length() != BLOCK)
			throw new IOException("The SJC CD loader must be 2048 bytes");

		long size = kernel.length();
		if (!kernel.isFile() || size <= 0 || size > 0xFFFFFFFFL)
			throw new IOException("Invalid kernel size for a single ISO 9660 extent");

		int blocks = (int) ((size + BLOCK - 1) / BLOCK);
		ByteBuffer image = ByteBuffer.allocate(LOADER * BLOCK);
		byte[] cdboot = "CDBOOT".getBytes(StandardCharsets.UTF_8);
		int tableSize = pathTable(image, LITTLE_TABLE, ByteOrder.LITTLE_ENDIAN, cdboot);
		pathTable(image, BIG_TABLE, ByteOrder.BIG_ENDIAN, cdboot);
		primary(image, KERNEL + blocks, tableSize);

		descriptor(image, BOOT, 0);
		text(image, "EL TORITO SPECIFICATION");
		image.order(ByteOrder.LITTLE_ENDIAN).putInt(BOOT * BLOCK + 71, CATALOG);
		descriptor(image, TERMINATOR, 255);
		catalog(image);

		image.position(ROOT * BLOCK);
		record(image, SELF, ROOT, BLOCK, 2);
		record(image, PARENT, ROOT, BLOCK, 2);
		record(image, "BBK_ISO.BIN".getBytes(StandardCharsets.UTF_8), LOADER, BLOCK, 0);
		record(image, "BOOT.CAT".getBytes(StandardCharsets.UTF_8), CATALOG, BLOCK, 0);
		record(image, cdboot, CDBOOT, BLOCK, 2);

		image.position(CDBOOT * BLOCK);
		record(image, SELF, CDBOOT, BLOCK, 2);
		record(image, PARENT, ROOT, BLOCK, 2);
		// The SJC loader compares the complete file identifier, including its length.
		record(image, "BOOT_ISO.IMG".getBytes(StandardCharsets.UTF_8), KERNEL, (int) size, 0);

		FileOutputStream out = new FileOutputStream(dest);
		try
		{
			out.write(image.array());
			byte[] buffer = new byte[8192];
			copy(loader, out, BLOCK, buffer);
			copy(kernel, out, size, buffer);

			int tail = (int) (size % BLOCK);
			if (tail != 0)
				out.write(image.array(), 0, BLOCK - tail);
		}
		finally
		{
			out.close();
		}
	}

	private static void descriptor(ByteBuffer image, int block, int type)
	{
		image.position(block * BLOCK);
		image.put((byte) type);
		text(image, "CD001");
		image.put((byte) 1);
	}

	private static void primary(ByteBuffer image, int blocks, int tableSize)
	{
		int start = PRIMARY * BLOCK;
		descriptor(image, PRIMARY, 1);
		image.position(start + 8);
		field(image, "SJC", 32);
		field(image, "SJCCD", 32);
		image.position(start + 80);
		bothInt(image, blocks);
		image.position(start + 120);
		bothShort(image, 1);
		bothShort(image, 1);
		bothShort(image, BLOCK);
		bothInt(image, tableSize);
		image.order(ByteOrder.LITTLE_ENDIAN).putInt(LITTLE_TABLE).putInt(0);
		image.order(ByteOrder.BIG_ENDIAN).putInt(BIG_TABLE).putInt(0);
		record(image, SELF, ROOT, BLOCK, 2);

		field(image, "", 128);
		field(image, "", 128);
		field(image, "JAXON", 128);
		field(image, "SJC compiled bootable OS", 128);
		field(image, "", 37 * 3);

		// Use a fixed creation and modification time for reproducible images.
		for (int i = 0; i < 4; i++)
		{
			text(image, i < 2 ? "2000010100000000" : "0000000000000000");
			image.put((byte) 0);
		}

		image.put((byte) 1);
	}

	private static void catalog(ByteBuffer image)
	{
		int start = CATALOG * BLOCK;
		image.position(start);
		image.put((byte) 1); // Validation entry, x86 platform.
		image.position(start + 28);
		image.order(ByteOrder.LITTLE_ENDIAN).putShort((short) -(1 + 0xAA55)).putShort((short) 0xAA55);

		// Bootable, no emulation, load four 512-byte sectors at segment 07C0.
		image.put((byte) 0x88).put((byte) 0).putShort((short) 0x7C0);
		image.putShort((short) 0).putShort((short) 4).putInt(LOADER);
	}

	private static int pathTable(ByteBuffer image, int block, ByteOrder order, byte[] cdboot)
	{
		int start = block * BLOCK;
		image.position(start);
		image.order(order);
		image.put((byte) 1).put((byte) 0).putInt(ROOT).putShort((short) 1).put((byte) 0).put((byte) 0);
		image.put((byte) cdboot.length).put((byte) 0).putInt(CDBOOT).putShort((short) 1).put(cdboot);
		return image.position() - start;
	}

	private static void record(ByteBuffer image, byte[] name, int block, int size, int flags)
	{
		int length = (34 + name.length) & ~1;
		int end = image.position() + length;
		image.put((byte) length).put((byte) 0);
		bothInt(image, block);
		bothInt(image, size);
		image.put(DATE).put((byte) flags).put((byte) 0).put((byte) 0);
		bothShort(image, 1);
		image.put((byte) name.length).put(name);
		image.position(end);
	}

	private static void bothInt(ByteBuffer image, int value)
	{
		image.order(ByteOrder.LITTLE_ENDIAN).putInt(value);
		image.order(ByteOrder.BIG_ENDIAN).putInt(value);
	}

	private static void bothShort(ByteBuffer image, int value)
	{
		image.order(ByteOrder.LITTLE_ENDIAN).putShort((short) value);
		image.order(ByteOrder.BIG_ENDIAN).putShort((short) value);
	}

	private static void field(ByteBuffer image, String value, int width)
	{
		text(image, value);
		for (int i = value.length(); i < width; i++)
			image.put((byte) ' ');
	}

	private static void text(ByteBuffer image, String value)
	{
		for (int i = 0; i < value.length(); i++)
			image.put((byte) value.charAt(i));
	}

	private static void copy(File file, FileOutputStream out, long size, byte[] buffer) throws IOException
	{
		FileInputStream in = new FileInputStream(file);
		try
		{
			while (size > 0)
			{
				int limit = size < buffer.length ? (int) size : buffer.length;
				int count = in.read(buffer, 0, limit);
				if (count <= 0)
					throw new IOException("Truncated CD image input");

				out.write(buffer, 0, count);
				size -= count;
			}

			if (in.read() != -1)
				throw new IOException("CD image input grew during the build");
		}
		finally
		{
			in.close();
		}
	}
}
