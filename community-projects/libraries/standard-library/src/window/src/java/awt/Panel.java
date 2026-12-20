package java.awt;

import java.awt.event.*;
import java.platform.WindowSystem;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public class Panel extends Canvas implements KeyListener, MouseListener, MouseMotionListener, FocusListener
{
	private Widget[] children = new Widget[8];
	private int count;
	private Widget focus, capture, saved;
	private Dialog dialog;
	private ScreenKeyboard keyboard;
	private boolean screenKeyboard = !WindowSystem.HAS_KEYBOARD, active = true;
	private int surfaceWidth, surfaceHeight;
	private Graphics painter;
	private boolean dirty = true;
	private int held, themeRevision;

	public Panel()
	{
		addKeyListener(this);
		addMouseListener(this);
		addMouseMotionListener(this);
		addFocusListener(this);
	}

	public void setSurfaceSize(int width, int height)
	{
		painter = new Graphics(width, height);
		surfaceWidth = width;
		surfaceHeight = height;
		dirty = true;
	}

	public Widget add(Widget child)
	{
		if (count == children.length)
		{
			Widget[] larger = new Widget[count * 2];
			for (int i = 0; i < count; i++)
				larger[i] = children[i];

			children = larger;
		}

		children[count++] = child;
		child.owner = this;
		if (focus == null && child.focusable())
			focus(child);

		dirty = true;
		return child;
	}

	public Widget getFocusOwner()
	{
		return active ? focus : null;
	}

	void availabilityChanged(Widget child)
	{
		dirty = true;
		if (child.focusable())
		{
			if (focus == null)
				focus(child);

			return;
		}

		if (capture == child)
			cancelCapture();

		if (focus == child)
		{
			navigate(1);
			if (focus == child)
				focus(null);
		}
	}

	private void cancelCapture()
	{
		if (capture != null)
		{
			capture.pressed = false;
			capture = null;
		}
	}

	public void focus(Widget child)
	{
		if (child == focus || child != null && (child.owner != this || !child.focusable()))
			return;

		if (dialog != null && child != null && child != dialog.cancel && child != dialog.confirm)
			return;

		Widget previous = focus;
		focus = child;
		keyboard = null;
		dirty = true;

		if (previous != null)
		{
			previous.dismiss();
			previous.focusChanged(false);
		}

		if (active && focus == child && child != null)
			child.focusChanged(true);
	}

	public void setScreenKeyboardEnabled(boolean enabled)
	{
		screenKeyboard = enabled;
		if (!enabled)
			keyboard = null;

		dirty = true;
	}

	private boolean openKeyboard(Widget child)
	{
		if (!screenKeyboard || !(child instanceof TextComponent) || !((TextComponent) child).isEditable())
			return false;

		int width = painter == null ? getWidth() : surfaceWidth;
		int height = painter == null ? getHeight() : surfaceHeight;
		keyboard = new ScreenKeyboard((TextComponent) child, width, height);
		return true;
	}

	private void closeKeyboard()
	{
		boolean submit = keyboard.submit;
		keyboard = null;

		if (submit)
			focus.activate();
	}

	public void showDialog(Dialog dialog)
	{
		if (this.dialog != null)
			return;

		cancelCapture();
		this.dialog = dialog;
		dialog.cancel.owner = this;
		dialog.confirm.owner = this;
		saved = focus;
		focus(dialog.cancel.focusable() ? dialog.cancel : dialog.confirm);
	}

	public void closeDialog()
	{
		if (dialog == null)
			return;

		cancelCapture();
		dialog.cancel.owner = null;
		dialog.confirm.owner = null;
		dialog = null;
		focus(saved != null && saved.focusable() ? saved : null);
		saved = null;

		if (focus == null)
			navigate(1);
	}

	public boolean isDialogOpen()
	{
		return dialog != null;
	}

	public void invalidate()
	{
		dirty = true;
	}

	protected void tick()
	{
	}

	protected void paintBackground(Graphics g)
	{
		g.setColor(getBackground());
		g.fillRect(0, 0, surfaceWidth, surfaceHeight);
	}

	private void draw(Widget child)
	{
		child.paint(painter);

		if (child.hasFocus())
		{
			Theme theme = child.getTheme();
			int offset = theme.getInt("focusOffset");
			painter.setColor(theme.getColor("focus"));
			painter.drawRect(child.x - offset, child.y - offset, child.w + offset * 2 - 1, child.h + offset * 2 - 1);
		}
	}

	@Override
	protected String themeName()
	{
		return "Panel";
	}

	@Override
	public void paint(Graphics g)
	{
		if (painter == null)
			setSurfaceSize(getWidth(), getHeight());

		tick();

		if (themeRevision != Theme.getRevision())
		{
			themeRevision = Theme.getRevision();
			dirty = true;
		}

		if (!dirty && WindowSystem.RETAINS_FRAME)
			return;

		if (dirty)
		{
			dirty = false;
			paintBackground(painter);

			for (int i = 0; i < count; i++)
			{
				Widget child = children[i];
				if (child.isVisible() && !child.popup())
					draw(child);
			}

			if (focus != null && focus.popup())
				draw(focus);

			if (dialog != null)
			{
				dialog.paint(painter);
				draw(dialog.cancel);
				draw(dialog.confirm);
			}

			if (keyboard != null)
				keyboard.paint(painter);
		}

		painter.present(this);
	}

	protected void navigate(int delta)
	{
		if (dialog != null)
		{
			focus(focus == dialog.cancel ? dialog.confirm : dialog.cancel);
			return;
		}

		int index = 0;
		while (index < count && children[index] != focus)
			index++;

		if (index == count)
			index = delta > 0 ? -1 : 0;

		for (int i = 0; i < count; i++)
		{
			index = (index + delta + count) % count;
			Widget child = children[index];
			if (child.focusable())
			{
				focus(child);
				return;
			}
		}
	}

	protected void horizontal(int delta)
	{
		if (!focus.arrow(delta))
			navigate(delta);
	}

	@Override
	public void keyPressed(KeyEvent event)
	{
		int code = event.getKeyCode();
		if (!active || focus == null || event.isConsumed())
			return;

		boolean repeat = code == held;
		held = code;
		dirty = true;

		if (keyboard != null)
		{
			if (keyboard.key(code))
				closeKeyboard();

			event.consume();
			return;
		}

		Widget target = focus;
		if (target.key(KeyEvent.KEY_PRESSED, code, event.getKeyChar(), event.getModifiersEx()) || focus != target ||
				code == KeyEvent.VK_SPACE && openKeyboard(target) || target.handleKey(event))
		{
			event.consume();
			return;
		}

		if (repeat)
			return;

		if (code == KeyEvent.VK_ESCAPE)
		{
			if (dialog != null)
				dialog.cancel.activate();
			else if (focus instanceof TextArea)
				navigate(1);
			else
				focus.dismiss();
		}
		else if (code == KeyEvent.VK_SPACE || code == KeyEvent.VK_ENTER)
			focus.activate();
		else if (code == KeyEvent.VK_LEFT || code == KeyEvent.VK_RIGHT)
			horizontal(code == KeyEvent.VK_LEFT ? -1 : 1);
		else if (code == KeyEvent.VK_UP || code == KeyEvent.VK_DOWN || code == KeyEvent.VK_TAB)
		{
			int delta = code == KeyEvent.VK_UP || code == KeyEvent.VK_TAB && event.isShiftDown() ? -1 : 1;
			if (focus.popup() && code != KeyEvent.VK_TAB)
				focus.arrow(delta);
			else
				navigate(delta);
		}
		else
			return;

		event.consume();
	}

	@Override
	public void keyReleased(KeyEvent event)
	{
		if (event.getKeyCode() == held)
			held = 0;

		if (active && focus != null && keyboard == null && focus.key(KeyEvent.KEY_RELEASED, event.getKeyCode(), event.getKeyChar(), event.getModifiersEx()))
			event.consume();
	}

	private Widget hit(int x, int y)
	{
		if (dialog != null)
		{
			if (dialog.cancel.focusable() && dialog.cancel.contains(x, y))
				return dialog.cancel;

			return dialog.confirm.focusable() && dialog.confirm.contains(x, y) ? dialog.confirm : null;
		}

		if (focus != null && focus.popup())
		{
			if (focus.contains(x, y))
				return focus;

			focus.dismiss();
			return null;
		}

		for (int i = count - 1; i >= 0; i--)
		{
			Widget child = children[i];
			if (child.focusable() && child.contains(x, y))
				return child;
		}

		return null;
	}

	@Override
	boolean wheel(int x, int y, int steps)
	{
		if (painter == null || getWidth() <= 0 || getHeight() <= 0 || keyboard != null || dialog != null || focus != null && focus.popup())
			return false;

		Widget child = hit(x * surfaceWidth / getWidth(), y * surfaceHeight / getHeight());
		return child instanceof TextArea && ((TextArea) child).scroll(steps);
	}

	private void pointer(MouseEvent event, int type)
	{
		if (painter == null || getWidth() <= 0 || getHeight() <= 0)
			return;

		int x = event.getX() * surfaceWidth / getWidth();
		int y = event.getY() * surfaceHeight / getHeight();
		dirty = true;

		if (keyboard != null)
		{
			if (type != MouseEvent.MOUSE_PRESSED)
				return;

			if (!keyboard.above(y))
			{
				if (keyboard.click(x, y))
					closeKeyboard();

				return;
			}

			closeKeyboard();
		}

		if (type == MouseEvent.MOUSE_PRESSED)
		{
			if (capture != null)
				capture.pressed = false;

			capture = hit(x, y);
			if (capture == null)
				return;

			if (capture != focus)
				focus(capture);

			capture.pressed = true;
			capture.press(x, y);
		}
		else if (capture != null)
		{
			if (type == MouseEvent.MOUSE_DRAGGED)
				capture.drag(x, y);
			else
			{
				Widget target = capture;
				capture = null;
				target.pressed = false;
				if (!target.contains(x, y) || target instanceof TextArea && !((TextArea) target).editing())
					return;

				if (!openKeyboard(target))
					target.click();
			}
		}
	}

	@Override
	public void mousePressed(MouseEvent event)
	{
		pointer(event, MouseEvent.MOUSE_PRESSED);
	}

	@Override
	public void mouseDragged(MouseEvent event)
	{
		pointer(event, MouseEvent.MOUSE_DRAGGED);
	}

	@Override
	public void mouseReleased(MouseEvent event)
	{
		pointer(event, MouseEvent.MOUSE_RELEASED);
	}

	@Override
	public void focusLost(FocusEvent event)
	{
		active = false;
		held = 0;
		keyboard = null;
		cancelCapture();

		if (focus != null)
		{
			focus.dismiss();
			focus.focusChanged(false);
		}

		dirty = true;
	}

	@Override
	public void focusGained(FocusEvent event)
	{
		active = true;
		if (focus != null)
			focus.focusChanged(true);

		dirty = true;
	}

	@Override
	public void keyTyped(KeyEvent event)
	{
		if (!active || focus == null || keyboard != null || event.isConsumed())
			return;

		Widget target = focus;
		char value = event.getKeyChar();
		if (target.key(KeyEvent.KEY_TYPED, KeyEvent.VK_UNDEFINED, value, event.getModifiersEx()) || focus != target)
			event.consume();
		else if (event.isAltGraphDown() || !event.isControlDown() && !event.isMetaDown() && !event.isAltDown())
		{
			if (target.handleTyped(value))
				event.consume();
		}
	}

	@Override
	public void mouseClicked(MouseEvent event)
	{
	}

	@Override
	public void mouseMoved(MouseEvent event)
	{
	}

	@Override
	public void mouseEntered(MouseEvent event)
	{
	}

	@Override
	public void mouseExited(MouseEvent event)
	{
	}
}
