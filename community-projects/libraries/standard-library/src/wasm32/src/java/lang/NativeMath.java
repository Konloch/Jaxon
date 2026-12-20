package java.lang;

/**
 * @author Konloch
 * @author S. Frenz
 * @since 7/21/2024
 */
class NativeMath extends PortableMath
{
	// The WebAssembly backend emits f64.sqrt and f64.abs at these call sites.
	@SJC.NoInline
	static double sqrt(double nr)
	{
		return nr;
	}

	@SJC.NoInline
	static double abs(double nr)
	{
		return nr;
	}
}
