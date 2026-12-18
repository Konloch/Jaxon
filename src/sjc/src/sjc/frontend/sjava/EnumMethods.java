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
 * @author Konloch
 * @date 12/17/2026
 */
class EnumMethods
{
	static void add(EnumClass unit, Context ctx)
	{
		values(unit);

		if (ctx.defUnits.searchUnit("Comparable") != null)
			compareTo(unit, ctx);

		if (canCheckNull(ctx) && ctx.defUnits.searchUnit("IllegalArgumentException") != null)
			valueOf(unit, ctx);
	}

	static boolean canCheckNull(Context ctx)
	{
		return ctx.excThrowable != null && ctx.defUnits.searchUnit("NullPointerException") != null;
	}

	private static JMthd method(Unit unit, String name)
	{
		JMthd method = new JMthd(name, Modifier.M_PUB | Modifier.M_STAT, unit.fileID, unit.line, unit.col);
		method.retType = new TypeRef(unit.fileID, unit.line, unit.col);
		method.retType.baseType = StdTypes.T_QID;
		method.retType.qid = unit.getQIDTo();
		method.block = new StBlock(null, null, unit.fileID, unit.line, unit.col);
		method.nextMthd = unit.mthds;
		unit.mthds = method;
		return method;
	}

	private static void values(EnumClass unit)
	{
		JMthd method = method(unit, "values");
		method.retType.arrDim = 1;
		method.stmtCnt = unit.enumCount + 2;

		ExNew array = new ExNew(unit.fileID, unit.line, unit.col);
		array.asArray = true;
		array.obj = method.retType.copy();
		array.par = new FilledParam(number(unit, unit.enumCount), unit.fileID, unit.line, unit.col);

		Vrbl result = new Vrbl("<values>", 0, unit.fileID, unit.line, unit.col);
		result.type = method.retType.copy();
		result.init = array;
		Stmt last = method.block.stmts = new StVrbl(result, false);

		Vrbl constant = unit.vars;
		for (int i = 0; i < unit.enumCount; i++)
		{
			ExDeArray element = new ExDeArray(constant.fileID, constant.line, constant.col);
			element.le = new ExVar(result.name, constant.fileID, constant.line, constant.col);
			element.ind = number(constant, i);

			ExBin assign = new ExBin(Ops.S_ASN << 16, 1, constant.fileID, constant.line, constant.col);
			assign.le = element;
			assign.ri = new ExVar(constant.name, constant.fileID, constant.line, constant.col);

			StExpr store = new StExpr(constant.fileID, constant.line, constant.col);
			store.ex = assign;
			last = last.nextStmt = store;
			constant = constant.nextVrbl;
		}

		StReturn ret = new StReturn(method.block, unit.fileID, unit.line, unit.col);
		ret.retVal = new ExVar(result.name, unit.fileID, unit.line, unit.col);
		last.nextStmt = ret;
	}

	// Check the argument before loading its instance context for ordinal().
	static void checkedOrdinal(Unit unit, Context ctx)
	{
		JMthd method = method(unit, "<checkedOrdinal>");
		method.retType = ctx.intType.copy();
		method.stmtCnt = 3;
		method.param = new Param(unit.fileID, unit.line, unit.col);
		method.param.name = "<value>";
		method.param.type = Generics.self(unit, ctx);
		method.param.modifier = Modifier.MF_ISWRITTEN;

		StReturn ret = new StReturn(method.block, unit.fileID, unit.line, unit.col);
		ret.retVal = ordinal(new ExVar(method.param.name, unit.fileID, unit.line, unit.col), null);
		method.block.stmts = nullCheck(unit, method.param.name, "Enum value is null");
		method.block.stmts.nextStmt = ret;
	}

	static ExDeRef ordinal(Expr value, Unit helper)
	{
		ExCall call = new ExCall(value.fileID, value.line, value.col);
		ExDeRef ordinal = new ExDeRef(value.fileID, value.line, value.col);
		ordinal.ri = call;

		if (helper == null)
		{
			call.id = "ordinal";
			ordinal.le = value;
		}
		else
		{
			ExVar owner = new ExVar(helper.name, value.fileID, value.line, value.col);
			owner.baseType = StdTypes.T_DESC;
			owner.qid = helper.getQIDTo();
			ordinal.le = new Resolved(owner);
			call.id = "<checkedOrdinal>";
			call.par = new FilledParam(value, value.fileID, value.line, value.col);
		}

		return ordinal;
	}

	static class Resolved extends ExEnc
	{
		Resolved(Expr value)
		{
			super(value.fileID, value.line, value.col);

			ex = value;
		}

		@Override
		public boolean resolve(Unit unitContext, Mthd mthdContext, int resolveFlags, TypeRef preferredType, Context ctx)
		{
			return implConvResolve(unitContext, ctx);
		}
	}

	private static void compareTo(EnumClass unit, Context ctx)
	{
		TypeRef self = Generics.self(unit, ctx);
		TypeRef parent = type(unit, "java.lang.Comparable");
		parent.args = new TypeRef[1];
		parent.args[0] = self;
		parent.qid.parentType = parent;

		QualIDList list = new QualIDList();
		list.qid = parent.qid;
		list.nextQualID = unit.extsImplIDList;
		unit.extsImplIDList = list;

		JMthd method = new JMthd("compareTo", Modifier.M_PUB | Modifier.M_FIN, unit.fileID, unit.line, unit.col);
		method.retType = ctx.intType.copy();
		method.param = new Param(unit.fileID, unit.line, unit.col);
		method.param.name = "<other>";
		method.param.type = self;
		method.param.modifier = Modifier.MF_ISWRITTEN;
		method.block = new StBlock(null, null, unit.fileID, unit.line, unit.col);
		method.stmtCnt = 1;

		ExCall ordinal = new ExCall(unit.fileID, unit.line, unit.col);
		ordinal.id = "ordinal";
		ExVar other = new ExVar(method.param.name, unit.fileID, unit.line, unit.col);

		ExBin difference = new ExBin(Ops.S_ARI << 16 | Ops.A_MINUS, 11, unit.fileID, unit.line, unit.col);
		difference.le = ordinal;
		difference.ri = ordinal(other, canCheckNull(ctx) ? ctx.defUnits.searchUnit("Enum") : null);

		StReturn ret = new StReturn(method.block, unit.fileID, unit.line, unit.col);
		ret.retVal = difference;
		method.block.stmts = ret;
		method.nextMthd = unit.mthds;
		unit.mthds = method;
	}

	static StIf nullCheck(Token pos, String name, String message)
	{
		ExVal nil = new ExVal(pos.fileID, pos.line, pos.col);
		nil.baseType = StdTypes.T_NULL;

		ExBin compare = new ExBin(Ops.S_CMP << 16 | Ops.C_EQ, 8, pos.fileID, pos.line, pos.col);
		compare.le = new ExVar(name, pos.fileID, pos.line, pos.col);
		compare.ri = nil;

		StIf check = new StIf(pos.fileID, pos.line, pos.col);
		check.cond = compare;
		check.trStmt = exception(pos, "java.lang.NullPointerException", new ExStr(message, pos.fileID, pos.line, pos.col));
		return check;
	}

	private static void valueOf(EnumClass unit, Context ctx)
	{
		JMthd method = method(unit, "valueOf");
		method.stmtCnt = unit.enumCount * 2 + 3;
		method.param = new Param(unit.fileID, unit.line, unit.col);
		method.param.name = "<name>";
		method.param.type = type(unit, "java.lang.String");
		method.param.modifier = Modifier.MF_ISWRITTEN;

		Stmt last = method.block.stmts = nullCheck(unit, method.param.name, "Name is null");

		Vrbl constant = unit.vars;
		for (int i = 0; i < unit.enumCount; i++)
		{
			ExCall equals = new ExCall(constant.fileID, constant.line, constant.col);
			equals.id = "equals";
			ExStr name = new ExStr(constant.name, constant.fileID, constant.line, constant.col);
			equals.par = new FilledParam(name, constant.fileID, constant.line, constant.col);

			ExDeRef call = new ExDeRef(constant.fileID, constant.line, constant.col);
			call.le = new ExVar(method.param.name, constant.fileID, constant.line, constant.col);
			call.ri = equals;

			StReturn ret = new StReturn(method.block, constant.fileID, constant.line, constant.col);
			ret.retVal = new ExVar(constant.name, constant.fileID, constant.line, constant.col);

			StIf match = new StIf(constant.fileID, constant.line, constant.col);
			match.cond = call;
			match.trStmt = ret;
			last = last.nextStmt = match;
			constant = constant.nextVrbl;
		}

		Expr message = new ExVar(method.param.name, unit.fileID, unit.line, unit.col);

		if (ctx.defUnits.searchUnit("StringBuilder") != null)
		{
			String name = unit.name;
			for (Unit outer = unit.outerUnit; outer != null; outer = outer.outerUnit)
				name = outer.name + "." + name;

			for (Pack pack = unit.pack.packDest; pack != null && pack.name != null; pack = pack.outer)
				name = pack.name + "." + name;

			ExBin concat = new ExBin(Ops.S_ARI << 16 | Ops.A_PLUS, 11, unit.fileID, unit.line, unit.col);
			concat.le = new ExStr("No enum constant " + name + ".", unit.fileID, unit.line, unit.col);
			concat.ri = message;
			message = concat;
		}

		last.nextStmt = exception(unit, "java.lang.IllegalArgumentException", message);
	}

	private static ExVal number(Token pos, int value)
	{
		ExVal number = new ExVal(pos.fileID, pos.line, pos.col);
		number.baseType = StdTypes.T_INT;
		number.intValue = value;
		return number;
	}

	private static TypeRef type(Token pos, String name)
	{
		TypeRef type = new TypeRef(pos.fileID, pos.line, pos.col);
		type.baseType = StdTypes.T_QID;
		type.qid = new QualID(StringList.buildStringList(name), QualID.Q_UNIT, pos.fileID, pos.line, pos.col);
		return type;
	}

	private static StThrow exception(Token pos, String type, Expr message)
	{
		ExNew instance = new ExNew(pos.fileID, pos.line, pos.col);
		instance.obj = type(pos, type);
		instance.par = new FilledParam(message, pos.fileID, pos.line, pos.col);

		StThrow statement = new StThrow(pos.fileID, pos.line, pos.col);
		statement.throwVal = instance;
		return statement;
	}
}
