package java.lang;

/**
 * @author Konloch
 * @since 12/10/2026
 */
class NativeMath
{
	static double tan(double nr)
	{
		return call(33, nr);
	}

	static double exp(double nr)
	{
		return call(34, nr);
	}

	static double ln(double nr)
	{
		return call(35, nr);
	}

	static double sqrt(double nr)
	{
		MAGIC.inline32(0xFD400BA0); //ldr d0,[x29,#16]
		MAGIC.inline32(0x1E61C000); //fsqrt d0,d0
		MAGIC.inline32(0xFD000BA0); //str d0,[x29,#16]

		return nr;
	}

	static double abs(double nr)
	{
		MAGIC.inline32(0xFD400BA0); //ldr d0,[x29,#16]
		MAGIC.inline32(0x1E60C000); //fabs d0,d0
		MAGIC.inline32(0xFD000BA0); //str d0,[x29,#16]

		return nr;
	}

	private static double call(int index, double nr)
	{
		MAGIC.inline32(0xF94013A9, 0xF8697AB0); //load function pointer from x21[index]
		MAGIC.inline32(0xFD400BA0); //ldr d0,[x29,#16]

		MAGIC.inline32(0xD63F0200); //blr x16
		MAGIC.inline32(0xFD000BA0); //str d0,[x29,#16]

		return nr;
	}
}
