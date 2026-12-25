/*
 * Copyright (C) 2026 Konloch
 *
 * This file is part of the Jaxon project.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package sjc.output;

import sjc.compbase.*;

/**
 * @author Konloch
 * @date 12/17/2026
 */
public final class ExportSignature
{
	static boolean floating(int type)
	{
		return type == StdTypes.T_FLT || type == StdTypes.T_DBL;
	}

	static boolean wide(int type)
	{
		return type == StdTypes.T_LONG || type == StdTypes.T_DBL;
	}

	static boolean scalar(TypeRef type)
	{
		return type.arrDim == 0 && (type.baseType == StdTypes.T_INT || type.baseType == StdTypes.T_LONG || floating(type.baseType));
	}

	static boolean pointer(TypeRef type)
	{
		return type.arrDim == 0 && (type.isStructType() || type.baseType == StdTypes.T_QID &&
				(type.qid.unitDest.marker & Marks.K_CALLBACK) != 0);
	}

	static boolean argument(Param p)
	{
		return scalar(p.type) || pointer(p.type) || buffer(p) || (p.type.arrDim == 0 && p.type.baseType == StdTypes.T_BYTE);
	}

	public static boolean buffer(Param p)
	{
		return p.type.baseType == StdTypes.T_BYTE && p.type.arrDim == 1 && p.nextParam != null &&
				p.nextParam.type.baseType == StdTypes.T_INT && p.nextParam.type.arrDim == 0;
	}

	public static boolean borrowed(Mthd method)
	{
		if ((method.marker & Marks.K_EXPORT) == 0)
			return false;

		for (Param p = method.param; p != null; p = p.nextParam)
			if (buffer(p))
				return true;

		return false;
	}
}
