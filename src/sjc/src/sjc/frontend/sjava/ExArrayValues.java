/*
 * Copyright (C) 2026 Konloch
 *
 * This file is part of the Jaxon project.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package sjc.frontend.sjava;

import sjc.compbase.*;
import sjc.frontend.ExVal;

/**
 * Allocate once and use ordinary array assignments for elements that need runtime evaluation.
 *
 * @author Konloch
 * @date 12/17/2026
 */
class ExArrayValues extends ExNew
{
	private final ArrayRef array;
	private final FilledParam values;

	static Expr create(ExArrayInit init, TypeRef type, boolean implicit, boolean shared)
	{
		if (type.baseType > 0 && type.arrDim == 1)
			return new Primitive(init, type, implicit, shared);

		if (shared && type.arrDim > 0 && isConstant(init, type.baseType, type.arrDim))
		{
			init.forcedType = type;
			return init;
		}

		return new ExArrayValues(init, type);
	}

	private static boolean isConstant(ExArrayInit init, int baseType, int dimensions)
	{
		for (FilledParam item = init.par; item != null; item = item.nextParam)
		{
			Expr value = item.expr;

			if (value.baseType == StdTypes.T_NULL)
				continue;

			if (dimensions > 1)
			{
				if (!(value instanceof ExArrayInit) || !isConstant((ExArrayInit) value, baseType, dimensions - 1))
					return false;
			}
			else if (baseType == StdTypes.T_QID)
			{
				if (!(value instanceof ExStr))
					return false;
			}
			else if (!(value instanceof ExVal) || value.baseType != baseType)
				return false;
		}

		return true;
	}

	ExArrayValues(ExArrayInit init, TypeRef type)
	{
		super(init.fileID, init.line, init.col);

		asArray = true;
		obj = type;
		array = new ArrayRef(init);
		values = init.par;

		ExVal length = new ExVal(fileID, line, col);
		length.baseType = StdTypes.T_INT;
		for (FilledParam item = values; item != null; item = item.nextParam)
			length.intValue++;

		par = new FilledParam(length, fileID, line, col);
	}

	@Override
	public boolean resolve(Unit unitContext, Mthd mthdContext, int resolveFlags, TypeRef preferredType, Context ctx)
	{
		if (obj.arrDim == 0)
		{
			printPos(ctx, "array initializer requires an array type");
			return false;
		}

		if (!super.resolve(unitContext, mthdContext, resolveFlags, preferredType, ctx))
			return false;

		array.getTypeOf(this);

		int index = 0;
		for (FilledParam item = values; item != null; item = item.nextParam)
		{
			Expr value = item.expr;

			if (value instanceof ExArrayInit)
			{
				TypeRef component = obj.copy();
				component.arrDim--;
				value = create((ExArrayInit) value, component, true, false);
			}

			ExVal number = new ExVal(value.fileID, value.line, value.col);
			number.baseType = StdTypes.T_INT;
			number.intValue = index++;

			ExDeArray element = new ExDeArray(value.fileID, value.line, value.col);
			element.le = array;
			element.ind = number;
			// The same list determines the allocation length and each initializer index.
			element.initializerElement = true;

			ExBin assign = new ExBin(Ops.S_ASN << 16, 1, value.fileID, value.line, value.col);
			assign.le = element;
			assign.ri = value;

			if (!assign.resolve(unitContext, mthdContext, resolveFlags, null, ctx))
				return false;

			item.expr = assign;
		}

		return true;
	}

	@Override
	public void genOutputVal(int reg, Context ctx)
	{
		int restore = ctx.arch.ensureFreeRegs(reg, 0, 0, 0);
		array.reg = reg;

		if (reg == 0)
		{
			ctx.arch.prepareFreeReg(0, 0, 0, StdTypes.T_PTR);
			array.reg = ctx.arch.allocReg();
		}

		super.genOutputVal(array.reg, ctx);

		for (FilledParam item = values; item != null; item = item.nextParam)
			item.expr.genOutput(ctx);

		ctx.arch.deallocRestoreReg(reg == 0 ? array.reg : 0, reg, restore);
	}

	private static class ArrayRef extends Expr
	{
		int reg;

		ArrayRef(Token pos)
		{
			super(pos.fileID, pos.line, pos.col);
		}

		@Override
		public boolean resolve(Unit unitContext, Mthd mthdContext, int resolveFlags, TypeRef preferredType, Context ctx)
		{
			return true;
		}

		@Override
		public void genOutputVal(int dst, Context ctx)
		{
			ctx.arch.genDup(dst, reg, StdTypes.T_PTR);
		}
	}

	static class Primitive extends ExArrayValues
	{
		final ExArrayInit init;
		private final boolean implicit;
		private final boolean shared;
		private boolean prepared, constant;
		private Expr copy;

		Primitive(ExArrayInit init, TypeRef type, boolean implicit, boolean shared)
		{
			super(init, type);
			this.init = init;
			this.implicit = implicit;
			this.shared = shared;
		}

		boolean prepare(Unit unitContext, Mthd mthdContext, int resolveFlags, Context ctx)
		{
			if (prepared)
				return true;

			TypeRef element = obj.copy();
			element.arrDim = 0;
			constant = true;

			for (FilledParam item = init.par; item != null; item = item.nextParam)
			{
				Expr value = item.expr;

				if (!value.resolve(unitContext, mthdContext, resolveFlags | RF_CHECKREAD, value instanceof ExVal ? null : element, ctx))
					return false;

				if (value.baseType != element.baseType || value.arrDim != 0)
				{
					if (Boxing.compatible(value, element, ctx) && (mthdContext.marker & Marks.K_EXPC) == 0)
						value = Boxing.convert(value, element, unitContext, mthdContext, ctx);
					else if ((mthdContext.marker & Marks.K_EXPC) == 0 && ExEnc.canAssignPrimitive(value, element, ctx))
						value = ExEnc.getConvertedResolvedExpr(value, element, unitContext, ctx);
					else
					{
						value.printPos(ctx, "incompatible primitive array element");
						return false;
					}

					if (value == null)
						return false;
				}

				if (value instanceof ExVal)
					continue;

				int kind = value.calcConstantType(ctx);
				if (kind == 0)
				{
					item.expr = new ResolvedValue(value);
					constant = false;
				}
				else
				{
					ExVal literal = new ExVal(value.fileID, value.line, value.col);
					literal.baseType = element.baseType;

					if (kind == T_INT)
						literal.intValue = value.getConstIntValue(ctx);
					else
						literal.longValue = value.getConstLongValue(ctx);

					item.expr = literal;
				}
			}

			init.forcedType = obj;
			prepared = true;
			return true;
		}

		ExArrayInit image()
		{
			return constant ? init : null;
		}

		private boolean hasArrayDeepCopy(Context ctx)
		{
			for (Mthd method = ctx.rteDynamicRuntime.mthds; method != null; method = method.nextMthd)
				if (method.name != null && method.name.equals("arrayDeepCopy"))
					return true;

			return false;
		}

		@Override
		public boolean resolve(Unit unitContext, Mthd mthdContext, int resolveFlags, TypeRef preferredType, Context ctx)
		{
			if (!prepare(unitContext, mthdContext, resolveFlags, ctx))
				return false;

			if (!constant || !shared && (ctx.imgOut instanceof sjc.output.SharedLibrary || !hasArrayDeepCopy(ctx)))
				return super.resolve(unitContext, mthdContext, resolveFlags, preferredType, ctx);

			if (shared)
				copy = init;
			else
				copy = new ExArrayCopy(init, obj, implicit);

			if (!copy.resolve(unitContext, mthdContext, resolveFlags, preferredType, ctx))
				return false;

			getTypeOf(copy);
			return true;
		}

		@Override
		public void genOutputVal(int reg, Context ctx)
		{
			if (copy == null)
				super.genOutputVal(reg, ctx);
			else
				copy.genOutputVal(reg, ctx);
		}

		@Override
		public boolean isCompInitConstObject(Context ctx)
		{
			return copy == init;
		}

		@Override
		public ExConstInitObj getConstInitObj(Context ctx)
		{
			return copy == init ? init : null;
		}
	}

	private static class ResolvedValue extends ExEnc
	{
		ResolvedValue(Expr value)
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
