package java.vulkan;

/**
 * @author Konloch
 * @date 12/21/2026
 */
final class VulkanTarget
{
	private final long[] images = new long[2], views = new long[2], memory = new long[2];
	private final VulkanDevice gpu;
	private final int width, height;
	long pass, framebuffer;

	VulkanTarget(VulkanDevice gpu, int width, int height)
	{
		this.gpu = gpu;
		this.width = width;
		this.height = height;
	}

	private void image(int index, int format, int usage, int aspect)
	{
		long create = gpu.info(14, 88);
		MAGIC.wMem32(create + 20, 1);
		MAGIC.wMem32(create + 24, format);
		MAGIC.wMem32(create + 28, width);
		MAGIC.wMem32(create + 32, height);
		MAGIC.wMem32(create + 36, 1);
		MAGIC.wMem32(create + 40, 1);
		MAGIC.wMem32(create + 44, 1);
		MAGIC.wMem32(create + 48, 1);
		MAGIC.wMem32(create + 56, usage);
		VulkanDevice.check(VK.vkCreateImage(gpu.device, create, 0, MAGIC.addr(images[index])));
		memory[index] = gpu.bind(images[index], true, 1);

		long view = gpu.info(15, 80);
		MAGIC.wMem64(view + 24, images[index]);
		MAGIC.wMem32(view + 32, 1);
		MAGIC.wMem32(view + 36, format);
		MAGIC.wMem32(view + 56, aspect);
		MAGIC.wMem32(view + 64, 1);
		MAGIC.wMem32(view + 72, 1);
		VulkanDevice.check(VK.vkCreateImageView(gpu.device, view, 0, MAGIC.addr(views[index])));
	}

	private void attachment(long address, int format, int store, int layout)
	{
		MAGIC.wMem32(address + 4, format);
		MAGIC.wMem32(address + 8, 1);
		MAGIC.wMem32(address + 12, 1);
		MAGIC.wMem32(address + 16, store);
		MAGIC.wMem32(address + 20, 2);
		MAGIC.wMem32(address + 24, 1);
		MAGIC.wMem32(address + 32, layout);
	}

	void create(int color, boolean depthTest)
	{
		image(0, color, 0x11, 1);

		long attachments = gpu.allocate(72);
		attachment(attachments, color, 0, 6);

		long references = gpu.allocate(16);
		MAGIC.wMem32(references + 4, 2);

		long subpass = gpu.allocate(72);
		MAGIC.wMem32(subpass + 24, 1);
		MAGIC.wMem64(subpass + 32, references);

		if (depthTest)
		{
			// Prefer D32, falling back to X8_D24 on devices without D32 attachments.
			long properties = gpu.allocate(12);
			VK.vkGetPhysicalDeviceFormatProperties(gpu.physical, 126, properties);
			int depth = (MAGIC.rMem32(properties + 4) & 0x200) != 0 ? 126 : 125;

			image(1, depth, 0x20, 2);
			attachment(attachments + 36, depth, 1, 3);
			MAGIC.wMem32(references + 8, 1);
			MAGIC.wMem32(references + 12, 3);
			MAGIC.wMem64(subpass + 48, references + 8);
		}

		// Make color attachment writes visible to the transfer after the pass.
		long dependency = gpu.allocate(28);
		MAGIC.wMem32(dependency + 4, -1);
		MAGIC.wMem32(dependency + 8, 0x400);
		MAGIC.wMem32(dependency + 12, 0x1000);
		MAGIC.wMem32(dependency + 16, 0x100);
		MAGIC.wMem32(dependency + 20, 0x800);

		long create = gpu.info(38, 64);
		MAGIC.wMem32(create + 20, depthTest ? 2 : 1);
		MAGIC.wMem64(create + 24, attachments);
		MAGIC.wMem32(create + 32, 1);
		MAGIC.wMem64(create + 40, subpass);
		MAGIC.wMem32(create + 48, 1);
		MAGIC.wMem64(create + 56, dependency);
		long out = gpu.allocate(8);
		VulkanDevice.check(VK.vkCreateRenderPass(gpu.device, create, 0, out));
		pass = MAGIC.rMem64(out);

		long frame = gpu.info(37, 64);
		MAGIC.wMem64(frame + 24, pass);
		MAGIC.wMem32(frame + 32, depthTest ? 2 : 1);
		MAGIC.wMem64(frame + 40, MAGIC.addr(views[0]));
		MAGIC.wMem32(frame + 48, width);
		MAGIC.wMem32(frame + 52, height);
		MAGIC.wMem32(frame + 56, 1);
		VulkanDevice.check(VK.vkCreateFramebuffer(gpu.device, frame, 0, out));
		framebuffer = MAGIC.rMem64(out);
	}

	void begin(long command, int color)
	{
		long values = gpu.allocate(32);
		MAGIC.wMem32(values, Float.floatToRawIntBits((color >> 16 & 255) / 255f));
		MAGIC.wMem32(values + 4, Float.floatToRawIntBits((color >> 8 & 255) / 255f));
		MAGIC.wMem32(values + 8, Float.floatToRawIntBits((color & 255) / 255f));
		MAGIC.wMem32(values + 12, 0x3F800000);
		MAGIC.wMem32(values + 16, 0x3F800000);

		long begin = gpu.info(43, 64);
		MAGIC.wMem64(begin + 16, pass);
		MAGIC.wMem64(begin + 24, framebuffer);
		MAGIC.wMem32(begin + 40, width);
		MAGIC.wMem32(begin + 44, height);
		MAGIC.wMem32(begin + 48, views[1] == 0 ? 1 : 2);
		MAGIC.wMem64(begin + 56, values);
		VK.vkCmdBeginRenderPass(command, begin, 0);
	}

	long color()
	{
		return images[0];
	}

	void copy(long command, long buffer)
	{
		long region = gpu.allocate(56);
		MAGIC.wMem32(region + 16, 1);
		MAGIC.wMem32(region + 28, 1);
		MAGIC.wMem32(region + 44, width);
		MAGIC.wMem32(region + 48, height);
		MAGIC.wMem32(region + 52, 1);
		VK.vkCmdCopyImageToBuffer(command, images[0], 6, buffer, 1, region);

		long barrier = gpu.info(46, 24);
		MAGIC.wMem32(barrier + 16, 0x1000);
		MAGIC.wMem32(barrier + 20, 0x2000);
		VK.vkCmdPipelineBarrier(command, 0x1000, 0x4000, 0, 1, barrier, 0, 0, 0, 0);
	}

	void close()
	{
		VK.vkDestroyFramebuffer(gpu.device, framebuffer, 0);
		VK.vkDestroyRenderPass(gpu.device, pass, 0);

		for (int i = 0; i < images.length; i++)
		{
			VK.vkDestroyImageView(gpu.device, views[i], 0);
			VK.vkDestroyImage(gpu.device, images[i], 0);
			VK.vkFreeMemory(gpu.device, memory[i], 0);
		}
	}
}
