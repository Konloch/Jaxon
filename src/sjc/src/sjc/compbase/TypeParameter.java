/*
 * Copyright (C) 2026 Konloch
 *
 * This file is part of the Jaxon project.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package sjc.compbase;

/**
 * @author Konloch
 * @date 12/17/2026
 */
public class TypeParameter extends Token
{
	public String name;
	public TypeRef bound, lower;
	public TypeRef[] additional;
	TypeRef source;
	public Unit unit;
	public Mthd mthd;
	public int index, wildcard;
	boolean resolving;

	public TypeParameter(String name, TypeRef bound, int fid, int line, int col)
	{
		super(fid, line, col);
		this.name = name;
		this.bound = bound;
	}

	public int boundCount()
	{
		return additional == null ? 1 : additional.length + 1;
	}

	public TypeRef getBound(int index)
	{
		return index == 0 ? bound : additional[index - 1];
	}

	public Unit nextInterface(Unit unit)
	{
		// Capture can repeat an interface. Advance past its last occurrence.
		Unit next = null;
		for (TypeParameter param = this; param != null; param = param.bound.param)
		{
			for (int i = 1; i < param.boundCount(); i++)
			{
				Unit current = param.getBound(i).qid.unitDest;

				if (current == unit)
					next = null;
				else if (next == null && current != bound.qid.unitDest)
					next = current;
			}
		}

		return next;
	}
}
