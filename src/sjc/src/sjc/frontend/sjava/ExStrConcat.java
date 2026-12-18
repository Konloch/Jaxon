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
class ExStrConcat extends ExDeRef
{
	private ExStrConcat(Expr builder, String method, Expr value, Token pos)
	{
		super(pos.fileID, pos.line, pos.col);

		ExCall call = new ExCall(fileID, line, col);
		call.id = method;

		if (value != null)
			call.par = new FilledParam(value, value.fileID, value.line, value.col);

		le = builder;
		ri = call;
	}

	protected static boolean isString(Expr expr, Context ctx)
	{
		return expr.baseType == T_QID && expr.arrDim == 0 && expr.qid.unitDest == ctx.langString;
	}

	protected static Expr create(Expr previous, Expr left, Expr right, Token pos, Context ctx)
	{
		Expr builder;
		if (previous instanceof ExStrConcat)
			builder = new ResolvedOperand(((ExStrConcat) previous).le, null);
		else
		{
			ExNew instance = new ExNew(pos.fileID, pos.line, pos.col);
			instance.obj = new TypeRef(pos.fileID, pos.line, pos.col);
			instance.obj.baseType = T_QID;
			instance.obj.qid = new QualID(StringList.buildStringList("java.lang.StringBuilder"), QualID.Q_UNIT, pos.fileID, pos.line, pos.col);

			builder = left == null ? instance : append(instance, left, pos, ctx);
		}

		builder = append(builder, right, pos, ctx);
		return new ExStrConcat(builder, "toString", null, pos);
	}

	private static Expr append(Expr builder, Expr value, Token pos, Context ctx)
	{
		Expr argument;
		if (value.baseType == T_NULL && value.isConstZero())
			argument = new ExStr("null", value.fileID, value.line, value.col);
		else
		{
			TypeRef type = null;
			if (value.arrDim == 0 && (value.baseType == T_BYTE || value.baseType == T_SHRT))
				type = ctx.intType;
			else if ((value.baseType == T_QID || value.arrDim > 0 || value.isNullType()) && !isString(value, ctx))
				type = ctx.objectType;

			argument = new ResolvedOperand(value, type);
		}

		return new ExStrConcat(builder, "append", argument, pos);
	}

	@Override
	public boolean resolve(Unit unitContext, Mthd mthdContext, int resolveFlags, TypeRef preferredType, Context ctx)
	{
		if (!super.resolve(unitContext, mthdContext, resolveFlags, preferredType, ctx))
			return false;

		ExCall call = (ExCall) ri;
		if ((call.dest.modifier & Modifier.M_STAT) != 0)
		{
			printPos(ctx, "string concatenation requires an instance method");
			return false;
		}

		if (call.par == null && !isString(this, ctx))
		{
			printPos(ctx, "StringBuilder.toString() must return java.lang.String");
			return false;
		}

		return true;
	}

	// Operands have already been resolved when the binary operator selects concatenation.
	private static class ResolvedOperand extends ExEnc
	{
		private ResolvedOperand(Expr value, TypeRef type)
		{
			super(value.fileID, value.line, value.col);

			ex = value;
			convertTo = type;
		}

		@Override
		public boolean resolve(Unit unitContext, Mthd mthdContext, int resolveFlags, TypeRef preferredType, Context ctx)
		{
			if (convertTo != null && ex.isNullType())
				ex = ExEnc.adapt(ex, convertTo, unitContext, ctx);
			else if (convertTo == ctx.objectType)
				ex = ExRead.asObject(ex, ctx);

			if (convertTo == null || convertTo.baseType != T_QID || ex.isIntfType())
				return implConvResolve(unitContext, ctx);

			if (ex.isStructType() || ex.compareType(convertTo, true, ctx) == C_NP)
			{
				printPos(ctx, "string concatenation requires an object reference");
				return false;
			}

			getTypeOf(convertTo);
			convertTo = null;
			return true;
		}
	}
}
