package kernel.linux;

import kernel.android.Android;

/**
 * @author Konloch
 * @date 12/21/2026
 */
class Native
{
	static long callback()
	{
		return rte.ArmCallback.address();
	}

	static long slot(int index)
	{
		//LinLibraries numbers the dlopen and dlsym slots backwards from the image.
		return Android.slot(3 - index);
	}

	static long call(long address, long a, long b, long c, long d, long e, long f)
	{
		return Android.call(address, a, b, c, d, e, f);
	}
}
