package java.vulkan;

/**
 * A Vulkan 1.0 graphics queue and its 64-bit native storage.
 *
 * @author Konloch
 * @date 12/21/2026
 */
public final class VulkanDevice
{
	private final long[] storage = new long[4096];
	private int used;
	public long instance, surface, physical, device, queue;
	public int family;
	public String name;

	public static void check(int result)
	{
		if (result == -9)
			throw new VulkanException("No compatible Vulkan driver");

		if (result != 0)
			throw new VulkanException("Vulkan error " + result);
	}

	// Pointers remain valid until reset. Vulkan copies create info during each call.
	public long allocate(int bytes)
	{
		int words = (bytes + 7) >> 3;
		if (bytes <= 0 || words > storage.length - used)
			throw new VulkanException("Vulkan scratch space exhausted");

		long address = MAGIC.addr(storage[used]);
		for (int i = 0; i < words; i++)
			storage[used++] = 0;

		return address;
	}

	public long info(int type, int bytes)
	{
		long address = allocate(bytes);
		MAGIC.wMem32(address, type);
		return address;
	}

	public void reset()
	{
		used = 0;
	}

	private int enumerate(long adapter, long count, long properties)
	{
		if (adapter == 0)
			return VK.vkEnumerateInstanceExtensionProperties(0, count, properties);

		return VK.vkEnumerateDeviceExtensionProperties(adapter, 0, count, properties);
	}

	private byte[] extensions(long adapter)
	{
		long count = allocate(4);
		while (true)
		{
			check(enumerate(adapter, count, 0));
			int size = MAGIC.rMem32(count);

			if (size == 0)
				return new byte[0];

			// VkExtensionProperties contains a 256-byte name and a version word.
			byte[] properties = new byte[size * 260];
			int result = enumerate(adapter, count, MAGIC.addr(properties[0]));

			if (result == 5)
				continue;

			check(result);
			return properties;
		}
	}

	private boolean supports(byte[] properties, String extension)
	{
		int length = extension.length();
		if (length >= 256)
			return false;

		for (int i = 0; i < properties.length; i += 260)
		{
			int j = 0;
			while (j < length && properties[i + j] == extension.charAt(j))
				j++;

			if (j == length && properties[i + j] == 0)
				return true;
		}

		return false;
	}

	private void enable(long create, String extension)
	{
		long address = allocate(extension.length() + 1);
		for (int i = 0; i < extension.length(); i++)
			MAGIC.wMem8(address + i, (byte) extension.charAt(i));

		// Both create structures have the extension count and names at 48 and 56.
		int count = MAGIC.rMem32(create + 48);
		MAGIC.wMem64(MAGIC.rMem64(create + 56) + count * 8, address);
		MAGIC.wMem32(create + 48, count + 1);
	}

	public void open()
	{
		open(null);
	}

	public void open(VulkanSurface window)
	{
		if (instance != 0)
			throw new IllegalStateException("Vulkan device already open");

		reset();
		long out = allocate(8);
		long configuration = info(1, 64);

		if (window != null || VK.PORTABILITY)
		{
			byte[] available = extensions(0);
			MAGIC.wMem64(configuration + 56, allocate(32));

			if (window != null)
			{
				String extension = window.extension();

				if (!supports(available, "VK_KHR_surface") || !supports(available, extension))
					throw new VulkanException("Missing Vulkan surface support for " + extension);

				enable(configuration, "VK_KHR_surface");
				enable(configuration, extension);
			}

			if (VK.PORTABILITY && supports(available, "VK_KHR_get_physical_device_properties2"))
				enable(configuration, "VK_KHR_get_physical_device_properties2");

			if (VK.PORTABILITY && supports(available, "VK_KHR_portability_enumeration"))
			{
				enable(configuration, "VK_KHR_portability_enumeration");
				MAGIC.wMem32(configuration + 16, 1);
			}
		}

		check(VK.vkCreateInstance(configuration, 0, out));
		instance = MAGIC.rMem64(out);

		if (window != null)
		{
			surface = window.create(this);

			if (surface == 0)
				throw new VulkanException("Could not create Vulkan surface");
		}

		reset();
		out = allocate(8);
		long count = allocate(4);
		check(VK.vkEnumeratePhysicalDevices(instance, count, 0));
		int size = MAGIC.rMem32(count);

		if (size == 0)
			throw new VulkanException("No Vulkan devices");

		long devices = allocate(size * 8);
		check(VK.vkEnumeratePhysicalDevices(instance, count, devices));
		size = MAGIC.rMem32(count);
		long properties = allocate(1024);
		long present = allocate(4);
		int best = 0;

		for (int i = 0; i < size; i++)
		{
			long candidate = MAGIC.rMem64(devices + i * 8);
			VK.vkGetPhysicalDeviceProperties(candidate, properties);
			int type = MAGIC.rMem32(properties + 16);
			int score = type == 2 ? 4 : type == 1 ? 3 : type == 4 ? 1 : 2;

			if (score <= best)
				continue;

			int mark = used;

			if (surface != 0 && !supports(extensions(candidate), "VK_KHR_swapchain"))
			{
				used = mark;
				continue;
			}

			VK.vkGetPhysicalDeviceQueueFamilyProperties(candidate, count, 0);
			long families = allocate(MAGIC.rMem32(count) * 24);
			VK.vkGetPhysicalDeviceQueueFamilyProperties(candidate, count, families);

			for (int j = 0; j < MAGIC.rMem32(count); j++)
			{
				if ((MAGIC.rMem32(families + j * 24) & 1) == 0)
					continue;

				if (surface != 0)
				{
					check(VK.vkGetPhysicalDeviceSurfaceSupportKHR(candidate, j, surface, present));

					if (MAGIC.rMem32(present) == 0)
						continue;
				}

				physical = candidate;
				family = j;
				best = score;
				break;
			}

			used = mark;
		}

		if (physical == 0)
			throw new VulkanException("No Vulkan graphics queue");

		VK.vkGetPhysicalDeviceProperties(physical, properties);
		name = "";
		for (int i = 0; i < 256; i++)
		{
			int c = MAGIC.rMem8(properties + 20 + i) & 255;
			if (c == 0)
				break;

			name += (char) c;
		}

		long priority = allocate(4);
		MAGIC.wMem32(priority, 0x3F800000);
		long queues = info(2, 40);
		MAGIC.wMem32(queues + 20, family);
		MAGIC.wMem32(queues + 24, 1);
		MAGIC.wMem64(queues + 32, priority);

		long create = info(3, 72);
		MAGIC.wMem32(create + 20, 1);
		MAGIC.wMem64(create + 24, queues);

		if (surface != 0 || VK.PORTABILITY)
			MAGIC.wMem64(create + 56, allocate(16));

		if (surface != 0)
			enable(create, "VK_KHR_swapchain");

		if (VK.PORTABILITY && supports(extensions(physical), "VK_KHR_portability_subset"))
			enable(create, "VK_KHR_portability_subset");

		check(VK.vkCreateDevice(physical, create, 0, out));
		device = MAGIC.rMem64(out);
		VK.vkGetDeviceQueue(device, family, 0, out);
		queue = MAGIC.rMem64(out);
		reset();
	}

	public long bind(long resource, boolean image, int flags)
	{
		long requirements = allocate(24);

		if (image)
			VK.vkGetImageMemoryRequirements(device, resource, requirements);
		else
			VK.vkGetBufferMemoryRequirements(device, resource, requirements);

		int types = MAGIC.rMem32(requirements + 16);
		long properties = allocate(520);
		VK.vkGetPhysicalDeviceMemoryProperties(physical, properties);

		for (int i = 0; i < MAGIC.rMem32(properties); i++)
		{
			if ((types & 1 << i) == 0 || (MAGIC.rMem32(properties + 4 + i * 8) & flags) != flags)
				continue;

			long create = info(5, 32);
			MAGIC.wMem64(create + 16, MAGIC.rMem64(requirements));
			MAGIC.wMem32(create + 24, i);
			long out = allocate(8);
			check(VK.vkAllocateMemory(device, create, 0, out));
			long allocation = MAGIC.rMem64(out);
			int result;

			if (image)
				result = VK.vkBindImageMemory(device, resource, allocation, 0);
			else
				result = VK.vkBindBufferMemory(device, resource, allocation, 0);

			if (result != 0)
			{
				VK.vkFreeMemory(device, allocation, 0);
				check(result);
			}

			return allocation;
		}

		throw new VulkanException("No compatible Vulkan memory");
	}

	public void close()
	{
		if (device != 0)
			VK.vkDestroyDevice(device, 0);

		if (surface != 0)
			VK.vkDestroySurfaceKHR(instance, surface, 0);

		if (instance != 0)
			VK.vkDestroyInstance(instance, 0);

		device = instance = surface = physical = queue = 0;
	}
}
