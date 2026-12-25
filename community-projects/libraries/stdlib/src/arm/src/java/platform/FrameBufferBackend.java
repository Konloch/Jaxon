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

	// The 3DS and Vita use the same ARM argument layout at r9 + 8.
	private static void fillRGB(int dest, int stride, int width, int height, int color)
	{
		MAGIC.inline32(0xE92D4DF0); //push {r4-r8,r10,r11,lr}
		MAGIC.inline32(0xE289C008); //add ip,r9,#8
		MAGIC.inline32(0xE89C001F); //ldmia ip,{r0-r4}
		MAGIC.inline32(0xE3520000); //cmp r2,#0
		MAGIC.inline32(0xC3510000); //cmpgt r1,#0
		MAGIC.inline32(0xDA000016); //ble done
		MAGIC.inline32(0xE1A05000); //mov r5,r0
		MAGIC.inline32(0xE1A06000); //mov r6,r0
		MAGIC.inline32(0xE1A07000); //mov r7,r0
		MAGIC.inline32(0xE1A08000); //mov r8,r0
		MAGIC.inline32(0xE1A0A000); //mov r10,r0
		MAGIC.inline32(0xE1A0B000); //mov r11,r0
		MAGIC.inline32(0xE1A0E000); //mov lr,r0

		// row:
		MAGIC.inline32(0xE1A0C004); //mov ip,r4
		MAGIC.inline32(0xE2522008); //subs r2,r2,#8
		MAGIC.inline32(0x3A000002); //blo tail

		// block:
		MAGIC.inline32(0xE8AC4DE1); //stmia ip!,{r0,r5-r8,r10,r11,lr}
		MAGIC.inline32(0xE2522008); //subs r2,r2,#8
		MAGIC.inline32(0x2AFFFFFC); //bhs block

		// tail:
		MAGIC.inline32(0xE3120004); //tst r2,#4
		MAGIC.inline32(0x18AC01E0); //stmiane ip!,{r5-r8}
		MAGIC.inline32(0xE3120002); //tst r2,#2
		MAGIC.inline32(0x18AC0060); //stmiane ip!,{r5-r6}
		MAGIC.inline32(0xE3120001); //tst r2,#1
		MAGIC.inline32(0x158C0000); //strne r0,[ip]
		MAGIC.inline32(0xE0844103); //add r4,r4,r3,lsl#2
		MAGIC.inline32(0xE5992010); //ldr r2,[r9,#16]
		MAGIC.inline32(0xE2511001); //subs r1,r1,#1
		MAGIC.inline32(0x1AFFFFEF); //bne row

		// done:
		MAGIC.inline32(0xE8BD4DF0); //pop {r4-r8,r10,r11,lr}
	}
}
