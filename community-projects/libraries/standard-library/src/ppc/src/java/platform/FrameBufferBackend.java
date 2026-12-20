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

		if (width < 8)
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

	// Each row contains at least one block of eight words.
	// The caller's argument pointer is saved at 4(r29), last argument first.
	private static void fillWords(int dest, int stride, int width, int height, int rgb)
	{
		MAGIC.inline32(0x819D0004); //lwz r12,4(r29)
		MAGIC.inline32(0x806C0010); //lwz r3,16(r12)
		MAGIC.inline32(0x808C000C); //lwz r4,12(r12)
		MAGIC.inline32(0x80AC0008); //lwz r5,8(r12)
		MAGIC.inline32(0x80CC0004); //lwz r6,4(r12)
		MAGIC.inline32(0x80EC0000); //lwz r7,0(r12)
		MAGIC.inline32(0x54A8E8FE); //srwi r8,r5,3
		MAGIC.inline32(0x70A90007); //andi. r9,r5,7

		// row:
		MAGIC.inline32(0x7D0903A6); //mtctr r8
		MAGIC.inline32(0x7C6A1B78); //mr r10,r3

		// block:
		MAGIC.inline32(0x90EA0000); //stw r7,0(r10)
		MAGIC.inline32(0x90EA0004); //stw r7,4(r10)
		MAGIC.inline32(0x90EA0008); //stw r7,8(r10)
		MAGIC.inline32(0x90EA000C); //stw r7,12(r10)
		MAGIC.inline32(0x90EA0010); //stw r7,16(r10)
		MAGIC.inline32(0x90EA0014); //stw r7,20(r10)
		MAGIC.inline32(0x90EA0018); //stw r7,24(r10)
		MAGIC.inline32(0x90EA001C); //stw r7,28(r10)
		MAGIC.inline32(0x394A0020); //addi r10,r10,32
		MAGIC.inline32(0x4200FFDC); //bdnz block
		MAGIC.inline32(0x2C090000); //cmpwi r9,0
		MAGIC.inline32(0x41820014); //beq next
		MAGIC.inline32(0x7D2903A6); //mtctr r9

		// tail:
		MAGIC.inline32(0x90EA0000); //stw r7,0(r10)
		MAGIC.inline32(0x394A0004); //addi r10,r10,4
		MAGIC.inline32(0x4200FFF8); //bdnz tail

		// next:
		MAGIC.inline32(0x7C632214); //add r3,r3,r4
		MAGIC.inline32(0x34C6FFFF); //addic. r6,r6,-1
		MAGIC.inline32(0x4082FFB0); //bne row
	}
}
