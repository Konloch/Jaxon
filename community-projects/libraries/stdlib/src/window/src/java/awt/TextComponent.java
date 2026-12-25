package java.awt;

import java.awt.event.KeyEvent;
import java.awt.event.TextEvent;
import java.awt.event.TextListener;
import java.platform.Clipboard;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public abstract class TextComponent extends Widget
{
	private static final int MAX_LENGTH = 0x7FFFFFFF / 2 - 32;
	private final Listeners listeners = new Listeners();
	private final TextEvent event = new TextEvent(this, TextEvent.TEXT_VALUE_CHANGED);
	private char[] buffer = new char[16];
	private char[] input = new char[16];
	private char pending;
	private int length, gap, anchor, caret, highSurrogates;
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
		caretChanged(true);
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
		pending = 0;
		this.editable = editable;
		changed();

		if (owner != null && owner.getFocusOwner() == this)
			owner.updateKeyboard();
	}

	public String getText()
	{
		if (value == null)
			value = new String(buffer, contiguous(0, length), length);

		return value;
	}

	private int capacity(int size)
	{
		return buffer.length > MAX_LENGTH / 2 ? size : Math.max(size, buffer.length * 2);
	}

	public void setText(String text)
	{
		if (text == null)
			text = "";

		pending = 0;
		int size = text.length();

		if (text == value || size > MAX_LENGTH)
			return;

		if (size == length)
		{
			int same = 0;
			while (same < size && characterAt(same) == text.charAt(same))
				same++;

			if (same == size)
			{
				if (value == null)
					value = text;

				return;
			}
		}

		if (size > buffer.length)
			buffer = new char[capacity(size)];

		length = gap = size;
		highSurrogates = 0;
		for (int i = 0; i < length; i++)
		{
			char c = text.charAt(i);
			buffer[i] = c;

			if (Character.isHighSurrogate(c))
				highSurrogates++;
		}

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
		return buffer[index < gap ? index : index + (buffer.length - length)];
	}

	// The unused space starts at gap. Keep it next to the edit instead of shifting the entire suffix.
	private void moveGap(int position)
	{
		int space = buffer.length - length;

		if (space > 0 && position < gap)
		{
			for (int i = gap - 1; i >= position; i--)
				buffer[i + space] = buffer[i];
		}
		else if (space > 0 && position > gap)
		{
			for (int i = gap; i < position; i++)
				buffer[i] = buffer[i + space];
		}

		gap = position;
	}

	private int contiguous(int start, int end)
	{
		if (start >= gap)
			return start + (buffer.length - length);

		if (end > gap)
			moveGap(end);

		return start;
	}

	boolean hasHighSurrogates()
	{
		return highSurrogates != 0;
	}

	boolean insidePair(int position)
	{
		return position > 0 && position < length && Character.isSurrogatePair(characterAt(position - 1), characterAt(position));
	}

	int codePointAt(int index)
	{
		return highSurrogates != 0 && insidePair(index + 1) ? Character.toCodePoint(characterAt(index), characterAt(index + 1)) : characterAt(index);
	}

	int previous(int position)
	{
		return insidePair(position - 1) ? position - 2 : position - 1;
	}

	int next(int position)
	{
		return highSurrogates != 0 && insidePair(position + 1) ? position + 2 : position + 1;
	}

	int advance(int start, int end, int columns)
	{
		if (highSurrogates == 0)
			return start + Math.min(end - start, Math.max(0, columns));

		while (start < end && columns-- > 0)
			start = next(start);

		return start;
	}

	int cells(int start, int end)
	{
		if (highSurrogates == 0)
			return end - start;

		int count = 0;
		for (int i = start; i < end; i = next(i))
			count++;

		return count;
	}

	public int getCaretPosition()
	{
		return caret;
	}

	void caretChanged(boolean textChanged)
	{
	}

	void moveCaret(int position, boolean extend)
	{
		pending = 0;
		caret = Math.max(0, Math.min(position, length));

		if (highSurrogates != 0 && insidePair(caret))
			caret--;

		if (!extend)
			anchor = caret;

		caretChanged(false);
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
		int start = getSelectionStart(), end = getSelectionEnd();
		return new String(buffer, contiguous(start, end), end - start);
	}

	public void select(int start, int end)
	{
		pending = 0;
		anchor = Math.max(0, Math.min(start, length));
		caret = Math.max(anchor, Math.min(end, length));

		if (highSurrogates != 0)
		{
			if (insidePair(anchor))
				anchor--;

			if (insidePair(caret))
				caret = end > start ? caret + 1 : anchor;
		}

		caretChanged(false);
		changed();
	}

	public void selectAll()
	{
		select(0, length);
	}

	private boolean copySelection()
	{
		if (anchor == caret || this instanceof TextField && ((TextField) this).echoCharIsSet())
			return false;

		int start = getSelectionStart(), end = getSelectionEnd();
		return Clipboard.write(buffer, contiguous(start, end), end - start);
	}

	public void copy()
	{
		copySelection();
	}

	public void cut()
	{
		if (editable && copySelection())
			replace(getSelectionStart(), getSelectionEnd(), null, 0);
	}

	public void paste()
	{
		if (!editable)
			return;

		int count = Clipboard.read(input, 0, input.length);

		if (count > input.length)
		{
			input = new char[Math.max(count, input.length * 2)];
			count = Clipboard.read(input, 0, input.length);
		}

		if (count <= 0 || count > input.length)
			return;

		if (this instanceof TextField)
		{
			for (int i = 0; i < count; i++)
			{
				if (input[i] == '\n')
					input[i] = ' ';
			}
		}

		replace(getSelectionStart(), getSelectionEnd(), null, count);
	}

	private void replace(int start, int end, char character)
	{
		if (!editable || start < 0 || end > length)
			return;

		input[0] = character;
		replace(start, end, null, character == 0 ? 0 : 1);
	}

	void replaceRangeImpl(String text, int start, int end)
	{
		if (start < 0 || end < start || end > length)
			return;

		if (highSurrogates != 0)
		{
			if (insidePair(end))
				end = end == start ? end - 1 : end + 1;

			if (insidePair(start))
				start--;
		}

		replace(start, end, text, text == null ? 0 : text.length());
	}

	// A keystroke uses the same buffer as bulk edits without allocating a temporary String.
	private void replace(int start, int end, String text, int count)
	{
		pending = 0;
		int retained = length - (end - start);

		if (count > MAX_LENGTH - retained)
			return;

		int next = start + count;
		int size = retained + count;

		if (size == length)
		{
			int same = 0;
			while (same < count && characterAt(start + same) == (text == null ? input[same] : text.charAt(same)))
				same++;

			if (same == count)
			{
				setCaretPosition(next);
				return;
			}
		}

		if (retained == 0)
			highSurrogates = 0;
		else if (highSurrogates != 0)
		{
			for (int i = start; i < end; i++)
			{
				if (Character.isHighSurrogate(characterAt(i)))
					highSurrogates--;
			}
		}

		// A deletion spanning the gap already has both retained ranges in place.
		if (gap < start)
			moveGap(start);
		else if (gap > end)
			moveGap(end);

		if (size > buffer.length)
		{
			char[] larger = new char[capacity(size)];
			for (int i = 0; i < start; i++)
				larger[i] = buffer[i];

			int suffix = length - end;
			for (int i = 1; i <= suffix; i++)
				larger[larger.length - i] = buffer[buffer.length - i];

			buffer = larger;
		}

		for (int i = 0; i < count; i++)
		{
			char c = text == null ? input[i] : text.charAt(i);
			buffer[start + i] = c;

			if (Character.isHighSurrogate(c))
				highSurrogates++;
		}

		length = size;
		gap = next;
		value = null;
		anchor = caret = highSurrogates != 0 && insidePair(next) ? next + 1 : next;
		notifyTextChanged();
	}

	void newline()
	{
		replace(getSelectionStart(), getSelectionEnd(), '\n');
	}

	void backspace()
	{
		replace(anchor == caret ? previous(caret) : getSelectionStart(), getSelectionEnd(), (char) 0);
	}

	@Override
	void dismiss()
	{
		pending = 0;
	}

	@Override
	boolean handleTyped(char character)
	{
		char high = pending;
		pending = 0;

		if (!editable || character < 32 || character >= 127 && character < 160 || character == KeyEvent.CHAR_UNDEFINED)
			return false;

		if (Character.isHighSurrogate(character))
			pending = character;
		else if (Character.isLowSurrogate(character))
		{
			if (high == 0)
				return false;

			input[0] = high;
			input[1] = character;
			replace(getSelectionStart(), getSelectionEnd(), null, 2);
		}
		else
			replace(getSelectionStart(), getSelectionEnd(), character);

		return true;
	}

	@Override
	boolean handleKey(KeyEvent event)
	{
		int code = event.getKeyCode();
		boolean extend = event.isShiftDown();
		boolean shortcut = !event.isAltGraphDown() && !event.isAltDown() && (event.isControlDown() || event.isMetaDown());
		pending = 0;

		if (code == KeyEvent.VK_A && shortcut)
			selectAll();
		else if (code == KeyEvent.VK_C && shortcut)
			copy();
		else if (code == KeyEvent.VK_X && shortcut)
			cut();
		else if (code == KeyEvent.VK_V && shortcut)
			paste();
		else if (code == KeyEvent.VK_BACK_SPACE)
			backspace();
		else if (code == KeyEvent.VK_DELETE)
			replace(getSelectionStart(), anchor == caret ? next(caret) : getSelectionEnd(), (char) 0);
		else if (code == KeyEvent.VK_HOME || code == KeyEvent.VK_END)
			moveCaret(code == KeyEvent.VK_HOME ? 0 : length, extend);
		else if (code == KeyEvent.VK_LEFT || code == KeyEvent.VK_RIGHT)
		{
			if (!extend && anchor != caret)
				setCaretPosition(code == KeyEvent.VK_LEFT ? getSelectionStart() : getSelectionEnd());
			else
				moveCaret(code == KeyEvent.VK_LEFT ? previous(caret) : next(caret), extend);
		}
		else
			return code == KeyEvent.VK_SPACE;

		return true;
	}
}
