package java.vulkan;

/**
 * Triangle list with shader storage input and a fixed viewport.
 *
 * @author Konloch
 * @date 12/21/2026
 */
public final class VulkanPipeline
{
	private long device;
	public long pipeline, layout;

	private long shader(VulkanDevice gpu, int[] code)
	{
		long create = gpu.info(16, 40);
		MAGIC.wMem64(create + 24, code.length * 4L);
		MAGIC.wMem64(create + 32, MAGIC.addr(code[0]));
		long out = gpu.allocate(8);
		VulkanDevice.check(VK.vkCreateShaderModule(device, create, 0, out));
		return MAGIC.rMem64(out);
	}

	private void stage(long address, int type, long module, long name)
	{
		MAGIC.wMem32(address, 18);
		MAGIC.wMem32(address + 20, type);
		MAGIC.wMem64(address + 24, module);
		MAGIC.wMem64(address + 32, name);
	}

	private long viewport(VulkanDevice gpu, int width, int height)
	{
		long view = gpu.allocate(24);
		MAGIC.wMem32(view + 8, Float.floatToRawIntBits((float) width));
		MAGIC.wMem32(view + 12, Float.floatToRawIntBits((float) height));
		MAGIC.wMem32(view + 20, 0x3F800000);

		long scissor = gpu.allocate(16);
		MAGIC.wMem32(scissor + 8, width);
		MAGIC.wMem32(scissor + 12, height);

		long state = gpu.info(22, 48);
		MAGIC.wMem32(state + 20, 1);
		MAGIC.wMem64(state + 24, view);
		MAGIC.wMem32(state + 32, 1);
		MAGIC.wMem64(state + 40, scissor);
		return state;
	}

	public void create(VulkanDevice gpu, long renderPass, long descriptorLayout, int width, int height,
			int[] vertex, int[] fragment)
	{
		create(gpu, renderPass, descriptorLayout, width, height, vertex, fragment, true);
	}

	void create(VulkanDevice gpu, long renderPass, long descriptorLayout, int width, int height,
			int[] vertex, int[] fragment, boolean depthTest)
	{
		if (layout != 0)
			throw new RuntimeException("Vulkan pipeline already created");

		device = gpu.device;
		long set = gpu.allocate(8);
		MAGIC.wMem64(set, descriptorLayout);
		long create = gpu.info(30, 48);
		MAGIC.wMem32(create + 20, 1);
		MAGIC.wMem64(create + 24, set);
		long out = gpu.allocate(8);
		VulkanDevice.check(VK.vkCreatePipelineLayout(device, create, 0, out));
		layout = MAGIC.rMem64(out);

		long assembly = gpu.info(20, 32);
		MAGIC.wMem32(assembly + 20, 3);
		long raster = gpu.info(23, 64);
		MAGIC.wMem32(raster + 56, 0x3F800000);
		long samples = gpu.info(24, 48);
		MAGIC.wMem32(samples + 20, 1);

		long depth = gpu.info(25, 104);

		if (depthTest)
		{
			MAGIC.wMem32(depth + 20, 1);
			MAGIC.wMem32(depth + 24, 1);
			MAGIC.wMem32(depth + 28, 1);
		}

		long color = gpu.allocate(32);
		MAGIC.wMem32(color + 28, 15);
		long blend = gpu.info(26, 56);
		MAGIC.wMem32(blend + 28, 1);
		MAGIC.wMem64(blend + 32, color);

		long stages = gpu.allocate(96);
		long graphics = gpu.info(28, 144);
		MAGIC.wMem32(graphics + 20, 2);
		MAGIC.wMem64(graphics + 24, stages);
		MAGIC.wMem64(graphics + 32, gpu.info(19, 48));
		MAGIC.wMem64(graphics + 40, assembly);
		MAGIC.wMem64(graphics + 56, viewport(gpu, width, height));
		MAGIC.wMem64(graphics + 64, raster);
		MAGIC.wMem64(graphics + 72, samples);
		MAGIC.wMem64(graphics + 80, depth);
		MAGIC.wMem64(graphics + 88, blend);
		MAGIC.wMem64(graphics + 104, layout);
		MAGIC.wMem64(graphics + 112, renderPass);

		byte[] name = MAGIC.toByteArray("main", true);
		long vs = shader(gpu, vertex);

		try
		{
			long fs = shader(gpu, fragment);

			try
			{
				stage(stages, 1, vs, MAGIC.addr(name[0]));
				stage(stages + 48, 16, fs, MAGIC.addr(name[0]));
				VulkanDevice.check(VK.vkCreateGraphicsPipelines(device, 0, 1, graphics, 0, out));
				pipeline = MAGIC.rMem64(out);
			}
			finally
			{
				VK.vkDestroyShaderModule(device, fs, 0);
			}
		}
		finally
		{
			VK.vkDestroyShaderModule(device, vs, 0);
		}
	}

	public void close()
	{
		if (pipeline != 0)
			VK.vkDestroyPipeline(device, pipeline, 0);

		if (layout != 0)
			VK.vkDestroyPipelineLayout(device, layout, 0);

		pipeline = layout = 0;
	}
}
