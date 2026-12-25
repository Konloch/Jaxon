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

		if (width == stride)
			fillWords(MAGIC.addr(pixels[index]), stride * 4, width * height, 1, rgb);
		else
			fillWords(MAGIC.addr(pixels[index]), stride * 4, width, height, rgb);
	}

	private static void fillWords(int dest, int strideBytes, int widthWords, int height, int rgb)
	{
		MAGIC.inline32(0x8FC80018); //lw t0,24(fp)
		MAGIC.inline32(0x8FC90014); //lw t1,20(fp)
		MAGIC.inline32(0x8FCA0010); //lw t2,16(fp)
		MAGIC.inline32(0x8FCB000C); //lw t3,12(fp)
		MAGIC.inline32(0x8FCC0008); //lw t4,8(fp)
		MAGIC.inline32(0x1940001B); //blez t2,done
		MAGIC.inline32(0x000A5080); //sll t2,t2,2
		MAGIC.inline32(0x19600019); //blez t3,done
		MAGIC.inline32(0x00000000); //nop

		// row:
		MAGIC.inline32(0x01006821); //addu t5,t0,zero
		MAGIC.inline32(0x010A7021); //addu t6,t0,t2
		MAGIC.inline32(0x254FFFE1); //addiu t7,t2,-31
		MAGIC.inline32(0x19E0000C); //blez t7,tail
		MAGIC.inline32(0x01094021); //addu t0,t0,t1

		// block:
		MAGIC.inline32(0xADAC0000); //sw t4,0(t5)
		MAGIC.inline32(0xADAC0004); //sw t4,4(t5)
		MAGIC.inline32(0xADAC0008); //sw t4,8(t5)
		MAGIC.inline32(0xADAC000C); //sw t4,12(t5)
		MAGIC.inline32(0xADAC0010); //sw t4,16(t5)
		MAGIC.inline32(0xADAC0014); //sw t4,20(t5)
		MAGIC.inline32(0xADAC0018); //sw t4,24(t5)
		MAGIC.inline32(0xADAC001C); //sw t4,28(t5)
		MAGIC.inline32(0x25EFFFE0); //addiu t7,t7,-32
		MAGIC.inline32(0x1DE0FFF6); //bgtz t7,block
		MAGIC.inline32(0x25AD0020); //addiu t5,t5,32

		// tail:
		MAGIC.inline32(0x11AE0005); //beq t5,t6,next
		MAGIC.inline32(0x256BFFFF); //addiu t3,t3,-1

		// word:
		MAGIC.inline32(0xADAC0000); //sw t4,0(t5)
		MAGIC.inline32(0x25AD0004); //addiu t5,t5,4
		MAGIC.inline32(0x15AEFFFD); //bne t5,t6,word
		MAGIC.inline32(0x00000000); //nop

		// next:
		MAGIC.inline32(0x1D60FFE9); //bgtz t3,row
		MAGIC.inline32(0x00000000); //nop

		// done:
		MAGIC.inline32(0x00000000); //nop
	}
}
