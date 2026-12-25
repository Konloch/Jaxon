package kernel;

/**
 * Original Raspberry Pi Pico with the LED on GP25.
 *
 * @author Konloch
 * @date 12/21/2026
 */
public class Board
{
	public static final int HEAP = 0x20030000, LIMIT = 0x2003FF00;
	private static final int VTOR = 0xE000ED08, VECTORS = LIMIT;
	private static final int XOSC = 0x40024000, CLOCKS = 0x40008000;
	private static final int RESETS = 0x4000C000, TIMER = 0x40054000;
	private static final int SIO = 0xD0000000, LED = 1 << 25;

	public static void setup()
	{
		// Select the Pico's 12 MHz crystal for clk_ref and tick once per microsecond.
		MAGIC.wMem32(XOSC + 12, 47);
		MAGIC.wMem32(XOSC, 0xFABAA0);
		while ((MAGIC.rMem32(XOSC + 4) & 0x80000000) == 0)
			;

		MAGIC.wMem32(CLOCKS + 0x30, 2);
		while ((MAGIC.rMem32(CLOCKS + 0x38) & 4) == 0)
			;

		MAGIC.wMem32(0x4005802C, 0x20C);

		// Release TIMER, PADS_BANK0 and IO_BANK0 from reset.
		MAGIC.wMem32(RESETS + 0x3000, 0x200120);
		while ((MAGIC.rMem32(RESETS + 8) & 0x200120) != 0x200120)
			;

		MAGIC.wMem32(SIO + 0x18, LED);
		MAGIC.wMem32(0x40014004 + 25 * 8, 5);
		MAGIC.wMem32(SIO + 0x24, LED);
	}

	public static void toggle()
	{
		MAGIC.wMem32(SIO + 0x1C, LED);
	}

	public static void interrupt(int irq, int method)
	{
		if (irq < 0 || irq >= 26 || method < 0x20000000 || method >= HEAP)
			rte.DynamicRuntime.rtError();

		MAGIC.inline16(0xB672); //cpsid i

		if (MAGIC.rMem32(VTOR) != VECTORS)
		{
			// Unhandled exceptions stop here instead of branching into data.
			MAGIC.wMem32(VECTORS + 192, 0xE7FEE7FE);

			for (int i = 0; i < 48; i++)
				MAGIC.wMem32(VECTORS + i * 4, VECTORS + 193);

			MAGIC.wMem32(VTOR, VECTORS);
		}

		MAGIC.wMem32(VECTORS + 64 + irq * 4, (method + MAGIC.getCodeOff()) | 1);
		MAGIC.wMem32(0xE000E280, 1 << irq);
		MAGIC.wMem32(0xE000E100, 1 << irq);
		MAGIC.inline16(0xF3BF, 0x8F4F); //dsb
		MAGIC.inline16(0xF3BF, 0x8F6F); //isb
		MAGIC.inline16(0xB662); //cpsie i
	}

	public static void disableInterrupt(int irq)
	{
		if (irq < 0 || irq >= 26)
			rte.DynamicRuntime.rtError();

		MAGIC.wMem32(0xE000E180, 1 << irq);
	}

	public static void delay(int milliseconds)
	{
		int start = MAGIC.rMem32(TIMER + 0x28);
		while (milliseconds > 0)
		{
			while (MAGIC.rMem32(TIMER + 0x28) - start < 1000)
				;

			start += 1000;
			milliseconds--;
		}
	}
}
