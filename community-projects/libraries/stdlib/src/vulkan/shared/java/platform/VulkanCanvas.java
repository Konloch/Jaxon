package java.platform;

import java.awt.Canvas;
import java.awt.Frame;
import java.awt.Graphics;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.vulkan.*;

/**
 * @author Konloch
 * @date 12/21/2026
 */
public abstract class VulkanCanvas extends Canvas
{
	private VulkanRenderer renderer;
	private BufferedImage image;
	private VulkanWindow window;
	private int width, height, words;
	private int[] vertex, fragment;
	private long generation;

	protected abstract void updateFrame();

	protected abstract void renderVulkan(VulkanRenderer renderer);

	protected abstract void renderSoftware(int[] pixels);

	protected final void runWindow(String title, int width, int height, int words, int[] vertex, int[] fragment)
	{
		image = null;
		Frame frame = new VulkanFrame(title, this);

		try
		{
			setSize(width, height);
			frame.add(this);
			frame.pack();
			frame.setVisible(true);

			this.width = width;
			this.height = height;
			this.words = words;
			this.vertex = vertex;
			this.fragment = fragment;
			generation = 0;
			window = new VulkanWindow();
			frame.run();
		}
		finally
		{
			window = null;
			this.vertex = this.fragment = null;
			release();
			frame.dispose();
		}
	}

	protected final void open(VulkanSurface window, int width, int height, int words, int[] vertex, int[] fragment)
	{
		this.width = width;
		this.height = height;
		image = null;

		try
		{
			renderer = new VulkanRenderer(window, width, height, words, vertex, fragment);
			System.out.println("Vulkan device " + renderer.name);
		}
		catch (RuntimeException e)
		{
			fallback(e);
		}
	}

	protected final void release()
	{
		if (renderer != null)
		{
			renderer.close();
			renderer = null;
		}
	}

	private void fallback(RuntimeException e)
	{
		release();
		System.out.println("Using software rendering. " + e.getMessage());
		image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
	}

	@Override
	public final void paint(Graphics graphics)
	{
		// NativeActivity can replace its window without restarting the application.
		if (window != null)
		{
			long current = VulkanWindow.generation();
			if (current == 0)
				return;

			if (current != generation)
			{
				release();
				generation = current;
				open(window, width, height, words, vertex, fragment);
			}
		}

		if (renderer == null && image == null)
			return;

		updateFrame();

		if (renderer != null)
		{
			try
			{
				renderVulkan(renderer);
				return;
			}
			catch (RuntimeException e)
			{
				// Lazy native imports can fail on the first use of a presentation command.
				if (!(e instanceof VulkanException) && !(e.getCause() instanceof IOException))
					throw e;

				fallback(e);
			}
		}

		if (window != null && generation != VulkanWindow.generation())
			return;

		renderSoftware(image.getRaster().getDataBuffer().getData());
		present(image);
	}
}
