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
			fillRGB(MAGIC.addr(pixels[index]), stride, width * height, 1, rgb);
		else
			fillRGB(MAGIC.addr(pixels[index]), stride, width, height, rgb);
	}

	// Java arguments occupy 16-byte slots, last argument first.
	private static void fillRGB(long dest, int stride, int width, int height, int color)
	{
		MAGIC.inline32(0xB94013A0); //ldr w0,[x29,#16]
		MAGIC.inline32(0xB94023A1); //ldr w1,[x29,#32]
		MAGIC.inline32(0xB94033A2); //ldr w2,[x29,#48]
		MAGIC.inline32(0xB94043A3); //ldr w3,[x29,#64]
		MAGIC.inline32(0xF9402BA4); //ldr x4,[x29,#80]
		MAGIC.inline32(0x4E040C00); //dup v0.4s,w0

		// row:
		MAGIC.inline32(0xAA0403E5); //mov x5,x4
		MAGIC.inline32(0x71004046); //subs w6,w2,#16
		MAGIC.inline32(0x540000A3); //b.lo tail

		// block:
		MAGIC.inline32(0xAC8100A0); //stp q0,q0,[x5],#32
		MAGIC.inline32(0xAC8100A0); //stp q0,q0,[x5],#32
		MAGIC.inline32(0x710040C6); //subs w6,w6,#16
		MAGIC.inline32(0x54FFFFA2); //b.hs block

		// tail:
		MAGIC.inline32(0x36180042); //tbz w2,#3,four
		MAGIC.inline32(0xAC8100A0); //stp q0,q0,[x5],#32

		// four:
		MAGIC.inline32(0x36100042); //tbz w2,#2,two
		MAGIC.inline32(0x3C8104A0); //str q0,[x5],#16

		// two:
		MAGIC.inline32(0x36080042); //tbz w2,#1,one
		MAGIC.inline32(0xFC0084A0); //str d0,[x5],#8

		// one:
		MAGIC.inline32(0x36000042); //tbz w2,#0,next
		MAGIC.inline32(0xB90000A0); //str w0,[x5]

		// next:
		MAGIC.inline32(0x8B030884); //add x4,x4,x3,lsl #2
		MAGIC.inline32(0x71000421); //subs w1,w1,#1
		MAGIC.inline32(0x54FFFDE1); //b.ne row
	}
}
