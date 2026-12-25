package java.platform;

import java.vulkan.*;

/**
 * @author Konloch
 * @date 12/21/2026
 */
public final class VulkanWindow implements VulkanSurface
{
	private final long handle;

	public VulkanWindow()
	{
		this(WindowBackend.handle());
	}

	public VulkanWindow(long handle)
	{
		this.handle = handle;
	}

	@Import("kernel32.dll")
	private static native long GetModuleHandleW(long module);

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
		return "VK_KHR_win32_surface";
	}

	@Override
	public long create(VulkanDevice gpu)
	{
		long create = gpu.info(1000009000, 40);
		MAGIC.wMem64(create + 24, GetModuleHandleW(0));
		MAGIC.wMem64(create + 32, handle);
		long out = gpu.allocate(8);
		VulkanDevice.check(VK.vkCreateWin32SurfaceKHR(gpu.instance, create, 0, out));
		return MAGIC.rMem64(out);
	}

	@Override
	public void close()
	{
	}
}
