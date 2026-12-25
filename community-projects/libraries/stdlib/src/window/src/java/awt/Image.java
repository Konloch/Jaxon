package java.awt;

import java.awt.image.ImageObserver;

/**
 * @author Konloch
 * @date 12/17/2026
 */
public abstract class Image
{
	public abstract int getWidth(ImageObserver observer);

	public abstract int getHeight(ImageObserver observer);

	public abstract Graphics getGraphics();
}
