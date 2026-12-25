package java.vulkan;

/**
 * @author Konloch
 * @date 12/21/2026
 */
public interface VulkanSurface
{
	String extension();

	long create(VulkanDevice gpu);

	void close();
}
