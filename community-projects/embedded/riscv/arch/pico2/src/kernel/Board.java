package kernel;

/**
 * @author Konloch
 * @date 12/21/2026
 */
public class Board
{
	public static final int HEAP = 0x20060000, LIMIT = 0x20078000;
	private static final int UART = 0x40070000, XOSC = 0x40048000;
	private static boolean ready;

	private static void setup()
	{
		// Feed the peripheral clock from the Pico 2's 12 MHz crystal.
		MAGIC.wMem32(XOSC + 12, 47);
		MAGIC.wMem32(XOSC, 0xFABAA0);
		while ((MAGIC.rMem32(XOSC + 4) & 0x80000000) == 0)
			;

		MAGIC.wMem32(0x40010048, 0x880);

		// Release UART0, IO_BANK0 and PADS_BANK0 from reset.
		MAGIC.wMem32(0x40023000, 0x04000240);
		while ((MAGIC.rMem32(0x40020008) & 0x04000240) != 0x04000240)
			;

		// PL011 at 115200 baud, 8N1 with FIFO enabled. GP0 is UART0 TX.
		MAGIC.wMem32(UART + 0x30, 0);
		MAGIC.wMem32(UART + 0x24, 6);
		MAGIC.wMem32(UART + 0x28, 33);
		MAGIC.wMem32(UART + 0x2C, 0x70);
		MAGIC.wMem32(UART + 0x30, 0x101);
		MAGIC.wMem32(0x40028004, 2);
		MAGIC.wMem32(0x40038004, 0x16);
		ready = true;
	}

	public static void write(char value)
	{
		if (!ready)
			setup();

		while ((MAGIC.rMem32(UART + 0x18) & 0x20) != 0)
			;

		MAGIC.wMem32(UART, value & 0xFF);
	}
}
