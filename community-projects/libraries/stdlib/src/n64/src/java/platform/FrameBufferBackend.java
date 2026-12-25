package java.platform;

import java.awt.image.BufferedImage;

/**
 * @author Konloch
 * @date 12/18/2026
 */
final class FrameBufferBackend extends ImageBuffer
{
	FrameBufferBackend(BufferedImage image)
	{
		super(image);
	}

	@Override
	void fill(int[] pixels, int index, int stride, int width, int height, int rgb)
	{
		if (width <= 0 || height <= 0)
			return;

		if (stride < width || index < 0 || index > pixels.length - width || height - 1 > (pixels.length - width - index) / stride)
			rte.DynamicRuntime.rtError();

		if (width < 4)
		{
			for (int row = 0; row < height; row++)
			{
				for (int col = 0; col < width; col++)
					pixels[index + col] = rgb;

				index += stride;
			}

			return;
		}

		if (width == stride)
			fillWords(MAGIC.addr(pixels[index]), stride * 4, width * height, 1, rgb);
		else
			fillWords(MAGIC.addr(pixels[index]), stride * 4, width, height, rgb);
	}

	// Each row contains at least one block of four words.
	// Keep the original pixel bits, even for BGR images and unaligned row pairs.
	private static void fillWords(int dest, int stride, int width, int height, int rgb)
	{
		MAGIC.inline32(0x8FC80028); //lw t0,40(fp)
		MAGIC.inline32(0x8FC90020); //lw t1,32(fp)
		MAGIC.inline32(0x8FCA0018); //lw t2,24(fp)
		MAGIC.inline32(0x8FCB0010); //lw t3,16(fp)
		MAGIC.inline32(0x8FCC0008); //lw t4,8(fp)
		MAGIC.inline32(0x000A5080); //sll t2,t2,2
		MAGIC.inline32(0x314D000F); //andi t5,t2,15
		MAGIC.inline32(0x014D7023); //subu t6,t2,t5

		// row:
		MAGIC.inline32(0x01007821); //move t7,t0
		MAGIC.inline32(0x010E1821); //addu v1,t0,t6

		// block:
		MAGIC.inline32(0xADEC0000); //sw t4,0(t7)
		MAGIC.inline32(0xADEC0004); //sw t4,4(t7)
		MAGIC.inline32(0xADEC0008); //sw t4,8(t7)
		MAGIC.inline32(0x25EF0010); //addiu t7,t7,16
		MAGIC.inline32(0x15E3FFFB); //bne t7,v1,block
		MAGIC.inline32(0xADECFFFC); //sw t4,-4(t7)
		MAGIC.inline32(0x11A00004); //beqz t5,next
		MAGIC.inline32(0x006D1821); //addu v1,v1,t5

		// tail:
		MAGIC.inline32(0x25EF0004); //addiu t7,t7,4
		MAGIC.inline32(0x15E3FFFE); //bne t7,v1,tail
		MAGIC.inline32(0xADECFFFC); //sw t4,-4(t7)

		// next:
		MAGIC.inline32(0x256BFFFF); //addiu t3,t3,-1
		MAGIC.inline32(0x1560FFF1); //bnez t3,row
		MAGIC.inline32(0x01094021); //addu t0,t0,t1
	}
}
