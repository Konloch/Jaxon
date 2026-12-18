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
import sjc.frontend.prepobj.ExObjInit;
import sjc.frontend.prepobj.ExObjInitField;

/**
 * @author Konloch
 * @date 12/17/2026
 */
class EnumClass extends Clss
{
	int enumCount;
	private boolean methodsAdded;
	private boolean constructorsAdded;

	EnumClass(QualID pack, QualIDList impt, int mod, int mark, int fid, int il, int ic)
	{
		super(pack, impt, mod | Modifier.M_STAT | Modifier.M_FIN, mark, fid, il, ic);
		extsID = new QualID(StringList.buildStringList("java.lang.Enum"), QualID.Q_UNIT, fid, il, ic);
	}

	static class Constant extends Vrbl
	{
		FilledParam args;

		Constant(String id, int fid, int il, int ic)
		{
			super(id, Modifier.M_PUB | Modifier.M_STAT | Modifier.M_FIN | Modifier.MF_ISWRITTEN, fid, il, ic);
		}
	}

	Constant constant(String id, int il, int ic)
	{
		Constant constant = new Constant(id, fileID, il, ic);
		constant.owner = this;
		constant.type = new TypeRef(fileID, il, ic);
		constant.type.baseType = StdTypes.T_QID;
		constant.type.qid = getQIDTo();

		ExVal ordinal = new ExVal(fileID, il, ic);
		ordinal.baseType = StdTypes.T_INT;
		ordinal.intValue = enumCount++;

		ExObjInit init = new ExObjInit(constant.type, fileID, il, ic);
		init.vars = new ExObjInitField(fileID, il, ic);
		init.vars.name = "<name>";
		init.vars.init = new ExStr(id, fileID, il, ic);
		init.vars.next = new ExObjInitField(fileID, il, ic);
		init.vars.next.name = "<ordinal>";
		init.vars.next.init = ordinal;
		constant.init = init;

		return constant;
	}

	@Override
	public boolean validateModifierAfterImportResolve(Context ctx)
	{
		if (!methodsAdded)
		{
			EnumMethods.add(this, ctx);
			methodsAdded = true;
		}

		return super.validateModifierAfterImportResolve(ctx);
	}

	@Override
	protected boolean checkDeclarations(Context ctx)
	{
		for (Mthd method = mthds; method != null; method = method.nextMthd)
		{
			if (method.isConstructor)
				continue;

			String id = method.name;
			Param param = method.param;

			if (param == null && (id.equals("name") || id.equals("ordinal") || id.equals("hashCode") || id.equals("clone")) ||
					id.equals("equals") && param != null && param.nextParam == null && param.type.compareType(ctx.objectType, false, ctx) == TypeRef.C_EQ)
			{
				method.printPos(ctx, "can not override final enum method ");
				ctx.out.println(id);
				return false;
			}
		}

		if (!super.checkDeclarations(ctx))
			return false;

		if (!constructorsAdded)
		{
			if (!initConstants(ctx))
				return false;

			constructorsAdded = true;
		}

		return true;
	}

	// The image already contains each constant with its name and ordinal.
	// Publish each field only after its constructor returns.
	private boolean initConstants(Context ctx)
	{
		Stmt first = null, last = null;
		for (Vrbl var = vars; var instanceof Constant; var = var.nextVrbl)
		{
			Constant constant = (Constant) var;

			if (!explConstr)
			{
				if (constant.args != null)
				{
					constant.printPos(ctx, "implicit enum constructor must not have parameters");
					ctx.out.println();
					return false;
				}

				continue;
			}

			ExBin assign = new ExBin(Ops.S_ASN << 16, 1, fileID, constant.line, constant.col);
			assign.le = new StaticFieldInit(constant);
			assign.ri = new ConstantInit(constant);
			constant.location = Vrbl.L_CLSSREL;
			constant.init = null;

			StExpr statement = new StExpr(fileID, constant.line, constant.col);
			statement.ex = assign;

			if (last == null)
				first = statement;
			else
				last.nextStmt = statement;

			last = statement;
		}

		if (last != null)
		{
			JMthd method = staticInitializer(ctx);
			last.nextStmt = method.block.stmts;
			method.block.stmts = first;
			method.stmtCnt += enumCount;
		}

		return true;
	}

	private static class ConstantInit extends ExDeRef
	{
		ConstantInit(Constant constant)
		{
			super(constant.fileID, constant.line, constant.col);
			le = constant.init;
			ri = new ConstructorCall(constant);
		}

		@Override
		public boolean resolve(Unit unitContext, Mthd mthdContext, int resolveFlags, TypeRef preferredType, Context ctx)
		{
			if (!super.resolve(unitContext, mthdContext, resolveFlags, preferredType, ctx))
				return false;

			getTypeOf(le);
			return true;
		}

		@Override
		public void genOutputVal(int reg, Context ctx)
		{
			super.genOutputVal(0, ctx);
			le.genOutputVal(reg, ctx);
		}
	}

	private static class ConstructorCall extends ExCall
	{
		ConstructorCall(Constant constant)
		{
			super(constant.fileID, constant.line, constant.col);
			id = constant.owner.name;
			par = constant.args;
		}

		@Override
		public boolean mthdResolve(Unit inUnit, Mthd inMthd, Unit unitContext, Mthd mthdContext, int resolveFlags, boolean partOfSuper, Context ctx)
		{
			if (!resolveInMthd(id, true, inUnit, inMthd, unitContext, mthdContext, resolveFlags, false, ctx))
				return false;

			baseType = StdTypes.T_VOID;
			effectType = EF_NORM;
			mthdContext.modifier |= Modifier.M_HSCALL;
			return true;
		}
	}

	// Supply the same base class to desktop and standalone runtimes.
	static class Base extends Clss
	{
		private boolean ordinalAdded;

		Base(Context ctx)
		{
			super(ctx.defUnits.getQIDTo(), null, Modifier.M_PUB | Modifier.M_ABSTR | Modifier.M_STAT, 0, -1, 0, 0);
			name = "Enum";

			vars = field("<name>", StdTypes.T_QID);
			vars.type.qid = new QualID(StringList.buildStringList("java.lang.String"), QualID.Q_UNIT, fileID, line, col);
			vars.nextVrbl = field("<ordinal>", StdTypes.T_INT);

			accessor("name", vars, Modifier.M_FIN);
			accessor("ordinal", vars.nextVrbl, Modifier.M_FIN);
			accessor("toString", vars, 0);
		}

		@Override
		public boolean validateModifierAfterImportResolve(Context ctx)
		{
			if (!ordinalAdded && EnumMethods.canCheckNull(ctx))
			{
				EnumMethods.checkedOrdinal(this, ctx);
				ordinalAdded = true;
			}

			return super.validateModifierAfterImportResolve(ctx);
		}

		private Vrbl field(String id, int type)
		{
			Vrbl field = new Vrbl(id, Modifier.M_PRIV | Modifier.MF_ISWRITTEN, fileID, line, col);
			field.owner = this;
			field.type = new TypeRef(fileID, line, col);
			field.type.baseType = type;
			return field;
		}

		private void accessor(String id, Vrbl field, int mod)
		{
			JMthd method = new JMthd(id, Modifier.M_PUB | mod, fileID, line, col);
			method.retType = field.type.copy();
			method.block = new StBlock(null, null, fileID, line, col);
			method.stmtCnt = 1;

			StReturn ret = new StReturn(method.block, fileID, line, col);
			ret.retVal = new ExVar(field.name, fileID, line, col);
			method.block.stmts = ret;

			method.nextMthd = mthds;
			mthds = method;
		}
	}
}
