package kernel.windows;

/**
 * @author Konloch
 * @date 12/16/2026
 */
public class Win32 extends Win64
{
	static final String ARCH = "arm64";

	static long callback()
	{
		return rte.ArmCallback.address();
	}
}
