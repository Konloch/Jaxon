package java.awt;

import java.awt.event.KeyEvent;
import java.awt.event.TextEvent;
import java.awt.event.TextListener;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public abstract class TextComponent extends Widget
{
	private final Listeners listeners = new Listeners();
	private final TextEvent event = new TextEvent(this, TextEvent.TEXT_VALUE_CHANGED);
	private char[] buffer = new char[16];
	private int length, anchor, caret;
	private boolean editable = true;
	private String value = "";

	@Override
	protected String themeName()
	{
		return "TextComponent";
	}

	public void addTextListener(TextListener listener)
	{
		if (listener != null)
			listeners.add(listener);
	}

	public void removeTextListener(TextListener listener)
	{
		listeners.remove(listener);
	}

	private void notifyTextChanged()
	{
		caretChanged();
		changed();

		for (int i = 0; i < listeners.size(); i++)
		{
			TextListener listener = (TextListener) listeners.get(i);
			listener.textValueChanged(event);
		}
	}

	public boolean isEditable()
	{
		return editable;
	}

	public void setEditable(boolean editable)
	{
		this.editable = editable;
		changed();
	}

	public String getText()
	{
		if (value == null)
			value = new String(buffer, 0, length);

		return value;
	}

	public void setText(String text)
	{
		if (text == null)
			text = "";

		if (text.equals(getText()))
			return;

		length = text.length();
		if (length > buffer.length)
			buffer = new char[length];

		for (int i = 0; i < length; i++)
			buffer[i] = text.charAt(i);

		value = text;
		anchor = caret = length;
		notifyTextChanged();
	}

	public int getTextLength()
	{
		return length;
	}

	char characterAt(int index)
	{
		return buffer[index];
	}

	public int getCaretPosition()
	{
		return caret;
	}

	void caretChanged()
	{
	}

	void moveCaret(int position, boolean extend)
	{
		caret = Math.max(0, Math.min(position, length));
		if (!extend)
			anchor = caret;

		caretChanged();
		changed();
	}

	public void setCaretPosition(int position)
	{
		moveCaret(position, false);
	}

	public int getSelectionStart()
	{
		return Math.min(anchor, caret);
	}

	public int getSelectionEnd()
	{
		return Math.max(anchor, caret);
	}

	public void setSelectionStart(int start)
	{
		select(start, getSelectionEnd());
	}

	public void setSelectionEnd(int end)
	{
		select(getSelectionStart(), end);
	}

	public String getSelectedText()
	{
		int start = getSelectionStart();
		return new String(buffer, start, getSelectionEnd() - start);
	}

	public void select(int start, int end)
	{
		anchor = Math.max(0, Math.min(start, length));
		caret = Math.max(anchor, Math.min(end, length));
		caretChanged();
		changed();
	}

	public void selectAll()
	{
		select(0, length);
	}

	private void replace(int start, int end, char character)
	{
		if (!editable || start < 0 || end > length)
			return;

		replace(start, end, null, character);
	}

	void replaceRangeImpl(String text, int start, int end)
	{
		if (start < 0 || end < start || end > length)
			return;

		replace(start, end, text, (char) 0);
	}

	// A keystroke uses the same buffer as bulk edits without allocating a temporary String.
	private void replace(int start, int end, String text, char character)
	{
		int count = text != null ? text.length() : character == 0 ? 0 : 1;
		int next = start + count;
		int size = length - (end - start) + count;

		if (size == length)
		{
			int same = 0;
			while (same < count && buffer[start + same] == (text == null ? character : text.charAt(same)))
				same++;

			if (same == count)
			{
				setCaretPosition(next);
				return;
			}
		}

		if (size > buffer.length)
		{
			char[] larger = new char[Math.max(size, buffer.length * 2)];
			for (int i = 0; i < start; i++)
				larger[i] = buffer[i];

			for (int i = end; i < length; i++)
				larger[next + i - end] = buffer[i];

			buffer = larger;
		}
		else if (next > end)
		{
			for (int i = length - 1; i >= end; i--)
				buffer[next + i - end] = buffer[i];
		}
		else if (next < end)
		{
			for (int i = end; i < length; i++)
				buffer[next + i - end] = buffer[i];
		}

		if (text != null)
		{
			for (int i = 0; i < count; i++)
				buffer[start + i] = text.charAt(i);
		}
		else if (character != 0)
			buffer[start] = character;

		length = size;
		value = null;
		anchor = caret = next;
		notifyTextChanged();
	}

	void newline()
	{
		replace(getSelectionStart(), getSelectionEnd(), '\n');
	}

	void backspace()
	{
		replace(anchor == caret ? caret - 1 : getSelectionStart(), getSelectionEnd(), (char) 0);
	}

	@Override
	boolean handleTyped(char character)
	{
		if (character < 32 || character > 126)
			return false;

		replace(getSelectionStart(), getSelectionEnd(), character);
		return true;
	}

	@Override
	boolean handleKey(KeyEvent event)
	{
		int code = event.getKeyCode();
		boolean extend = event.isShiftDown();

		if (code == KeyEvent.VK_A && (event.isControlDown() || event.isMetaDown()))
			selectAll();
		else if (code == KeyEvent.VK_BACK_SPACE)
			backspace();
		else if (code == KeyEvent.VK_DELETE)
			replace(getSelectionStart(), anchor == caret ? caret + 1 : getSelectionEnd(), (char) 0);
		else if (code == KeyEvent.VK_HOME || code == KeyEvent.VK_END)
			moveCaret(code == KeyEvent.VK_HOME ? 0 : length, extend);
		else if (code == KeyEvent.VK_LEFT || code == KeyEvent.VK_RIGHT)
		{
			if (!extend && anchor != caret)
				setCaretPosition(code == KeyEvent.VK_LEFT ? getSelectionStart() : getSelectionEnd());
			else
				moveCaret(code == KeyEvent.VK_LEFT ? caret - 1 : caret + 1, extend);
		}
		else
			return code == KeyEvent.VK_SPACE;

		return true;
	}
}
