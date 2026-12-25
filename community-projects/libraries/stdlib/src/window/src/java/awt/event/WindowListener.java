package java.awt.event;

/**
 * @author Konloch
 * @date 12/17/2026
 */
public interface WindowListener
{
	void windowOpened(WindowEvent event);
	void windowClosing(WindowEvent event);
	void windowClosed(WindowEvent event);
	void windowIconified(WindowEvent event);
	void windowDeiconified(WindowEvent event);
	void windowActivated(WindowEvent event);
	void windowDeactivated(WindowEvent event);
}
