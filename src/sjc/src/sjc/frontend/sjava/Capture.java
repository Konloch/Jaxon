/*
 * Copyright (C) 2026 Konloch
 *
 * This file is part of the Jaxon project.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package sjc.frontend.sjava;

import sjc.compbase.*;

/**
 * @author Konloch
 * @date 12/17/2026
 */
class Capture extends Vrbl
{
	AccVar source;
	Capture nextCapture;

	private Capture(Clss unit, AccVar source, int state)
	{
		super("<" + source.name + ">", Modifier.M_PRIV | Modifier.M_FIN | (state & Modifier.MF_ISWRITTEN), source.fileID, source.line, source.col);
		this.source = source;
		owner = unit;
		type = source.type;
	}

	static void bind(Clss unit, Mthd method, Context ctx)
	{
		ctx.recycleVrblStatelist(unit.captureLocals);
		unit.captureLocals = ctx.copyVrblListState(method.vars, null);
		unit.captureParams = method.param;
	}

	static void reset(Clss unit, Context ctx)
	{
		ctx.recycleVrblStatelist(unit.captureLocals);
		unit.captureLocals = null;
		unit.captureParams = null;
		unit.captures = null;

		while (unit.vars instanceof Capture)
			unit.vars = unit.vars.nextVrbl;
	}

	static Capture find(Clss unit, String name, Context ctx)
	{
		for (VrblStateList local = unit.captureLocals; local != null; local = local.next)
			if (name.equals(local.vrbl.name))
				return field(unit, local.vrbl, local.modCopy);

		for (Param param = unit.captureParams; param != null; param = param.nextParam)
			if (name.equals(param.name))
				return field(unit, param, param.modifier);

		if ((unit.modifier & Modifier.M_STAT) == 0 && unit.outerUnit instanceof Clss &&
				((Clss) unit.outerUnit).anonymous && unit.outerUnit.searchVariable(name, ctx) == null)
		{
			Capture outer = find((Clss) unit.outerUnit, name, ctx);

			if (outer != null)
				return field(unit, outer, outer.modifier);
		}

		return null;
	}

	private static Capture field(Clss unit, AccVar source, int state)
	{
		for (Capture capture = unit.captures; capture != null; capture = capture.nextCapture)
			if (capture.source == source)
				return capture;

		return new Capture(unit, source, state);
	}

	boolean resolve(ExVar use, Context ctx)
	{
		if (location != L_NOTRDY)
			return true;

		if (source instanceof Capture && !((Capture) source).resolve(use, ctx))
			return false;

		if ((modifier & Modifier.MF_ISWRITTEN) == 0)
		{
			use.printPos(ctx, "variable ");
			ctx.out.print(source.name);
			ctx.out.print(" may not have been initialized");
			return false;
		}

		if (source.captureInvalid)
		{
			use.printPos(ctx, "captured variable ");
			ctx.out.print(source.name);
			ctx.out.print(" must be final or effectively final");
			return false;
		}

		if (source instanceof Vrbl && (source.modifier & Modifier.M_FIN) != 0 && type.arrDim == 0)
		{
			Expr value = ((Vrbl) source).init;

			if (value != null && (type.baseType > 0 && value.calcConstantType(ctx) != 0 ||
					type.baseType == StdTypes.T_QID && type.qid.unitDest == ctx.langString && ExStr.getConstant(value, ctx) != null))
			{
				init = value;
				location = L_CONST;
				modifier |= Modifier.M_STAT;
				return true;
			}
		}

		if (!enterSize(L_UNIT, ctx))
			return false;

		source.captured = true;
		modifier |= Modifier.MA_ACCSSD;
		nextVrbl = owner.vars;
		owner.vars = this;

		Clss unit = (Clss) owner;
		nextCapture = unit.captures;
		unit.captures = this;
		return true;
	}
}
