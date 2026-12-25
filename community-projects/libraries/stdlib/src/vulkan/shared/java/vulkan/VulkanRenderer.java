package java.vulkan;

/**
 * Window or offscreen triangle pipeline with a shared storage buffer at set 0, binding 0.
 *
 * @author Konloch
 * @date 12/21/2026
 */
public final class VulkanRenderer
{
	public final int[] data;
	public final String name;
	private final VulkanDevice gpu = new VulkanDevice();
	private final VulkanPipeline pipeline = new VulkanPipeline();
	private final VulkanBuffer scene = new VulkanBuffer(), readback = new VulkanBuffer();
	private final VulkanTarget target;
	private final VulkanSurface window;
	private VulkanSwapchain swapchain;
	private final int[] pixels;
	private long device, layout, pool, set, commands, command;
	private boolean recording;

	public VulkanRenderer(int width, int height, int[] pixels, int words, int[] vertex, int[] fragment)
	{
		this(width, height, pixels, words, vertex, fragment, null, null, true);
	}

	public VulkanRenderer(int width, int height, int[] pixels, int words, int[] vertex, int[] fragment, boolean depthTest)
	{
		this(width, height, pixels, words, vertex, fragment, null, null, depthTest);
	}

	public VulkanRenderer(VulkanSurface window, int width, int height, int words, int[] vertex, int[] fragment)
	{
		this(width, height, null, words, vertex, fragment, window, null, true);
	}

	public VulkanRenderer(VulkanSurface window, int width, int height, int[] storage, int[] vertex, int[] fragment, boolean depthTest)
	{
		this(width, height, null, storage.length, vertex, fragment, window, storage, depthTest);
	}

	private VulkanRenderer(int width, int height, int[] pixels, int words, int[] vertex, int[] fragment,
			VulkanSurface window, int[] storage, boolean depthTest)
	{
		if (width <= 0 || height <= 0 || words <= 0 || words > 33554432)
			throw new IllegalArgumentException("Invalid Vulkan buffer size");

		if (window == null && (pixels == null || pixels.length != (long) width * height))
			throw new IllegalArgumentException("Invalid Vulkan readback buffer");

		data = storage == null ? new int[words] : storage;
		this.pixels = pixels;
		this.window = window;
		target = new VulkanTarget(gpu, width, height);

		try
		{
			gpu.open(window);
			device = gpu.device;
			name = gpu.name;
			scene.create(gpu, words * 4L, 0x20);

			if (window == null)
				readback.create(gpu, width * height * 4L, 2);
			else
				swapchain = new VulkanSwapchain(gpu, width, height);

			// Readback uses BGRA for TYPE_INT_ARGB. Android surfaces can use RGBA throughout.
			target.create(swapchain == null ? 44 : VulkanSwapchain.COLOR, depthTest);
			descriptors();
			pipeline.create(gpu, target.pass, layout, width, height, vertex, fragment, depthTest);
			commands();
		}
		catch (RuntimeException e)
		{
			close();
			throw e;
		}
	}

	private void descriptors()
	{
		// Both shaders read the same packed storage buffer.
		long binding = gpu.allocate(24);
		MAGIC.wMem32(binding + 4, 7);
		MAGIC.wMem32(binding + 8, 1);
		MAGIC.wMem32(binding + 12, 0x11);
		long create = gpu.info(32, 32);
		MAGIC.wMem32(create + 20, 1);
		MAGIC.wMem64(create + 24, binding);
		long out = gpu.allocate(8);
		VulkanDevice.check(VK.vkCreateDescriptorSetLayout(device, create, 0, out));
		layout = MAGIC.rMem64(out);

		long size = gpu.allocate(8);
		MAGIC.wMem32(size, 7);
		MAGIC.wMem32(size + 4, 1);
		long descriptor = gpu.info(33, 40);
		MAGIC.wMem32(descriptor + 20, 1);
		MAGIC.wMem32(descriptor + 24, 1);
		MAGIC.wMem64(descriptor + 32, size);
		VulkanDevice.check(VK.vkCreateDescriptorPool(device, descriptor, 0, out));
		pool = MAGIC.rMem64(out);

		long allocate = gpu.info(34, 40);
		MAGIC.wMem64(allocate + 16, pool);
		MAGIC.wMem32(allocate + 24, 1);
		MAGIC.wMem64(allocate + 32, MAGIC.addr(layout));
		VulkanDevice.check(VK.vkAllocateDescriptorSets(device, allocate, out));
		set = MAGIC.rMem64(out);

		long buffer = gpu.allocate(24);
		MAGIC.wMem64(buffer, scene.buffer);
		MAGIC.wMem64(buffer + 16, data.length * 4L);
		long write = gpu.info(35, 64);
		MAGIC.wMem64(write + 16, set);
		MAGIC.wMem32(write + 32, 1);
		MAGIC.wMem32(write + 36, 7);
		MAGIC.wMem64(write + 48, buffer);
		VK.vkUpdateDescriptorSets(device, 1, write, 0, 0);
	}

	private void commands()
	{
		long create = gpu.info(39, 24);
		MAGIC.wMem32(create + 16, 2);
		MAGIC.wMem32(create + 20, gpu.family);
		long out = gpu.allocate(8);
		VulkanDevice.check(VK.vkCreateCommandPool(device, create, 0, out));
		commands = MAGIC.rMem64(out);

		long allocate = gpu.info(40, 32);
		MAGIC.wMem64(allocate + 16, commands);
		MAGIC.wMem32(allocate + 28, 1);
		VulkanDevice.check(VK.vkAllocateCommandBuffers(device, allocate, out));
		command = MAGIC.rMem64(out);
	}

	public void begin(int clearColor)
	{
		if (swapchain != null)
			throw new IllegalStateException("Window dimensions required");

		begin(clearColor, 0, 0);
	}

	public boolean begin(int clearColor, int windowWidth, int windowHeight)
	{
		if (device == 0 || recording)
			throw new IllegalStateException("Vulkan renderer unavailable");

		gpu.reset();

		if (swapchain != null && !swapchain.acquire(windowWidth, windowHeight))
			return false;

		VulkanDevice.check(VK.vkBeginCommandBuffer(command, gpu.info(42, 32)));
		target.begin(command, clearColor);
		VK.vkCmdBindPipeline(command, 0, pipeline.pipeline);
		VK.vkCmdBindDescriptorSets(command, 0, pipeline.layout, 0, 1, MAGIC.addr(set), 0, 0);
		recording = true;
		return true;
	}

	public void draw(int count, int firstInstance)
	{
		if (!recording)
			throw new IllegalStateException("No Vulkan frame");

		if (count < 0 || firstInstance < 0)
			throw new IllegalArgumentException("Invalid Vulkan draw");

		VK.vkCmdDraw(command, count, 1, 0, firstInstance);
	}

	public void finish(int words)
	{
		finish(data, words);
	}

	public void finish(int[] source, int words)
	{
		if (!recording)
			throw new IllegalStateException("No Vulkan frame");

		if (words < 0 || words > data.length || words > source.length)
			throw new IllegalArgumentException("Invalid Vulkan upload size");

		for (int i = 0; i < words; i++)
			MAGIC.wMem32(scene.address + i * 4, source[i]);

		VK.vkCmdEndRenderPass(command);

		if (swapchain == null)
			target.copy(command, readback.buffer);
		else
			swapchain.blit(command, target.color());

		VulkanDevice.check(VK.vkEndCommandBuffer(command));
		recording = false;

		if (swapchain != null)
		{
			swapchain.submit(command);
			VulkanDevice.check(VK.vkQueueWaitIdle(gpu.queue));
			return;
		}

		long submit = gpu.info(4, 72);
		MAGIC.wMem32(submit + 40, 1);
		MAGIC.wMem64(submit + 48, MAGIC.addr(command));
		VulkanDevice.check(VK.vkQueueSubmit(gpu.queue, 1, submit, 0));
		VulkanDevice.check(VK.vkQueueWaitIdle(gpu.queue));

		for (int i = 0; i < pixels.length; i++)
			pixels[i] = MAGIC.rMem32(readback.address + i * 4);
	}

	public void close()
	{
		if (device != 0)
		{
			VK.vkDeviceWaitIdle(device);
			VK.vkDestroyCommandPool(device, commands, 0);

			if (swapchain != null)
				swapchain.close();

			pipeline.close();
			VK.vkDestroyDescriptorPool(device, pool, 0);
			VK.vkDestroyDescriptorSetLayout(device, layout, 0);
			target.close();
			readback.close();
			scene.close();
			device = 0;
			recording = false;
		}

		gpu.close();

		if (window != null)
			window.close();
	}
}
