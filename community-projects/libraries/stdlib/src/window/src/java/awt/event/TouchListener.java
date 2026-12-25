package java.awt.event;

/**
 * @author Konloch
 * @date 12/21/2026
 */
public interface TouchListener
{
	void touchPressed(TouchEvent event);
	void touchMoved(TouchEvent event);
	void touchReleased(TouchEvent event);
	void touchCancelled(TouchEvent event);
}
