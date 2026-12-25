package java.awt.event;

/**
 * @author Konloch
 * @date 12/17/2026
 */
public interface ComponentListener
{
	void componentResized(ComponentEvent event);
	void componentMoved(ComponentEvent event);
	void componentShown(ComponentEvent event);
	void componentHidden(ComponentEvent event);
}
