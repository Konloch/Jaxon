package java.platform;

import java.vulkan.*;
import kernel.android.Android;

/**
 * @author Konloch
 * @date 12/21/2026
 */
public final class VulkanWindow implements VulkanSurface
{
	static long generation()
	{
		Android.lock();

		try
		{
			long state = Android.state();
			if (MAGIC.rMem64(state + 8) == 0 || MAGIC.rMem64(state + 24) == 0)
				return 0;

			return MAGIC.rMem64(state + 56);
		}
		finally
		{
			Android.unlock();
		}
	}

	public static void viewport(int width, int height)
	{
		WindowBackend.viewport(width, height);
	}

	@Override
	public String extension()
	{
		return "VK_KHR_android_surface";
	}

	@Override
	public long create(VulkanDevice gpu)
	{
		long create = gpu.info(1000008000, 32);
		long out = gpu.allocate(8);
		Android.lock();

		try
		{
			long window = MAGIC.rMem64(Android.state() + 8);
			if (window == 0)
				throw new VulkanException("Android window unavailable");

			// Vulkan retains the native window until the surface is destroyed.
			MAGIC.wMem64(create + 24, window);
			VulkanDevice.check(VK.vkCreateAndroidSurfaceKHR(gpu.instance, create, 0, out));
			return MAGIC.rMem64(out);
		}
		finally
		{
			Android.unlock();
		}
	}

	@Override
	public void close()
	{
	}
}
