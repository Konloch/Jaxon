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
class ExBoxAssign extends Expr
{
	private final ExBin operation;
	private final Expr target;
	private Expr value;
	private int address;

	ExBoxAssign(ExBin assignment)
	{
		super(assignment.fileID, assignment.line, assignment.col);

		Expr left = assignment.le;
		while (left instanceof ExEnc && ((ExEnc) left).convertTo == null)
			left = ((ExEnc) left).ex;

		target = left;
		AccVar field = target.getDestVar();
		getTypeOf(field == null ? target : field.type);

		int type = (assignment.op >>> 16) == Ops.S_ASNARI ? Ops.S_ARI : Ops.S_BSH;
		operation = new ExBin(type << 16 | (assignment.op & 0xFFFF), assignment.rank, fileID, line, col);
		operation.le = new Previous(target);
		operation.ri = assignment.ri;
	}

	@Override
	public boolean resolve(Unit unitContext, Mthd mthdContext, int resolveFlags, TypeRef preferredType, Context ctx)
	{
		if (ExRead.required(this, target, null, ctx))
		{
			ExRead read = new ExRead(operation.le, ctx.objectType);

			if (!read.prepare(unitContext, ctx))
				return false;

			operation.le = read;
		}

		int operator = operation.op & 0xFFFF;

		if (Boxing.primitive(target, ctx) == T_BOOL && operator != Ops.A_AND && operator != Ops.A_OR && operator != Ops.A_XOR)
		{
			printPos(ctx, "invalid compound assignment for Boolean");
			return false;
		}

		if ((operation.op >>> 16) == Ops.S_BSH)
		{
			Expr count = Boxing.unbox(operation.ri, unitContext, mthdContext, ctx);

			if (count == null)
				return false;

			if (count.baseType == T_LONG && count.arrDim == 0)
				count = ExEnc.getConvertedResolvedExpr(count, ctx.intType, unitContext, ctx);

			if (count == null)
				return false;

			operation.ri = count;
		}

		if (!operation.resolveOperands(unitContext, mthdContext, resolveFlags, ctx))
			return false;

		// The left operand is consumed before the right side can reuse the assignment slot.
		((JMthd) mthdContext).needsConcatSlot = true;
		return true;
	}

	Expr result(boolean unaryUpdate, Unit unitContext, Mthd mthdContext, Context ctx)
	{
		if (!unaryUpdate)
			return operation;

		int primitive = Boxing.primitive(target, ctx);
		Expr result = operation;

		if (primitive != operation.baseType)
			result = ExEnc.getConvertedResolvedExpr(operation, Boxing.primitiveType(target, primitive), unitContext, ctx);

		if (result == null || target.param == null)
			return result;

		// Box to the wrapper bound before restoring the variable's type for ++ and --.
		TypeRef wrapper = target.copy();
		wrapper.param = null;
		result = Boxing.convert(result, wrapper, unitContext, mthdContext, ctx);

		if (result != null)
			result.getTypeOf(target);

		return result;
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
		value = newValue;
		target.genOutputPrepareAssignTo(destReg, newValueReg, this, ctx);
	}

	@Override
	public void genOutputVal(int reg, Context ctx)
	{
		int restore = ctx.arch.prepareFreeReg(address, reg, 0, StdTypes.T_PTR);
		int old = ctx.arch.allocReg();

		if (target.isAddrOnStack())
			target.genOutputVal(old, ctx);
		else if (ctx.imgOut instanceof SharedLibrary && (target instanceof ExDeArray || libraryReference(target.getDestVar(), ctx)))
			genLibraryBorrow(old, address, ctx);
		else
			ctx.arch.genLoadVarVal(old, address, null, 0, StdTypes.T_PTR);

		ctx.arch.genStoreVarVal(ctx.arch.regBase, null, -ctx.arch.getLocalSize(), old, StdTypes.T_PTR);
		ctx.arch.deallocRestoreReg(old, 0, restore);

		value.genOutputVal(reg, ctx);
	}

	static void loadPrevious(int reg, Context ctx)
	{
		ctx.arch.genLoadVarVal(reg, ctx.arch.regBase, null, -ctx.arch.getLocalSize(), StdTypes.T_PTR);
	}

	private static class Previous extends Expr
	{
		Previous(Expr target)
		{
			super(target.fileID, target.line, target.col);

			getTypeOf(target);
		}

		@Override
		public boolean resolve(Unit unitContext, Mthd mthdContext, int resolveFlags, TypeRef preferredType, Context ctx)
		{
			return true;
		}

		@Override
		public void genOutputVal(int reg, Context ctx)
		{
			loadPrevious(reg, ctx);
		}
	}
}
