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
class ExNumericAssign extends Expr
{
	private final Expr target;

	ExNumericAssign(Expr left)
	{
		super(left.fileID, left.line, left.col);

		while (left instanceof ExEnc && ((ExEnc) left).convertTo == null)
			left = ((ExEnc) left).ex;

		target = left;
		getTypeOf(left);
	}

	@Override
	public boolean resolve(Unit unitContext, Mthd mthdContext, int resolveFlags, TypeRef preferredType, Context ctx)
	{
		return true;
	}

	@Override
	public void genOutputPrepareAssignTo(int destReg, int newValueReg, Expr newValue, Context ctx)
	{
		// The first argument reads the saved address before the right operand can reuse the slot.
		target.genOutputAddr(destReg, ctx);
		ctx.arch.genStoreVarVal(ctx.arch.regBase, null, -ctx.arch.getLocalSize(), destReg, StdTypes.T_PTR);
		newValue.genOutputVal(newValueReg, ctx);
	}

	@Override
	public void genOutputVal(int reg, Context ctx)
	{
		int restore = ctx.arch.prepareFreeReg(reg, 0, 0, StdTypes.T_PTR);
		int address = ctx.arch.allocReg();
		ctx.arch.genLoadVarVal(address, ctx.arch.regBase, null, -ctx.arch.getLocalSize(), StdTypes.T_PTR);
		ctx.arch.genLoadVarVal(reg, address, null, 0, baseType);
		ctx.arch.deallocRestoreReg(address, 0, restore);
	}
}
