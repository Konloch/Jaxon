package java.lang;

/**
 * @author Konloch
 * @author S. Frenz
 * @since 7/21/2024
 */
class ArmMath extends PortableMath
{
	@SJC.NoInline
	static double sqrt(double nr)
	{
		MAGIC.inline32(0xFD400BA0); //ldr d0,[x29,#16]
		MAGIC.inline32(0x1E61C000); //fsqrt d0,d0
		MAGIC.inline32(0xFD000BA0); //str d0,[x29,#16]

		return nr;
	}

	@SJC.NoInline
	static double abs(double nr)
	{
		MAGIC.inline32(0xFD400BA0); //ldr d0,[x29,#16]
		MAGIC.inline32(0x1E60C000); //fabs d0,d0
		MAGIC.inline32(0xFD000BA0); //str d0,[x29,#16]

		return nr;
	}
}
