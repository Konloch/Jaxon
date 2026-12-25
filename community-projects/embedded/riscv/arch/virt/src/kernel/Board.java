package kernel;

/**
 * @author Konloch
 * @date 12/21/2026
 */
public class Board
{
	public static final int HEAP = 0x81000000, LIMIT = 0x81100000;
	private static final int UART = 0x10000000;

	public static void write(char value)
	{
		// Wait for the 16550 transmit holding register to empty.
		while ((MAGIC.rMem8(UART + 5) & 0x20) == 0)
			;

		MAGIC.wMem8(UART, (byte) value);
	}
}
