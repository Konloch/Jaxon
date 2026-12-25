package java.platform;

import java.vulkan.*;

/**
 * @author Konloch
 * @date 12/21/2026
 */
public final class VulkanWindow implements VulkanSurface
{
	private long view;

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
		return "VK_EXT_metal_surface";
	}

	@Override
	public long create(VulkanDevice gpu)
	{
		NativeLibrary.resolve("/System/Library/Frameworks/QuartzCore.framework/QuartzCore", "kCAGravityCenter");
		view = MacWindow.view;
		long layer = MacWindow.send(MacWindow.type("CAMetalLayer"), "layer");
		MacWindow.send(view, "setLayer:", layer);
		MacWindow.send(view, "setWantsLayer:", 1);

		long create = gpu.info(1000217000, 32);
		MAGIC.wMem64(create + 24, layer);
		long out = gpu.allocate(8);
		VulkanDevice.check(VK.vkCreateMetalSurfaceEXT(gpu.instance, create, 0, out));
		return MAGIC.rMem64(out);
	}

	@Override
	public void close()
	{
		if (view != 0 && view == MacWindow.view)
		{
			MacWindow.send(view, "setWantsLayer:", 0);
			MacWindow.send(view, "setLayer:", 0);
		}

		view = 0;
	}
}
