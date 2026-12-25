/*
 * Copyright (C) 2026 Konloch
 *
 * This file is part of the Jaxon project.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package sjc.frontend.sjava;

import sjc.compbase.*;
import sjc.output.SharedLibrary;

/**
 * @author Konloch
 * @date 12/17/2026
 */
class ExStrAssign extends Expr
{
	private final Expr target;
	private Expr concat;
	private int address;

	protected ExStrAssign(Expr left, Expr right, Token pos, Context ctx)
	{
		super(pos.fileID, pos.line, pos.col);

		getTypeOf(left);

		while (left instanceof ExEnc && ((ExEnc) left).convertTo == null)
			left = ((ExEnc) left).ex;

		target = left;
		concat = ExStrConcat.create(null, new SavedString(left, ctx), right, pos, ctx);
	}

	@Override
	public boolean resolve(Unit unitContext, Mthd mthdContext, int resolveFlags, TypeRef preferredType, Context ctx)
	{
		int match = target.compareType(ctx.stringType, true, ctx);
		if (target.arrDim != 0 || !target.isObjType() && !target.isIntfType() || (match != C_EQ && match != C_TT))
		{
			printPos(ctx, "cannot assign concatenated String to ");
			target.printType(ctx.out);
			return false;
		}

		if (!concat.resolve(unitContext, mthdContext, resolveFlags, null, ctx))
			return false;

		if (target.isIntfType() && (concat = ExEnc.adapt(concat, target, unitContext, ctx)) == null)
			return false;

		((JMthd) mthdContext).needsConcatSlot = true;
		return true;
	}

	@Override
	protected Expr storeTarget()
	{
		return target;
	}

	@Override
	public void genOutputPrepareAssignTo(int destReg, int newValueReg, Expr newValue, Context ctx)
	{
		address = destReg;
		target.genOutputPrepareAssignTo(destReg, newValueReg, this, ctx);
	}

	@Override
	public void genOutputVal(int reg, Context ctx)
	{
		if (target.isAddrOnStack())
		{
			target.genOutputVal(reg, ctx);
			ctx.arch.genStoreVarVal(ctx.arch.regBase, null, -ctx.arch.getLocalSize(), reg, StdTypes.T_PTR);
		}
		else
		{
			int restore = ctx.arch.prepareFreeReg(address, reg, 0, StdTypes.T_PTR);
			int old = ctx.arch.allocReg();

			if (ctx.imgOut instanceof SharedLibrary && (target instanceof ExDeArray || libraryReference(target.getDestVar(), ctx)))
				genLibraryBorrow(old, address, ctx);
			else
				ctx.arch.genLoadVarVal(old, address, null, 0, StdTypes.T_PTR);

			ctx.arch.genStoreVarVal(ctx.arch.regBase, null, -ctx.arch.getLocalSize(), old, StdTypes.T_PTR);
			ctx.arch.deallocRestoreReg(old, 0, restore);
		}

		concat.genOutputVal(reg, ctx);
	}

	// The first append consumes this snapshot before evaluating the right operand.
	private static class SavedString extends Expr
	{
		private SavedString(Expr target, Context ctx)
		{
			super(target.fileID, target.line, target.col);

			// The snapshot holds only the object pointer, without an interface map.
			AccVar field = target.getDestVar();

			if (target.isIntfType())
				getTypeOf(ctx.objectType);
			else
				getTypeOf(field != null && field.type.param != null ? Generics.erase(field.type) : target);
		}

		@Override
		public boolean resolve(Unit unitContext, Mthd mthdContext, int resolveFlags, TypeRef preferredType, Context ctx)
		{
			return true;
		}

		@Override
		public void genOutputVal(int reg, Context ctx)
		{
			ctx.arch.genLoadVarVal(reg, ctx.arch.regBase, null, -ctx.arch.getLocalSize(), StdTypes.T_PTR);
		}
	}
}
