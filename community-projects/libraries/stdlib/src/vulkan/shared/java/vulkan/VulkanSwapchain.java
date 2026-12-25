package java.vulkan;

import java.platform.VulkanWindow;

/**
 * Present a fixed resolution color image on a resizable surface.
 *
 * @author Konloch
 * @date 12/21/2026
 */
final class VulkanSwapchain
{
	static final int COLOR = VK.ANDROID ? 37 : 44;
	private static final int OUT_OF_DATE = -1000001004, SUBOPTIMAL = 1000001003;
	private static final int TRANSFER = 0x1000, TRANSFER_WRITE = 0x1000, PRESENT = 1000001002;
	private final VulkanDevice gpu;
	private final int width, height;
	private int windowWidth, windowHeight, imageWidth, imageHeight, index;
	private int left, top, viewWidth, viewHeight;
	private long swapchain, available;
	private long[] images, ready;
	private boolean resize;

	VulkanSwapchain(VulkanDevice gpu, int width, int height)
	{
		this.gpu = gpu;
		this.width = width;
		this.height = height;
	}

	private long semaphore(long create, long out)
	{
		VulkanDevice.check(VK.vkCreateSemaphore(gpu.device, create, 0, out));
		return MAGIC.rMem64(out);
	}

	private int format()
	{
		long properties = gpu.allocate(12);
		VK.vkGetPhysicalDeviceFormatProperties(gpu.physical, COLOR, properties);

		if ((MAGIC.rMem32(properties + 4) & 0x400) == 0)
			throw new VulkanException("Vulkan blit source unavailable");

		long count = gpu.allocate(4);
		VulkanDevice.check(VK.vkGetPhysicalDeviceSurfaceFormatsKHR(gpu.physical, gpu.surface, count, 0));
		int size = MAGIC.rMem32(count);

		if (size == 0)
			throw new VulkanException("No Vulkan surface formats");

		long[] formats = new long[size];
		VulkanDevice.check(VK.vkGetPhysicalDeviceSurfaceFormatsKHR(gpu.physical, gpu.surface, count, MAGIC.addr(formats[0])));

		// Prefer UNORM to preserve the scene's existing color values on an sRGB display.
		int selected = 0;
		for (int i = 0; i < MAGIC.rMem32(count); i++)
		{
			if (formats[i] >> 32 != 0)
				continue;

			int format = (int) formats[i];

			if (format == 0)
				format = COLOR;

			if (format != 44 && format != 37 && format != 50 && format != 43)
				continue;

			VK.vkGetPhysicalDeviceFormatProperties(gpu.physical, format, properties);

			if ((MAGIC.rMem32(properties + 4) & 0x800) == 0)
				continue;

			if (format == 44 || format == 37)
				return format;

			selected = format;
		}

		if (selected == 0)
			throw new VulkanException("No Vulkan surface blit format");

		return selected;
	}

	private int extent(long capabilities, int requested)
	{
		int current = MAGIC.rMem32(capabilities + 8);

		if (current != -1)
			return current;

		int min = MAGIC.rMem32(capabilities + 16), max = MAGIC.rMem32(capabilities + 24);
		return requested < min ? min : requested > max ? max : requested;
	}

	private boolean create(int w, int h)
	{
		long capabilities = gpu.allocate(52);
		VulkanDevice.check(VK.vkGetPhysicalDeviceSurfaceCapabilitiesKHR(gpu.physical, gpu.surface, capabilities));
		imageWidth = extent(capabilities, w);
		imageHeight = extent(capabilities + 4, h);

		if (imageWidth == 0 || imageHeight == 0)
			return false;

		if ((MAGIC.rMem32(capabilities + 48) & 2) == 0)
			throw new VulkanException("Vulkan surface does not support transfers");

		int count = MAGIC.rMem32(capabilities) + 1, max = MAGIC.rMem32(capabilities + 4);
		if (max != 0 && count > max)
			count = max;

		int alpha = MAGIC.rMem32(capabilities + 44);
		long create = gpu.info(1000001000, 104);
		MAGIC.wMem64(create + 24, gpu.surface);
		MAGIC.wMem32(create + 32, count);
		MAGIC.wMem32(create + 36, format());
		MAGIC.wMem32(create + 44, imageWidth);
		MAGIC.wMem32(create + 48, imageHeight);
		MAGIC.wMem32(create + 52, 1);
		MAGIC.wMem32(create + 56, 2);
		int transform = MAGIC.rMem32(capabilities + 40);
		if (VK.ANDROID && (MAGIC.rMem32(capabilities + 36) & 1) != 0)
			transform = 1;

		MAGIC.wMem32(create + 80, transform);
		MAGIC.wMem32(create + 84, alpha & -alpha);
		MAGIC.wMem32(create + 88, 2);
		MAGIC.wMem32(create + 92, 1);
		MAGIC.wMem64(create + 96, swapchain);

		long out = gpu.allocate(8);
		int result = VK.vkCreateSwapchainKHR(gpu.device, create, 0, out);
		release();

		if (result == OUT_OF_DATE)
			return false;

		VulkanDevice.check(result);
		swapchain = MAGIC.rMem64(out);
		VulkanDevice.check(VK.vkGetSwapchainImagesKHR(gpu.device, swapchain, out, 0));
		images = new long[MAGIC.rMem32(out)];
		VulkanDevice.check(VK.vkGetSwapchainImagesKHR(gpu.device, swapchain, out, MAGIC.addr(images[0])));

		// Reacquiring the image guarantees its previous presentation wait has completed.
		long info = gpu.info(9, 24);
		ready = new long[images.length];
		for (int i = 0; i < ready.length; i++)
			ready[i] = semaphore(info, out);

		if (available == 0)
			available = semaphore(info, out);

		viewWidth = imageWidth;
		viewHeight = imageHeight;

		if (VK.ANDROID)
		{
			VulkanWindow.viewport(imageWidth, imageHeight);

			// Match the touch viewport even when a panel draws at its own resolution.
			if ((long) imageWidth * h > (long) imageHeight * w)
				viewWidth = (int) ((long) imageHeight * w / h);
			else
				viewHeight = (int) ((long) imageWidth * h / w);

			left = (imageWidth - viewWidth) / 2;
			top = (imageHeight - viewHeight) / 2;
		}

		windowWidth = w;
		windowHeight = h;
		resize = false;
		return true;
	}

	boolean acquire(int windowWidth, int windowHeight)
	{
		if (windowWidth <= 0 || windowHeight <= 0)
			return false;

		if (swapchain == 0 || resize || windowWidth != this.windowWidth || windowHeight != this.windowHeight)
			if (!create(windowWidth, windowHeight))
				return false;

		int result = VK.vkAcquireNextImageKHR(gpu.device, swapchain, -1L, available, 0, MAGIC.addr(index));

		if (result == OUT_OF_DATE || result == SUBOPTIMAL)
		{
			resize = true;
			return result == SUBOPTIMAL;
		}

		VulkanDevice.check(result);
		return true;
	}

	void blit(long command, long image)
	{
		// Discard the old presentation contents and wait for acquisition at transfer.
		long barrier = gpu.info(45, 72);
		MAGIC.wMem32(barrier + 20, TRANSFER_WRITE);
		MAGIC.wMem32(barrier + 28, 7);
		MAGIC.wMem32(barrier + 32, -1);
		MAGIC.wMem32(barrier + 36, -1);
		MAGIC.wMem64(barrier + 40, images[index]);
		MAGIC.wMem32(barrier + 48, 1);
		MAGIC.wMem32(barrier + 56, 1);
		MAGIC.wMem32(barrier + 64, 1);
		VK.vkCmdPipelineBarrier(command, TRANSFER, TRANSFER, 0, 0, 0, 0, 0, 1, barrier);

		if (viewWidth != imageWidth || viewHeight != imageHeight)
		{
			long black = gpu.allocate(16);
			MAGIC.wMem32(black + 12, 0x3F800000);
			VK.vkCmdClearColorImage(command, images[index], 7, black, 1, barrier + 48);
			MAGIC.wMem32(barrier + 16, TRANSFER_WRITE);
			MAGIC.wMem32(barrier + 24, 7);
			VK.vkCmdPipelineBarrier(command, TRANSFER, TRANSFER, 0, 0, 0, 0, 0, 1, barrier);
		}

		long region = gpu.allocate(80);
		MAGIC.wMem32(region, 1);
		MAGIC.wMem32(region + 12, 1);
		MAGIC.wMem32(region + 28, width);
		MAGIC.wMem32(region + 32, height);
		MAGIC.wMem32(region + 36, 1);
		MAGIC.wMem32(region + 40, 1);
		MAGIC.wMem32(region + 52, 1);
		MAGIC.wMem32(region + 56, left);
		MAGIC.wMem32(region + 60, top);
		MAGIC.wMem32(region + 68, left + viewWidth);
		MAGIC.wMem32(region + 72, top + viewHeight);
		MAGIC.wMem32(region + 76, 1);
		VK.vkCmdBlitImage(command, image, 6, images[index], 7, 1, region, 0);

		MAGIC.wMem32(barrier + 16, TRANSFER_WRITE);
		MAGIC.wMem32(barrier + 20, 0);
		MAGIC.wMem32(barrier + 24, 7);
		MAGIC.wMem32(barrier + 28, PRESENT);
		VK.vkCmdPipelineBarrier(command, TRANSFER, 0x2000, 0, 0, 0, 0, 0, 1, barrier);
	}

	void submit(long command)
	{
		int stage = TRANSFER;
		long submit = gpu.info(4, 72);
		MAGIC.wMem32(submit + 16, 1);
		MAGIC.wMem64(submit + 24, MAGIC.addr(available));
		MAGIC.wMem64(submit + 32, MAGIC.addr(stage));
		MAGIC.wMem32(submit + 40, 1);
		MAGIC.wMem64(submit + 48, MAGIC.addr(command));
		MAGIC.wMem32(submit + 56, 1);
		MAGIC.wMem64(submit + 64, MAGIC.addr(ready[index]));
		VulkanDevice.check(VK.vkQueueSubmit(gpu.queue, 1, submit, 0));

		long present = gpu.info(1000001001, 64);
		MAGIC.wMem32(present + 16, 1);
		MAGIC.wMem64(present + 24, MAGIC.addr(ready[index]));
		MAGIC.wMem32(present + 32, 1);
		MAGIC.wMem64(present + 40, MAGIC.addr(swapchain));
		MAGIC.wMem64(present + 48, MAGIC.addr(index));
		int result = VK.vkQueuePresentKHR(gpu.queue, present);

		if (result == OUT_OF_DATE || result == SUBOPTIMAL)
			resize = true;
		else
			VulkanDevice.check(result);
	}

	private void release()
	{
		if (ready != null)
		{
			for (int i = 0; i < ready.length; i++)
				VK.vkDestroySemaphore(gpu.device, ready[i], 0);

			ready = null;
		}

		if (swapchain != 0)
			VK.vkDestroySwapchainKHR(gpu.device, swapchain, 0);

		swapchain = 0;
		images = null;
	}

	void close()
	{
		release();

		if (available != 0)
			VK.vkDestroySemaphore(gpu.device, available, 0);

		available = 0;
	}
}
