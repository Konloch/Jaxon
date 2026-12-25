package java.awt;

import java.awt.image.BufferedImage;
import java.platform.WindowSystem;

/**
 * @author Konloch
 * @date 12/17/2026
 */
public class Canvas extends Component
{
	@Override
	protected String themeName()
	{
		return "Canvas";
	}

	public void setPointerLock(boolean lock)
	{
		if (isShowing())
			WindowSystem.setPointerLock(lock);
	}

	// Present the entire image scaled to the window's current client area.
	// A panel lends its live image for this call. Copy pixels here to keep a snapshot.
	public void present(BufferedImage image)
	{
		showImage(image);
	}
}
