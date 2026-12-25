package rte;

import kernel.Board;

/**
 * @author Konloch
 * @date 12/22/2026
 */
class Fault
{
	@Inline
	static void stop()
	{
		Board.write('!');

		while (true)
			MAGIC.inline32(0x00100073); //ebreak
	}
}
