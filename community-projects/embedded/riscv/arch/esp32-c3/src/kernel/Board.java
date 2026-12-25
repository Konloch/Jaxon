package kernel;

/**
 * @author Konloch
 * @date 12/21/2026
 */
public class Board
{
	public static final int HEAP = 0x3FCC0000, LIMIT = 0x3FCC4000;
	private static final int UART = 0x60000000;

	public static void write(char value)
	{
		// UART0 keeps the baud rate configured by the boot ROM.
		while ((MAGIC.rMem32(UART + 0x1C) >>> 16 & 0x3FF) >= 128)
			;

		MAGIC.wMem32(UART, value & 0xFF);
	}
}
