/* Copyright (C) 2007, 2008, 2009 Stefan Frenz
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

package sjc.compbase;

/**
 * VrblStateList: linear list of variables (independent of Vrbl.nextVrbl) with modCopy field
 *
 * @author S. Frenz
 * @version 091109 initial version
 */

public class VrblStateList
{
	public Vrbl vrbl;
	public int modCopy;
	public int finalWrites;
	public VrblStateList next;

	public static boolean written(int flags)
	{
		return (flags & Modifier.MF_UNWRITTEN) == 0 && (flags & Modifier.MF_WRITE) != 0;
	}

	// A finally block and the path entering it both contribute their assignments.
	public static int append(int flags, int state)
	{
		int result = flags | (state & Modifier.MF_WRITE);

		if (written(flags) || written(state))
			result &= ~Modifier.MF_UNWRITTEN;

		return result;
	}

	public static int combine(int first, int second)
	{
		if ((first & Modifier.MF_UNWRITTEN) != 0)
			return second & Modifier.MF_WRITE;

		if ((second & Modifier.MF_UNWRITTEN) != 0)
			return first & Modifier.MF_WRITE;

		if ((first & second & Modifier.MF_ISWRITTEN) != 0)
			return Modifier.MF_ISWRITTEN;

		return ((first | second) & Modifier.MF_WRITE) == 0 ? 0 : Modifier.MF_MAYBEWRITTEN;
	}
}
