/* Copyright (C) 2005, 2006, 2007, 2008, 2009, 2010, 2012 Stefan Frenz
 *
 * This file is part of SJC, the Small Java Compiler written by Stefan Frenz.
 *
 * SJC is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * SJC is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with SJC. If not, see <http://www.gnu.org/licenses/>.
 */

package sjc.osio;

/**
 * TextReader: interface to read text
 *
 * @author S. Frenz
 * @version 120227 cleaned up "package sjc." typo
 * version 100513 changed initData and removed abstract modifier
 * version 100114 removed len as data now must not contain extra bytes
 * version 091109 fixed column
 * version 091102 made pos and data public to be read outside package
 * version 090303 adopted changed osio package structure
 * version 090207 added copyright notice
 * version 080202 removed eof as it is not required anymore
 * version 070331 got system independent code
 * version 060712 streamlined version
 * version 060607 initial version
 */

public class TextReader
{
	public char nextChar, lookAhead;
	public int line, col, pos;
	public byte[] data;
	public boolean invalidUTF8, invalidEscape, javaSource;

	protected boolean errorOccurred;
	private int offset, lookAheadPos;
	private char lowSurrogate;
	private boolean oddSlashes, escapedSlash;

	public boolean initData(byte[] idata)
	{
		return initData(idata, false);
	}

	public boolean initData(byte[] idata, boolean javaSource)
	{
		line = 1;
		col = 1;
		pos = 0;
		offset = 0;
		lookAheadPos = 0;
		nextChar = '\0';
		lookAhead = '\0';
		lowSurrogate = '\0';
		invalidUTF8 = false;
		invalidEscape = false;
		oddSlashes = false;
		escapedSlash = false;
		this.javaSource = javaSource;
		data = idata;
		errorOccurred = data == null;

		if (errorOccurred)
			return false;

		nextChar = decode();
		lookAhead = decode();
		return true;
	}

	public void copyFrom(TextReader source)
	{
		nextChar = source.nextChar;
		lookAhead = source.lookAhead;
		line = source.line;
		col = source.col;
		pos = source.pos;
		data = source.data;
		invalidUTF8 = source.invalidUTF8;
		invalidEscape = source.invalidEscape;
		javaSource = source.javaSource;
		oddSlashes = source.oddSlashes;
		escapedSlash = source.escapedSlash;
		errorOccurred = source.errorOccurred;
		offset = source.offset;
		lookAheadPos = source.lookAheadPos;
		lowSurrogate = source.lowSurrogate;
	}

	private char backslash()
	{
		// A translated backslash permits the next raw backslash to start an escape.
		boolean eligible = !oddSlashes || escapedSlash;
		oddSlashes = !oddSlashes;
		escapedSlash = false;

		if (!eligible || offset >= data.length || data[offset] != 'u')
			return '\\';

		while (offset < data.length && data[offset] == 'u')
			offset++;

		int value = 0;
		for (int i = 0; i < 4; i++)
		{
			int digit = offset < data.length ? data[offset++] : -1;

			if (digit >= '0' && digit <= '9')
				digit -= '0';
			else if (digit >= 'a' && digit <= 'f')
				digit -= 'a' - 10;
			else if (digit >= 'A' && digit <= 'F')
				digit -= 'A' - 10;
			else
			{
				invalidEscape = true;
				return (char) 0xFFFD;
			}

			value = value << 4 | digit;
		}

		escapedSlash = value == '\\';

		if (!escapedSlash)
			oddSlashes = false;

		return (char) value;
	}

	private char decode()
	{
		// Both halves of a surrogate pair refer to the same source byte offset.
		if (lowSurrogate != '\0')
		{
			char next = lowSurrogate;
			lowSurrogate = '\0';
			return next;
		}

		lookAheadPos = offset;

		if (offset >= data.length)
			return '\0';

		int first = data[offset++] & 255;

		if (javaSource && first == '\\')
			return backslash();

		oddSlashes = false;
		escapedSlash = false;

		if (first < 128)
			return (char) first;

		int count = first < 0xC2 || first > 0xF4 ? -1 : first < 0xE0 ? 1 : first < 0xF0 ? 2 : 3;
		int value = first & (127 >> (count + 1));
		int read = 0;
		while (read < count && offset < data.length)
		{
			int next = data[offset] & 255;

			if ((next & 0xC0) != 0x80)
				break;

			value = (value << 6) | (next & 63);
			offset++;
			read++;
		}

		if (read != count || count == 2 && value < 0x800 || count == 3 && value < 0x10000 ||
				value >= 0xD800 && value <= 0xDFFF || value > 0x10FFFF)
		{
			invalidUTF8 = true;
			return (char) 0xFFFD;
		}

		if (value < 0x10000)
			return (char) value;

		value -= 0x10000;
		lowSurrogate = (char) (0xDC00 + (value & 1023));
		return (char) (0xD800 + (value >> 10));
	}

	public boolean atEnd()
	{
		return pos >= data.length;
	}

	public void readChar()
	{
		if (errorOccurred)
			return;

		pos = lookAheadPos;
		nextChar = lookAhead;

		switch (nextChar)
		{
			case '\n':
				line++;
				col = 0;
				break;
			case '\0':
				if (atEnd())
					return;

				col++;
				break;
			case '\r':
				break;
			default:
				col++;
		}

		lookAhead = decode();
	}
}
