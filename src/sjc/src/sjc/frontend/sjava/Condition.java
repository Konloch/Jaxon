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
 * Keep the requested outcome in the method variables and save the other until its branch is resolved.
 *
 * @author Konloch
 * @date 12/17/2026
 */
class Condition
{
	private final Mthd mthdContext;
	private final Context ctx;
	private VrblStateList other;

	Condition(Mthd mthdContext, Context ctx)
	{
		this.mthdContext = mthdContext;
		this.ctx = ctx;
	}

	Expr resolve(Expr value, boolean whenTrue, Unit unitContext, int resolveFlags)
	{
		if (!resolve(value, whenTrue, unitContext, resolveFlags | Expr.RF_CHECKREAD, ctx.boolType))
			return null;

		return Boxing.unbox(value, unitContext, mthdContext, ctx);
	}

	boolean resolve(Expr value, boolean whenTrue, Unit unitContext, int resolveFlags, TypeRef preferredType)
	{
		if (value instanceof ExEnc && ((ExEnc) value).convertTo == null && value.baseType == 0)
		{
			ExEnc enc = (ExEnc) value;
			return resolve(enc.ex, whenTrue, unitContext, resolveFlags, preferredType) && enc.implConvResolve(unitContext, ctx);
		}

		if (value instanceof ExUna && ((ExUna) value).isNot())
		{
			ExUna unary = (ExUna) value;
			return resolve(unary.ex, !whenTrue, unitContext, resolveFlags, preferredType) && unary.resolveOperand(unitContext, mthdContext, ctx);
		}

		if (value instanceof ExChoose)
			return ((ExChoose) value).resolve(unitContext, mthdContext, resolveFlags, preferredType, ctx, this, whenTrue);

		if (value instanceof ExBin && ((ExBin) value).op >>> 16 == Ops.S_LOG)
			return resolveLogical((ExBin) value, whenTrue, unitContext, resolveFlags);

		if (!value.resolve(unitContext, mthdContext, resolveFlags, preferredType, ctx))
			return false;

		other = ctx.copyVrblListState(mthdContext.vars, mthdContext.checkInitVars);

		if (value.isBoolType() && value.calcConstantType(ctx) == StdTypes.T_INT)
			markImpossible(other, (value.getConstIntValue(ctx) == 1) == whenTrue);

		return true;
	}

	// An impossible outcome is both assigned and unassigned for variables already in scope.
	static void markImpossible(VrblStateList state, boolean saved)
	{
		for (VrblStateList i = state; i != null; i = i.next)
		{
			if (i.vrbl.init != null || i.vrbl instanceof CatchBlock.Parameter)
				continue;

			int flags = saved ? i.modCopy : i.vrbl.modifier;
			flags = (flags & ~Modifier.MF_WRITE) | Modifier.MF_ISWRITTEN | Modifier.MF_UNWRITTEN;

			if (saved)
				i.modCopy = flags;
			else
				i.vrbl.modifier = flags;
		}
	}

	boolean resolveLogical(ExBin bin, boolean whenTrue, Unit unitContext, int resolveFlags)
	{
		boolean and = (bin.op & 0xFFFF) == Ops.L_AND;

		if (!resolve(bin.le, and, unitContext, resolveFlags, null))
			return false;

		VrblStateList skipped = other;

		if (!resolve(bin.ri, !and, unitContext, resolveFlags, null) || !bin.resolveOperands(unitContext, mthdContext, resolveFlags, ctx))
			return false;

		// Both false exits of && meet here, as do both true exits of ||.
		merge(skipped);

		if (whenTrue == and)
			swap();

		return true;
	}

	void swap()
	{
		VrblStateList state = ctx.copyVrblListState(mthdContext.vars, mthdContext.checkInitVars);
		restore();
		other = state;
	}

	void restore()
	{
		ctx.setVrblListState(mthdContext.vars, mthdContext.checkInitVars, other);
		ctx.recycleVrblStatelist(other);
	}

	void finish(boolean fallsThrough, boolean otherFallsThrough)
	{
		if (!fallsThrough)
			restore();
		else if (otherFallsThrough)
			merge(other);
		else
			ctx.recycleVrblStatelist(other);
	}

	void mergeBranches(Condition condition, Condition middle)
	{
		// Merge matching outcomes of the two arms of a boolean conditional.
		merge(condition.other);
		swap();
		merge(middle.other);
		swap();
	}

	private void merge(VrblStateList state)
	{
		ctx.setVrblStateCombined(mthdContext.vars, mthdContext.checkInitVars, state);
		ctx.recycleVrblStatelist(state);
	}
}
