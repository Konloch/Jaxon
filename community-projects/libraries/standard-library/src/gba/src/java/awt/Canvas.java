package java.awt;

import java.awt.image.BufferedImage;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public class Canvas extends Component
{
	// Present the entire image scaled to the window's current client area.
	public void present(BufferedImage image)
	{
		showImage(image);
	}
}
