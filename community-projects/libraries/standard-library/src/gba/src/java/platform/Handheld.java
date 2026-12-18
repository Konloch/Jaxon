package java.platform;

import gba.Input;
import gba.Video;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public final class Handheld
{
	public static final int WIDTH = 240, HEIGHT = 160, VRAM = 0x06000000;
	public static final int CANVAS_HEIGHT = HEIGHT;
	public static final int TOUCH = 0;
	public static final int LEFT = Input.LEFT, RIGHT = Input.RIGHT, ACTION = Input.A | Input.START;

	public static void init()
	{
		Video.mode3();
	}

	public static void initCanvas()
	{
		init();
	}

	public static int readKeys()
	{
		Video.waitForVBlank();
		Input.scanKeys();
		return Input.keysHeld();
	}

	public static int pointerX()
	{
		return 0;
	}

	public static int pointerY()
	{
		return 0;
	}

	public static void fill(int x, int y, int width, int height, int color)
	{
		Video.fill(x, y, width, height, color);
	}

	// The GBA's 16-bit EWRAM bus stalls every ARM instruction fetch. Run the
	// 164-byte conversion loop from the IWRAM stack, then release it on return.
	// r0 reads aligned ARGB words, r1 writes packed RGB555 pairs into mode 3 VRAM.
	// r9 caches the last color and r10 its repeated pair for solid spans.
	public static void presentRGB(int source)
	{
		MAGIC.inline32(0xE59D0008); //ldr r0,[sp,#8]
		MAGIC.inline32(0xE92D47F0); //push {r4-r10,lr}
		MAGIC.inline32(0xE28F1034); //adr r1,convert
		MAGIC.inline32(0xE28F20D4); //adr r2,done
		MAGIC.inline32(0xE0423001); //sub r3,r2,r1
		MAGIC.inline32(0xE04DD003); //sub sp,sp,r3
		MAGIC.inline32(0xE1A0400D); //mov r4,sp

		// copy:
		MAGIC.inline32(0xE4915004); //ldr r5,[r1],#4
		MAGIC.inline32(0xE4845004); //str r5,[r4],#4
		MAGIC.inline32(0xE1510002); //cmp r1,r2
		MAGIC.inline32(0x1AFFFFFB); //bne copy
		MAGIC.inline32(0xE1A0E002); //mov lr,r2
		MAGIC.inline32(0xE3A01406); //mov r1,#0x06000000
		MAGIC.inline32(0xE3A02C96); //mov r2,#38400
		MAGIC.inline32(0xE3A09000); //mov r9,#0
		MAGIC.inline32(0xE3A0A000); //mov r10,#0
		MAGIC.inline32(0xE1A0F00D); //mov pc,sp

		// convert:
		MAGIC.inline32(0xE8B00078); //ldmia r0!,{r3-r6}
		MAGIC.inline32(0xE1530009); //cmp r3,r9
		MAGIC.inline32(0x01540009); //cmpeq r4,r9
		MAGIC.inline32(0x01550009); //cmpeq r5,r9
		MAGIC.inline32(0x01560009); //cmpeq r6,r9
		MAGIC.inline32(0x1A000004); //bne colors
		MAGIC.inline32(0xE481A004); //str r10,[r1],#4
		MAGIC.inline32(0xE481A004); //str r10,[r1],#4

		// next:
		MAGIC.inline32(0xE2522004); //subs r2,r2,#4
		MAGIC.inline32(0x1AFFFFF5); //bne convert
		MAGIC.inline32(0xE12FFF1E); //bx lr

		// colors:
		MAGIC.inline32(0xE1A09006); //mov r9,r6
		MAGIC.inline32(0xE203773E); //and r7,r3,#0xf80000
		MAGIC.inline32(0xE2038B3E); //and r8,r3,#0xf800
		MAGIC.inline32(0xE20330F8); //and r3,r3,#0xf8
		MAGIC.inline32(0xE1A079A7); //mov r7,r7,lsr#19
		MAGIC.inline32(0xE1877328); //orr r7,r7,r8,lsr#6
		MAGIC.inline32(0xE1873383); //orr r3,r7,r3,lsl#7
		MAGIC.inline32(0xE204773E); //and r7,r4,#0xf80000
		MAGIC.inline32(0xE2048B3E); //and r8,r4,#0xf800
		MAGIC.inline32(0xE20440F8); //and r4,r4,#0xf8
		MAGIC.inline32(0xE1A079A7); //mov r7,r7,lsr#19
		MAGIC.inline32(0xE1877328); //orr r7,r7,r8,lsr#6
		MAGIC.inline32(0xE1874384); //orr r4,r7,r4,lsl#7
		MAGIC.inline32(0xE205773E); //and r7,r5,#0xf80000
		MAGIC.inline32(0xE2058B3E); //and r8,r5,#0xf800
		MAGIC.inline32(0xE20550F8); //and r5,r5,#0xf8
		MAGIC.inline32(0xE1A079A7); //mov r7,r7,lsr#19
		MAGIC.inline32(0xE1877328); //orr r7,r7,r8,lsr#6
		MAGIC.inline32(0xE1875385); //orr r5,r7,r5,lsl#7
		MAGIC.inline32(0xE206773E); //and r7,r6,#0xf80000
		MAGIC.inline32(0xE2068B3E); //and r8,r6,#0xf800
		MAGIC.inline32(0xE20660F8); //and r6,r6,#0xf8
		MAGIC.inline32(0xE1A079A7); //mov r7,r7,lsr#19
		MAGIC.inline32(0xE1877328); //orr r7,r7,r8,lsr#6
		MAGIC.inline32(0xE1876386); //orr r6,r7,r6,lsl#7
		MAGIC.inline32(0xE186A806); //orr r10,r6,r6,lsl#16
		MAGIC.inline32(0xE1833804); //orr r3,r3,r4,lsl#16
		MAGIC.inline32(0xE1854806); //orr r4,r5,r6,lsl#16
		MAGIC.inline32(0xE8A10018); //stmia r1!,{r3,r4}
		MAGIC.inline32(0xEAFFFFDE); //b next

		// done:
		MAGIC.inline32(0xE28DD0A4); //add sp,sp,#164
		MAGIC.inline32(0xE8BD47F0); //pop {r4-r10,lr}
	}
}
