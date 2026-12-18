package java.awt.event;

/**
 * @author Konloch
 * @date 12/17/2026
 */
public interface MouseListener
{
	void mouseClicked(MouseEvent event);
	void mousePressed(MouseEvent event);
	void mouseReleased(MouseEvent event);
	void mouseEntered(MouseEvent event);
	void mouseExited(MouseEvent event);
}
