package sjc.frontend.sjava;

import sjc.compbase.*;
import sjc.frontend.ExVal;

class EnumMethods
{
	static void add(EnumClass unit, Context ctx)
	{
		values(unit);

		if (ctx.excThrowable != null && ctx.defUnits.searchUnit("NullPointerException") != null &&
				ctx.defUnits.searchUnit("IllegalArgumentException") != null)
			valueOf(unit);
	}

	private static JMthd method(EnumClass unit, String name)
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

	private static void valueOf(EnumClass unit)
	{
		JMthd method = method(unit, "valueOf");
		method.stmtCnt = unit.enumCount * 2 + 3;
		method.param = new Param(unit.fileID, unit.line, unit.col);
		method.param.name = "<name>";
		method.param.type = type(unit, "java.lang.String");
		method.param.modifier = Modifier.MF_ISWRITTEN;

		ExVal nil = new ExVal(unit.fileID, unit.line, unit.col);
		nil.baseType = StdTypes.T_NULL;
		ExBin compare = new ExBin(Ops.S_CMP << 16 | Ops.C_EQ, 8, unit.fileID, unit.line, unit.col);
		compare.le = new ExVar(method.param.name, unit.fileID, unit.line, unit.col);
		compare.ri = nil;

		StIf check = new StIf(unit.fileID, unit.line, unit.col);
		check.cond = compare;
		check.trStmt = exception(unit, "java.lang.NullPointerException", new ExStr("Name is null", unit.fileID, unit.line, unit.col));
		Stmt last = method.block.stmts = check;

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

		last.nextStmt = exception(unit, "java.lang.IllegalArgumentException", new ExVar(method.param.name, unit.fileID, unit.line, unit.col));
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
