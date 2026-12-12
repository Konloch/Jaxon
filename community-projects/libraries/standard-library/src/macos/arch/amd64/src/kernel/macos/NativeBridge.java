package kernel.macos;

/**
 * @author Konloch
 * @since 12/11/2026
 */
class NativeBridge
{
	static long callback()
	{
		return rte.X86Callback.systemV();
	}
}
