package java.awt;

import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.awt.image.ImageObserver;
import java.platform.Platform;
import java.platform.WindowSystem;
import java.util.ArrayList;

/**
 * @author Konloch
 * @date 12/17/2026
 */
public class Component implements ImageObserver
{
	Window parent;
	boolean visible = true;

	private int width, height;
	private Dimension preferred;
	private Graphics graphics;
	private boolean focused;
	private boolean enabled = true, focusable = true;
	private Theme theme;

	private final ArrayList<KeyListener> keys = new ArrayList<>();
	private final ArrayList<MouseListener> buttons = new ArrayList<>();
	private final ArrayList<MouseMotionListener> motion = new ArrayList<>();
	private final ArrayList<FocusListener> focus = new ArrayList<>();
	private final ArrayList<ComponentListener> components = new ArrayList<>();

	private final KeyEvent keyEvent = new KeyEvent(this, 0, 0, (char) 0);
	private final MouseEvent mouseEvent = new MouseEvent(this, 0, 0, 0, 0);
	private final FocusEvent focusEvent = new FocusEvent(this, 0);
	private final ComponentEvent componentEvent = new ComponentEvent(this, 0);

	protected String themeName()
	{
		return "Component";
	}

	public Theme getTheme()
	{
		if (theme == null)
			theme = new Theme(Platform.getTheme(), themeName());

		return theme;
	}

	public Color getBackground()
	{
		return getTheme().getBackground();
	}

	public void setBackground(Color color)
	{
		getTheme().setBackground(color);
	}

	public Color getForeground()
	{
		return getTheme().getForeground();
	}

	public void setForeground(Color color)
	{
		getTheme().setForeground(color);
	}

	public int getWidth()
	{
		return width;
	}

	public int getHeight()
	{
		return height;
	}

	public Dimension getSize()
	{
		return new Dimension(width, height);
	}

	public Dimension getSize(Dimension size)
	{
		if (size == null)
			return getSize();

		size.width = width;
		size.height = height;
		return size;
	}

	public void setSize(int width, int height)
	{
		if (width < 0 || height < 0)
			throw new IllegalArgumentException("Invalid component size");

		if (this.width == width && this.height == height)
			return;

		this.width = width;
		this.height = height;
		componentChanged(ComponentEvent.COMPONENT_RESIZED);
	}

	public void setSize(Dimension size)
	{
		setSize(size.width, size.height);
	}

	public void setPreferredSize(Dimension size)
	{
		preferred = size;
	}

	public boolean isPreferredSizeSet()
	{
		return preferred != null;
	}

	public Dimension getPreferredSize()
	{
		if (preferred == null)
			return getSize();

		return new Dimension(preferred.width, preferred.height);
	}

	public boolean isVisible()
	{
		return visible;
	}

	public boolean isShowing()
	{
		return visible && parent != null && parent.isShowing();
	}

	public void setVisible(boolean visible)
	{
		if (this.visible == visible)
			return;

		this.visible = visible;
		focusabilityChanged();
		componentChanged(visible ? ComponentEvent.COMPONENT_SHOWN : ComponentEvent.COMPONENT_HIDDEN);
	}

	public boolean isEnabled()
	{
		return enabled;
	}

	public void setEnabled(boolean enabled)
	{
		if (this.enabled == enabled)
			return;

		this.enabled = enabled;
		focusabilityChanged();
	}

	public boolean isFocusable()
	{
		return focusable;
	}

	public void setFocusable(boolean focusable)
	{
		if (this.focusable == focusable)
			return;

		this.focusable = focusable;
		focusabilityChanged();
	}

	void focusabilityChanged()
	{
	}

	public void requestFocus()
	{
		requestFocusInWindow();
	}

	public boolean requestFocusInWindow()
	{
		return hasFocus();
	}

	public boolean hasFocus()
	{
		return focused;
	}

	public Graphics getGraphics()
	{
		if (graphics == null)
			graphics = new Graphics(this);

		return graphics;
	}

	public void paint(Graphics g)
	{
	}

	public void repaint()
	{
		if (!isShowing() || width <= 0 || height <= 0)
			return;

		Graphics g = getGraphics();
		paint(g);
		g.dispose();
	}

	@Override
	public boolean imageUpdate(Image image, int flags, int x, int y, int width, int height)
	{
		return false;
	}

	void showImage(BufferedImage image)
	{
		if (isShowing())
			WindowSystem.present(image);
	}

	public void addKeyListener(KeyListener listener)
	{
		if (listener != null)
			keys.add(listener);
	}

	public void removeKeyListener(KeyListener listener)
	{
		keys.remove(listener);
	}

	public void addMouseListener(MouseListener listener)
	{
		if (listener != null)
			buttons.add(listener);
	}

	public void removeMouseListener(MouseListener listener)
	{
		buttons.remove(listener);
	}

	public void addMouseMotionListener(MouseMotionListener listener)
	{
		if (listener != null)
			motion.add(listener);
	}

	public void removeMouseMotionListener(MouseMotionListener listener)
	{
		motion.remove(listener);
	}

	public void addFocusListener(FocusListener listener)
	{
		if (listener != null)
			focus.add(listener);
	}

	public void removeFocusListener(FocusListener listener)
	{
		focus.remove(listener);
	}

	public void addComponentListener(ComponentListener listener)
	{
		if (listener != null)
			components.add(listener);
	}

	public void removeComponentListener(ComponentListener listener)
	{
		components.remove(listener);
	}

	boolean key(int id, int code, int character, int modifiers)
	{
		keyEvent.reset(id, code, (char) character, modifiers);

		for (int i = 0; i < keys.size(); i++)
		{
			KeyListener listener = keys.get(i);

			if (id == KeyEvent.KEY_PRESSED)
				listener.keyPressed(keyEvent);
			else if (id == KeyEvent.KEY_RELEASED)
				listener.keyReleased(keyEvent);
			else if (id == KeyEvent.KEY_TYPED)
				listener.keyTyped(keyEvent);
		}

		return keyEvent.isConsumed();
	}

	boolean wheel(int x, int y, int steps)
	{
		return false;
	}

	void mouse(int id, int x, int y, int button, int modifiers, int dx, int dy)
	{
		mouseEvent.reset(id, x, y, button, modifiers, dx, dy);

		if (id == MouseEvent.MOUSE_MOVED || id == MouseEvent.MOUSE_DRAGGED)
		{
			for (int i = 0; i < motion.size(); i++)
			{
				MouseMotionListener listener = motion.get(i);

				if (id == MouseEvent.MOUSE_MOVED)
					listener.mouseMoved(mouseEvent);
				else
					listener.mouseDragged(mouseEvent);
			}

			return;
		}

		for (int i = 0; i < buttons.size(); i++)
		{
			MouseListener listener = buttons.get(i);

			if (id == MouseEvent.MOUSE_PRESSED)
				listener.mousePressed(mouseEvent);
			else if (id == MouseEvent.MOUSE_RELEASED)
				listener.mouseReleased(mouseEvent);
			else if (id == MouseEvent.MOUSE_CLICKED)
				listener.mouseClicked(mouseEvent);
			else if (id == MouseEvent.MOUSE_ENTERED)
				listener.mouseEntered(mouseEvent);
			else if (id == MouseEvent.MOUSE_EXITED)
				listener.mouseExited(mouseEvent);
		}
	}

	void focusChanged(boolean focused)
	{
		if (this.focused == focused)
			return;

		this.focused = focused;
		focusEvent.reset(focused ? FocusEvent.FOCUS_GAINED : FocusEvent.FOCUS_LOST);

		for (int i = 0; i < focus.size(); i++)
		{
			FocusListener listener = focus.get(i);

			if (focused)
				listener.focusGained(focusEvent);
			else
				listener.focusLost(focusEvent);
		}
	}

	private void componentChanged(int id)
	{
		componentEvent.reset(id);

		for (int i = 0; i < components.size(); i++)
		{
			ComponentListener listener = components.get(i);

			if (id == ComponentEvent.COMPONENT_RESIZED)
				listener.componentResized(componentEvent);
			else if (id == ComponentEvent.COMPONENT_SHOWN)
				listener.componentShown(componentEvent);
			else if (id == ComponentEvent.COMPONENT_HIDDEN)
				listener.componentHidden(componentEvent);
		}
	}
}
