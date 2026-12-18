/*
 * Copyright (C) 2026 Konloch
 *
 * This file is part of the Jaxon project.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package sjc.frontend.sjava;

import sjc.compbase.*;
import sjc.debug.CodePrinter;

/**
 * The declaration fixes the native width. Only the consumer sees the substituted type.
 *
 * @author Konloch
 * @date 12/17/2026
 */
class ExRead extends ExCheckType
{
	private final Expr value;
	private final TypeRef storage;

	ExRead(Expr value, TypeRef storage)
	{
		super(value.fileID, value.line, value.col);

		this.value = value;
		this.storage = storage;
		getTypeOf(value);
	}

	static boolean required(TypeRef storage, TypeRef result, TypeRef preferredType, Context ctx)
	{
		if (storage == null || storage.param == null || Generics.erasedSame(storage, result))
			return false;

		if (preferredType != null && preferredType.arrDim == 0 && preferredType.baseType == T_QID &&
				preferredType.qid.unitDest == ctx.langRoot && !storage.isIntfType() && !result.isIntfType())
			return false;

		return true;
	}

	boolean prepare(Unit unitContext, Context ctx)
	{
		return prepareObjectConversion(storage, this, unitContext, ctx);
	}

	static Expr asObject(Expr value, Context ctx)
	{
		Expr member = value.getRightMostExpr();
		TypeRef storage = null;

		if (member instanceof ExCall && ((ExCall) member).dest != null)
			storage = ((ExCall) member).dest.retType;
		else if (member instanceof ExVar && member.getDestVar() != null)
			storage = member.getDestVar().type;

		if (storage == null || storage.param == null || Generics.erasedSame(storage, value))
			return value;

		ExRead raw = new ExRead(value, storage);
		raw.getTypeOf(ctx.objectType);
		return raw;
	}

	@Override
	public void printExpression(CodePrinter codePrnt)
	{
		value.printExpression(codePrnt);
	}

	@Override
	public void genOutputVal(int reg, Context ctx)
	{
		if (checkMode == 0 && !storage.isIntfType())
		{
			value.genOutputRaw(reg, ctx);
			return;
		}

		int restore = ctx.arch.prepareFreeReg(0, 0, reg, storage.getRegType(ctx));
		int raw = ctx.arch.allocReg();
		value.genOutputRaw(raw, ctx);

		if (checkMode == 0)
			ctx.arch.genDup(reg, raw, StdTypes.T_PTR);
		else
			genIsType(reg, raw, true, ctx);

		ctx.arch.deallocRestoreReg(raw, reg, restore);
	}
}
