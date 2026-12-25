package java.vulkan;

/**
 * Host-visible coherent storage for uploads or readback.
 *
 * @author Konloch
 * @date 12/21/2026
 */
public final class VulkanBuffer
{
	private long device, memory;
	public long buffer, address;

	public void create(VulkanDevice gpu, long size, int usage)
	{
		device = gpu.device;
		long create = gpu.info(12, 56);
		MAGIC.wMem64(create + 24, size);
		MAGIC.wMem32(create + 32, usage);
		long out = gpu.allocate(8);
		VulkanDevice.check(VK.vkCreateBuffer(device, create, 0, out));
		buffer = MAGIC.rMem64(out);
		memory = gpu.bind(buffer, false, 6);

		VulkanDevice.check(VK.vkMapMemory(device, memory, 0, size, 0, out));
		address = MAGIC.rMem64(out);
	}

	public void close()
	{
		if (device == 0)
			return;

		if (address != 0)
			VK.vkUnmapMemory(device, memory);

		VK.vkDestroyBuffer(device, buffer, 0);
		VK.vkFreeMemory(device, memory, 0);
		device = memory = buffer = address = 0;
	}
}
