package java.util.zip;

import java.io.IOException;

// RFC 1951 bit stream used by ZIP method 8.
/**
 * @author Konloch
 * @since 12/10/2026
 */
public class Inflate
{
	private static final int[] ORDER = {16,17,18,0,8,7,9,6,10,5,11,4,12,3,13,2,14,1,15};
	private final byte[] input, output;
	private int pos, end, buffer, bits, written;
	private final int[] lengths = new int[320];
	private final Tree literals = new Tree(), distances = new Tree(), codes = new Tree();

	private static class Tree
	{
		final int[] count = new int[16], symbols = new int[288], offsets = new int[16];

		void build(int[] lengths, int start, int size) throws IOException
		{
			for(int i = 0; i < count.length; i++)
				count[i] = 0;

			for(int i = 0; i < size; i++)
				count[lengths[start + i]]++;

			int free = 1, offset = 0;
			for(int i = 1; i <= 15; i++)
			{
				free = free * 2 - count[i];
				if(free < 0)
					throw new IOException("Invalid DEFLATE code lengths");

				offsets[i] = offset;
				offset += count[i];
			}

			for(int i = 0; i < size; i++)
				if(lengths[start + i] != 0)
					symbols[offsets[lengths[start + i]]++] = i;
		}
	}

	public static void unpack(byte[] input, int start, int size, byte[] output) throws IOException
	{
		if (start < 0 || size < 0 || start > input.length - size)
			throw new IOException("Invalid DEFLATE stream range");

		new Inflate(input, start, size, output).unpack();
	}

	Inflate(byte[] input, int start, int size, byte[] output)
	{
		this.input = input;
		this.output = output;
		pos = start;
		end = start + size;
	}

	private int read(int n) throws IOException
	{
		while(bits < n)
		{
			if(pos == end)
				throw new IOException("Truncated DEFLATE stream");

			buffer |= (input[pos++] & 255) << bits;
			bits += 8;
		}

		int value = buffer & ((1 << n) - 1);
		buffer >>>= n;
		bits -= n;
		return value;
	}

	private int symbol(Tree tree) throws IOException
	{
		int code = 0, first = 0, index = 0;
		for(int length = 1; length <= 15; length++)
		{
			code = code * 2 + read(1);
			int count = tree.count[length];
			if(code < first + count)
				return tree.symbols[index + code - first];

			index += count;
			first = (first + count) * 2;
		}

		throw new IOException("Invalid DEFLATE code");
	}

	private void trees(int type) throws IOException
	{
		if(type == 1)
		{
			for(int i = 0; i < 288; i++)
				lengths[i] = i < 144 ? 8 : i < 256 ? 9 : i < 280 ? 7 : 8;

			literals.build(lengths, 0, 288);

			for(int i = 0; i < 32; i++)
				lengths[i] = 5;

			distances.build(lengths, 0, 32);
			return;
		}

		int n = read(5) + 257, d = read(5) + 1, c = read(4) + 4;
		if(n > 286)
			throw new IOException("Invalid DEFLATE literal alphabet");

		for(int i = 0; i < 19; i++)
			lengths[ORDER[i]] = i < c ? read(3) : 0;

		codes.build(lengths, 0, 19);

		int offset = 0;
		while(offset < n + d)
		{
			int value = symbol(codes);
			if(value < 16)
				lengths[offset++] = value;
			else
			{
				if(value == 16 && offset == 0)
					throw new IOException("Missing DEFLATE repeat value");

				int repeat = value == 16 ? read(2) + 3 : value == 17 ? read(3) + 3 : read(7) + 11;
				if(repeat > n + d - offset)
					throw new IOException("Invalid DEFLATE repeat length");

				int length = value == 16 ? lengths[offset - 1] : 0;
				while(repeat-- > 0)
					lengths[offset++] = length;
			}
		}

		if(lengths[256] == 0)
			throw new IOException("Missing DEFLATE end code");

		literals.build(lengths, 0, n);
		distances.build(lengths, n, d);
	}

	void unpack() throws IOException
	{
		int last;
		do
		{
			last = read(1);
			int type = read(2);

			if(type == 0)
			{
				read(bits);
				int length = read(16);
				if(read(16) != (length ^ 65535) || length > output.length - written)
					throw new IOException("Invalid stored DEFLATE block");

				for(int i = 0; i < length; i++)
					output[written++] = (byte) read(8);
			}
			else
			{
				if(type == 3)
					throw new IOException("Reserved DEFLATE block type");

				trees(type);
				while(true)
				{
					int value = symbol(literals);
					if(value == 256)
						break;

					if(value < 256)
					{
						if(written >= output.length)
							throw new IOException("ZIP entry exceeds its declared length");

						output[written++] = (byte) value;
						continue;
					}

					if(value > 285)
						throw new IOException("Invalid DEFLATE length code");

					int extra = (value - 261) >> 2;
					int length = value <= 264 ? value - 254 : value == 285 ? 258 :
							3 + ((4 + ((value - 265) & 3)) << extra) + read(extra);
					int distance = symbol(distances);
					if(distance > 29)
						throw new IOException("Invalid DEFLATE distance code");

					extra = (distance >> 1) - 1;
					distance = distance < 4 ? distance + 1 : 1 + ((2 + (distance & 1)) << extra) + read(extra);
					if(distance > written || length > output.length - written)
						throw new IOException("Invalid DEFLATE back reference");

					for(int i = 0; i < length; i++)
					{
						output[written] = output[written - distance];
						written++;
					}
				}
			}
		}
		while(last == 0);

		if(written != output.length || pos != end)
			throw new IOException("Unexpected DEFLATE stream length");
	}
}
