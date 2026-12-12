package sjc.frontend.sjava;

import sjc.compbase.*;

class MethodBridge extends JMthd
{
	static void reset(JUnit unit)
	{
		Mthd last = null;
		for (Mthd method = unit.mthds; method != null; method = method.nextMthd)
		{
			if (method.bridgeTarget != null || method.declaration != null)
			{
				if (last == null)
					unit.mthds = method.nextMthd;
				else
					last.nextMthd = method.nextMthd;
			}
			else
			{
				method.sourceOverride = method.ovldMthd = null;
				last = method;
			}
		}

		if (unit instanceof Clss)
			((Clss) unit).implemented = null;
		else
			unit.indirMthdTableEntries = 0;
	}

	static boolean checkParents(TypeRef self, Context ctx)
	{
		for (QualIDList list = self.qid.unitDest.extsImplIDList; list != null; list = list.nextQualID)
		{
			QualID id = list.qid;
			TypeRef parent = id.parentType;

			if (parent == null)
			{
				parent = new TypeRef(id.fileID, id.line, id.col);
				parent.baseType = TypeRef.T_QID;
				parent.qid = id;
			}

			if (!checkPath(self, parent, id.unitDest, ctx))
				return false;
		}

		return true;
	}

	private static boolean checkPath(TypeRef self, TypeRef parent, Unit unit, Context ctx)
	{
		if (unit.typeParams != null)
		{
			TypeRef first = Generics.view(self, unit, ctx);
			TypeRef current = Generics.view(parent, unit, ctx);

			if (!Generics.same(first, current))
			{
				parent.printPos(ctx, "conflicting inherited types ");
				first.printType(ctx.out);
				ctx.out.print(" and ");
				current.printType(ctx.out);
				ctx.out.println();
				return false;
			}
		}

		for (QualIDList list = unit.extsImplIDList; list != null; list = list.nextQualID)
		{
			if (!checkPath(self, parent, list.qid.unitDest, ctx))
				return false;
		}

		return true;
	}

	private static boolean visible(Unit unit, Mthd method)
	{
		if (method.owner == unit)
			return true;

		if ((method.modifier & Modifier.M_PRIV) != 0)
			return false;

		return (method.modifier & Modifier.M_PACP) == 0 || method.owner.pack.packDest == unit.pack.packDest;
	}

	// Search by the signature seen in this unit. Keep erased clashes for diagnostics.
	static Mthd find(TypeRef self, Unit start, Mthd method, boolean parent, Context ctx)
	{
		Mthd conflict = null;
		for (Unit unit = start; unit != null; unit = unit.extsID == null ? null : unit.extsID.unitDest)
		{
			for (Mthd candidate = unit.mthds; candidate != null; candidate = candidate.nextMthd)
			{
				if (candidate.isConstructor || candidate.parCnt != method.parCnt || !candidate.name.equals(method.name))
					continue;

				if (!visible(self.qid.unitDest, candidate))
					continue;

				if (candidate.bridgeTarget == null && (parent ? matches(self, method, candidate, ctx) : matches(self, candidate, method, ctx)))
					return candidate;

				if (conflict == null && candidate.matches(method, ctx))
					conflict = candidate;
			}
		}

		return conflict;
	}

	private static TypeRef inherited(TypeRef self, Mthd method, Mthd parent, TypeRef type, Context ctx)
	{
		type = Generics.member(self, parent.sourceOwner(), type, ctx);

		if (parent.typeParams == null)
			return type;

		if (method.typeParams == null)
			return Generics.erase(type);

		return Generics.substitute(type, parent.typeParams, Generics.variables(method.typeParams), ctx);
	}

	private static boolean matches(TypeRef self, Mthd method, Mthd parent, Context ctx)
	{
		if (method.typeParams != null)
		{
			if (parent.typeParams == null || method.typeParams.length != parent.typeParams.length)
				return false;

			for (int i = 0; i < method.typeParams.length; i++)
			{
				TypeRef actual = Generics.member(self, method.sourceOwner(), method.typeParams[i].bound, ctx);
				TypeRef expected = inherited(self, method, parent, parent.typeParams[i].bound, ctx);

				if (!Generics.same(actual, expected))
					return false;
			}
		}

		Param required = parent.param;
		for (Param param = method.param; param != null; param = param.nextParam)
		{
			TypeRef actual = Generics.member(self, method.sourceOwner(), param.type, ctx);
			TypeRef expected = inherited(self, method, parent, required.type, ctx);

			if (!Generics.same(actual, expected) && (actual.args != null || actual.param != null || expected.args == null || !Generics.erasedSame(actual, expected)))
				return false;

			required = required.nextParam;
		}

		return true;
	}

	static boolean compatible(TypeRef self, Mthd method, Mthd parent, Context ctx)
	{
		if (method.bridgeTarget != null || parent.bridgeTarget != null || !matches(self, method, parent, ctx))
		{
			method.printPos(ctx, "erased method clash between ");
			method.printNamePar(ctx.out);
			ctx.out.print(" and ");
			parent.printNamePar(ctx.out);
			ctx.out.println();
			return false;
		}

		if ((parent.modifier & Modifier.M_FIN) != 0 || ((method.modifier ^ parent.modifier) & Modifier.M_STAT) != 0)
		{
			method.printPos(ctx, "invalid override of final or static method ");
			parent.printNamePar(ctx.out);
			ctx.out.println();
			return false;
		}

		TypeRef actual = Generics.member(self, method.sourceOwner(), method.retType, ctx);
		TypeRef expected = inherited(self, method, parent, parent.retType, ctx);

		if (!Generics.same(actual, expected) && !Generics.assignable(expected, actual, ctx))
		{
			method.printPos(ctx, "incompatible return type for ");
			method.printNamePar(ctx.out);
			ctx.out.print(", expected ");
			expected.printType(ctx.out);
			ctx.out.print(", found ");
			actual.printType(ctx.out);
			ctx.out.println();
			return false;
		}

		for (QualIDList list = method.throwsList; list != null; list = list.nextQualID)
		{
			Unit thrown = list.qid.unitDest;

			if (ctx.excChecked.isParent(thrown, ctx) && !parent.handlesThrowable(method, thrown, ctx))
				return false;
		}

		return true;
	}

	// A class result can share a wider pointer result slot. A different interface
	// map or a narrower result requires a conversion even for zero arguments.
	static Mthd entry(Clss unit, Mthd target, Mthd parent, Context ctx)
	{
		if (target.matches(parent, ctx))
		{
			TypeRef result = Generics.erase(target.retType);
			TypeRef required = Generics.erase(parent.retType);

			if (Generics.erasedSame(result, required) || !result.isIntfType() && !required.isIntfType() && Generics.assignable(required, result, ctx))
				return target;
		}

		for (Unit owner = unit; owner != null; owner = owner.extsID == null ? null : owner.extsID.unitDest)
		{
			for (Mthd method = owner.mthds; method != null; method = method.nextMthd)
			{
				if (method == target || method == parent || !method.matches(parent, ctx) || !visible(unit, method))
					continue;

				if (method.isOverloadedBy(target) || method.isOverloadedBy(parent))
					continue;

				Mthd forwarded = method.bridgeTarget;

				if (forwarded != null && (forwarded == target || forwarded.isOverloadedBy(target)))
				{
					if (Generics.erasedSame(method.retType, parent.retType) && forwarded.matches(target, ctx) && Generics.erasedSame(forwarded.retType, target.retType))
						return method;
				}
				else
				{
					target.printPos(ctx, "method conflicts with ");
					method.printNamePar(ctx.out);
					ctx.out.print(" after erasing ");
					parent.printNamePar(ctx.out);
					ctx.out.println();
					return null;
				}
			}
		}

		MethodBridge bridge = new MethodBridge(unit, target, parent);
		bridge.nextMthd = unit.mthds;
		unit.mthds = bridge;
		return bridge;
	}

	private MethodBridge(Clss unit, Mthd target, Mthd parent)
	{
		super(target.name, target.modifier & (Modifier.M_PUB | Modifier.M_PROT | Modifier.M_PACP), target.fileID, target.line, target.col);
		owner = unit;
		bridgeTarget = target;
		marker = Marks.K_NINL;
		parCnt = parent.parCnt;
		parSize = parent.parSize;
		throwsList = target.throwsList;
		retType = Generics.erase(parent.retType);
		block = new StBlock(null, null, fileID, line, col);
		stmtCnt = 1;

		ExCall call = new ExCall(fileID, line, col);
		call.id = name;
		call.forwardTarget = target;

		Param last = null, dest = target.param;
		FilledParam tail = null;
		for (Param source = parent.param; source != null; source = source.nextParam)
		{
			Param arg = new Param(fileID, line, col);
			arg.name = source.name;
			arg.type = Generics.erase(source.type);
			arg.modifier = Modifier.MF_ISWRITTEN;
			arg.location = Param.L_PARAM;
			arg.minSize = source.minSize;
			arg.relOff = source.relOff;

			if (last == null)
				param = arg;
			else
				last.nextParam = arg;

			last = arg;

			Expr value = new ExVar(arg.name, fileID, line, col);

			if (!Generics.erasedSame(arg.type, dest.type))
				value = new Conversion(value, Generics.erase(dest.type));

			FilledParam filled = new FilledParam(value, fileID, line, col);

			if (tail == null)
				call.par = filled;
			else
				tail.nextParam = filled;

			tail = filled;
			dest = dest.nextParam;
		}

		if (retType.baseType == TypeRef.T_VOID)
		{
			StExpr statement = new StExpr(fileID, line, col);
			statement.ex = call;
			block.stmts = statement;
		}
		else
		{
			StReturn ret = new StReturn(block, fileID, line, col);

			if (Generics.erasedSame(retType, target.retType))
				ret.retVal = call;
			else
				ret.retVal = new Conversion(call, retType);

			block.stmts = ret;
		}
	}

	// The target already resolved these names in its own package and imports.
	private static class Conversion extends ExEnc
	{
		Conversion(Expr value, TypeRef type)
		{
			super(value.fileID, value.line, value.col);
			ex = value;
			convertTo = type;
		}

		public boolean resolve(Unit unitContext, Mthd mthdContext, int resolveFlags, TypeRef preferredType, Context ctx)
		{
			return ex.resolve(unitContext, mthdContext, resolveFlags | RF_CHECKREAD, convertTo, ctx) && implConvResolve(unitContext, ctx);
		}
	}
}
