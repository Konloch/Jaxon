package java.platform;

import java.vulkan.*;

/**
 * @author Konloch
 * @date 12/21/2026
 */
public final class VulkanWindow implements VulkanSurface
{
	static long generation()
	{
		return 1;
	}

	public static void viewport(int width, int height)
	{
	}

	@Override
	public String extension()
	{
		return "VK_KHR_xlib_surface";
	}

	@Override
	public long create(VulkanDevice gpu)
	{
		long create = gpu.info(1000004000, 40);
		MAGIC.wMem64(create + 24, LinWindow.display);
		MAGIC.wMem64(create + 32, LinWindow.window);
		long out = gpu.allocate(8);
		VulkanDevice.check(VK.vkCreateXlibSurfaceKHR(gpu.instance, create, 0, out));
		return MAGIC.rMem64(out);
	}

	@Override
	public void close()
	{
	}
}
