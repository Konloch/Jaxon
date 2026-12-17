package kernel.windows;

public class Win32 extends Win64
{
	static final String ARCH = "arm64";

	static long callback()
	{
		return rte.ArmCallback.address();
	}
}
