package sjc.frontend.sjava;

import sjc.compbase.*;
import sjc.frontend.ExVal;
import sjc.frontend.prepobj.ExObjInit;
import sjc.frontend.prepobj.ExObjInitField;

class EnumClass extends Clss
{
	int enumCount;
	private boolean methodsAdded;

	EnumClass(QualID pack, QualIDList impt, int mod, int mark, int fid, int il, int ic)
	{
		super(pack, impt, mod | Modifier.M_STAT | Modifier.M_FIN, mark, fid, il, ic);
		extsID = new QualID(StringList.buildStringList("java.lang.Enum"), QualID.Q_UNIT, fid, il, ic);
	}

	Vrbl constant(String id, int il, int ic)
	{
		int mod = Modifier.M_PUB | Modifier.M_STAT | Modifier.M_FIN | Modifier.MF_ISWRITTEN;
		Vrbl constant = new Vrbl(id, mod, fileID, il, ic);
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
			String id = method.name;
			Param param = method.param;

			if (param == null && (id.equals("name") || id.equals("ordinal") || id.equals("hashCode")) ||
					id.equals("equals") && param != null && param.nextParam == null && param.type.compareType(ctx.objectType, false, ctx) == TypeRef.C_EQ)
			{
				method.printPos(ctx, "can not override final enum method ");
				ctx.out.println(id);
				return false;
			}
		}

		return super.checkDeclarations(ctx);
	}

	// Supply the same base class to desktop and standalone runtimes.
	static class Base extends Clss
	{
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
