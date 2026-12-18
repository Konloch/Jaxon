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
class Boxing
{
	static TypeRef boxed(TypeRef value, Context ctx)
	{
		if (value.arrDim != 0)
			return null;

		Unit unit;

		switch (value.baseType)
		{
			case StdTypes.T_BYTE:
				unit = ctx.defUnits.searchUnit("Byte");
				break;
			case StdTypes.T_SHRT:
				unit = ctx.defUnits.searchUnit("Short");
				break;
			case StdTypes.T_CHAR:
				unit = ctx.defUnits.searchUnit("Character");
				break;
			case StdTypes.T_INT:
				unit = ctx.defUnits.searchUnit("Integer");
				break;
			case StdTypes.T_LONG:
				unit = ctx.defUnits.searchUnit("Long");
				break;
			case StdTypes.T_FLT:
				unit = ctx.defUnits.searchUnit("Float");
				break;
			case StdTypes.T_DBL:
				unit = ctx.defUnits.searchUnit("Double");
				break;
			case StdTypes.T_BOOL:
				unit = ctx.defUnits.searchUnit("Boolean");
				break;
			default:
				return null;
		}

		return unit == null ? null : Generics.self(unit, ctx);
	}

	static int primitive(TypeRef value, Context ctx)
	{
		if (value.baseType != StdTypes.T_QID || value.arrDim != 0)
			return 0;

		Unit unit = value.qid.unitDest;

		if (unit.pack.packDest != ctx.defUnits || unit.outerUnit != null)
			return 0;

		if (unit.name.equals("Byte"))
			return StdTypes.T_BYTE;

		if (unit.name.equals("Short"))
			return StdTypes.T_SHRT;

		if (unit.name.equals("Character"))
			return StdTypes.T_CHAR;

		if (unit.name.equals("Integer"))
			return StdTypes.T_INT;

		if (unit.name.equals("Long"))
			return StdTypes.T_LONG;

		if (unit.name.equals("Float"))
			return StdTypes.T_FLT;

		if (unit.name.equals("Double"))
			return StdTypes.T_DBL;

		if (unit.name.equals("Boolean"))
			return StdTypes.T_BOOL;

		return 0;
	}

	static boolean compatible(TypeRef value, TypeRef target, Context ctx)
	{
		if (target.arrDim != 0 || value.arrDim != 0)
			return false;

		if (target.baseType == StdTypes.T_QID && value.baseType > 0)
		{
			TypeRef type = boxed(value, ctx);
			return type != null && Generics.assignable(target, type, ctx);
		}

		if (target.baseType <= 0 || value.baseType != StdTypes.T_QID)
			return false;

		int type = primitive(value, ctx);

		if (type == 0)
			return false;

		if (type == target.baseType)
			return true;

		if (type == StdTypes.T_BOOL || target.baseType == StdTypes.T_BOOL)
			return false;

		return type == StdTypes.T_BYTE && target.baseType == StdTypes.T_SHRT ||
				target.baseType >= StdTypes.T_INT && target.baseType <= StdTypes.T_DBL && type < target.baseType;
	}

	static Expr cast(Expr value, TypeRef target, Unit unitContext, Mthd mthdContext, Context ctx)
	{
		if (compatible(value, target, ctx))
			return convert(value, target, unitContext, mthdContext, ctx);

		if (value.baseType != StdTypes.T_QID || value.arrDim != 0 || target.baseType <= 0 || target.arrDim != 0)
			return value;

		// A cast from Object checks the exact wrapper before unboxing.
		TypeRef wrapper = boxed(target, ctx);

		if (wrapper == null || value.param == null && !Generics.assignable(value, wrapper, ctx))
			return value;

		for (TypeParameter param = value.param; param != null; param = param.bound.param)
		{
			for (int i = param.bound.param == null ? 0 : 1; i < param.boundCount(); i++)
			{
				if (!Generics.assignable(param.getBound(i), wrapper, ctx))
					return value;
			}
		}

		value = ExEnc.getConvertedResolvedExpr(value, wrapper, unitContext, ctx);
		return value == null ? null : unbox(value, unitContext, mthdContext, ctx);
	}

	static Expr arrayIndex(Expr value, Unit unitContext, Mthd mthdContext, Context ctx)
	{
		value = convert(value, ctx.intType, unitContext, mthdContext, ctx);

		if (value == null || value.isIntType() || value.getBaseTypeConvertionType(ctx.intType, false) == null)
			return value;

		return ExEnc.getConvertedResolvedExpr(value, ctx.intType, unitContext, ctx);
	}

	static TypeRef primitiveType(Expr value, int primitive)
	{
		TypeRef type = new TypeRef(value.fileID, value.line, value.col);
		type.baseType = primitive;
		return type;
	}

	static Expr convert(Expr value, TypeRef target, Unit unitContext, Mthd mthdContext, Context ctx)
	{
		int narrow = primitive(target, ctx);

		// Assignment permits narrowing an integral constant before boxing.
		if (value.baseType > 0 && value.baseType != narrow && narrow >= StdTypes.T_BYTE && narrow <= StdTypes.T_CHAR)
		{
			TypeRef type = primitiveType(value, narrow);

			if (value.calcConstantType(ctx) != StdTypes.T_INT || !ExEnc.canAssignPrimitive(value, type, ctx))
				return value;

			value = ExEnc.getConvertedResolvedExpr(value, type, unitContext, ctx);

			if (value == null)
				return null;
		}

		if (!compatible(value, target, ctx))
			return value;

		if (target.baseType != StdTypes.T_QID)
		{
			Expr result = unbox(value, unitContext, mthdContext, ctx);

			if (result == null || result.baseType == target.baseType)
				return result;

			return ExEnc.getConvertedResolvedExpr(result, target, unitContext, ctx);
		}

		Unit unit = boxed(value, ctx).qid.unitDest;

		// Require the primitive overload. Falling back to valueOf(Object) would box the same argument again.
		for (Mthd method = unit.mthds; method != null; method = method.nextMthd)
		{
			if (method.name.equals("valueOf") && (method.modifier & Modifier.M_STAT) != 0 && method.parCnt == 1 &&
					method.param.type.arrDim == 0 && method.param.type.baseType == value.baseType &&
					method.retType.baseType == StdTypes.T_QID && method.retType.arrDim == 0 && method.retType.qid.unitDest == unit)
			{
				ExCall call = new ExCall(value.fileID, value.line, value.col);
				call.id = method.name;
				call.forwardTarget = method;
				return invoke(unit, call, value, unitContext, mthdContext, ctx);
			}
		}

		value.printPos(ctx, "missing valueOf method in ");
		ctx.out.print(unit.name);
		return null;
	}

	static Expr unbox(Expr value, Unit unitContext, Mthd mthdContext, Context ctx)
	{
		if ((mthdContext.marker & Marks.K_EXPC) != 0)
			return value;

		int type = primitive(value, ctx);

		if (type == 0)
			return value;

		ExCall call = new ExCall(value.fileID, value.line, value.col);

		if (type == StdTypes.T_BYTE)
			call.id = "byteValue";
		else if (type == StdTypes.T_SHRT)
			call.id = "shortValue";
		else if (type == StdTypes.T_INT)
			call.id = "intValue";
		else if (type == StdTypes.T_LONG)
			call.id = "longValue";
		else if (type == StdTypes.T_FLT)
			call.id = "floatValue";
		else if (type == StdTypes.T_DBL)
			call.id = "doubleValue";
		else if (type == StdTypes.T_CHAR)
			call.id = "charValue";
		else
			call.id = "booleanValue";

		// The standard library checks the wrapper before a native dereference.
		Unit helper = ctx.runtimeNull ? null : ctx.rte.searchUnit("Unboxing");
		Expr result;

		if (helper == null)
			result = invoke(value, call, unitContext, mthdContext, ctx);
		else
			result = invoke(helper, call, value, unitContext, mthdContext, ctx);

		if (result == null)
			return null;

		if (helper == null && (call.dest.modifier & Modifier.M_STAT) != 0 || result.baseType != type || result.arrDim != 0)
		{
			value.printPos(ctx, "invalid unboxing method ");
			ctx.out.print(call.id);
			return null;
		}

		return result;
	}

	static Expr condition(Expr value, Unit unitContext, Mthd mthdContext, int resolveFlags, Context ctx)
	{
		if (!value.resolve(unitContext, mthdContext, resolveFlags | Expr.RF_CHECKREAD, ctx.boolType, ctx))
			return null;

		return unbox(value, unitContext, mthdContext, ctx);
	}

	private static Expr invoke(Unit unit, ExCall call, Expr value, Unit unitContext, Mthd mthdContext, Context ctx)
	{
		ExVar owner = new ExVar(unit.name, value.fileID, value.line, value.col);
		owner.baseType = StdTypes.T_DESC;
		owner.qid = unit.getQIDTo();
		call.par = new FilledParam(new Operand(value), value.fileID, value.line, value.col);
		return invoke(owner, call, unitContext, mthdContext, ctx);
	}

	private static Expr invoke(Expr owner, ExCall call, Unit unitContext, Mthd mthdContext, Context ctx)
	{
		ExDeRef access = new ExDeRef(owner.fileID, owner.line, owner.col);
		access.le = new Operand(owner);
		access.ri = call;
		return access.resolve(unitContext, mthdContext, Expr.RF_CHECKREAD, null, ctx) ? access : null;
	}

	// The source expression was already resolved before overload selection.
	static class Operand extends ExEnc
	{
		Operand(Expr value)
		{
			super(value.fileID, value.line, value.col);

			ex = value;
			getTypeOf(value);
		}

		@Override
		public boolean resolve(Unit unitContext, Mthd mthdContext, int resolveFlags, TypeRef preferredType, Context ctx)
		{
			return true;
		}
	}
}
