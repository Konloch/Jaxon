package rte;

/**
 * @author Konloch
 * @date 12/22/2026
 */
class Fault
{
	@Inline
	static void stop()
	{
		while (true)
			MAGIC.inline16(0xBF30); //wfi
	}
}
