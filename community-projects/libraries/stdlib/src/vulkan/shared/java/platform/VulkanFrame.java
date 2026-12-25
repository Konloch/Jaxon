package java.platform;

import java.awt.Frame;

/**
 * @author Konloch
 * @date 12/21/2026
 */
final class VulkanFrame extends Frame
{
	private final VulkanCanvas owner;

	VulkanFrame(String title, VulkanCanvas canvas)
	{
		super(title);
		owner = canvas;
	}

	@Override
	public void dispose()
	{
		owner.release();
		super.dispose();
	}
}
