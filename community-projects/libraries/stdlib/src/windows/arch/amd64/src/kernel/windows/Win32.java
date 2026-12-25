package kernel.windows;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public class Win32 extends Win64
{
	static final String ARCH = "amd64";

	static long callback()
	{
		return rte.X86Callback.windows();
	}
}
