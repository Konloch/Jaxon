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
				method.extraOverrides = method.extraSlots = null;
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

	private static boolean isCandidate(Unit unit, Mthd method, Mthd parent)
	{
		return !parent.isConstructor && parent.parCnt == method.parCnt && parent.name.equals(method.name) && visible(unit, parent);
	}

	// Search by the signature seen in this unit. Keep erased clashes for diagnostics.
	static Mthd find(TypeRef self, Unit start, Mthd method, boolean parent, Context ctx)
	{
		Mthd conflict = null;
		for (Unit unit = start; unit != null; unit = unit.extsID == null ? null : unit.extsID.unitDest)
		{
			for (Mthd candidate = unit.mthds; candidate != null; candidate = candidate.nextMthd)
			{
				if (!isCandidate(self.qid.unitDest, method, candidate))
					continue;

				if (candidate.bridgeTarget == null && (parent ? Generics.subsignature(self, method, self, candidate, ctx) : Generics.subsignature(self, candidate, self, method, ctx)))
					return candidate;

				if (conflict == null && candidate.matches(method, ctx))
					conflict = candidate;
			}
		}

		return conflict;
	}

	// A package method can have an implementation that is invisible to the concrete class.
	static Mthd findOverride(Unit unit, Mthd parent)
	{
		for (; unit != null && unit != parent.owner; unit = unit.extsID == null ? null : unit.extsID.unitDest)
		{
			for (Mthd method = unit.mthds; method != null; method = method.nextMthd)
				if (method.bridgeTarget == null && parent.isOverloadedBy(method))
					return method;
		}

		return null;
	}

	// A method can also override a package method that the nearest parent could not see.
	static boolean checkOverrides(TypeRef self, Mthd method, Mthd parent, Context ctx)
	{
		if (!compatible(self, method, parent, ctx) || !checkVisibility(method, parent, ctx))
			return false;

		for (Unit unit = parent.owner; unit != null; unit = unit.extsID == null ? null : unit.extsID.unitDest)
		{
			for (Mthd ancestor = unit.mthds; ancestor != null; ancestor = ancestor.nextMthd)
			{
				if (ancestor == parent || ancestor.bridgeTarget != null || !isCandidate(self.qid.unitDest, method, ancestor))
					continue;

				if (!Generics.subsignature(self, method, self, ancestor, ctx))
					continue;

				if (!checkSignature(self, method, ancestor, ctx) || !checkVisibility(method, ancestor, ctx))
					return false;

				if ((method.modifier & Modifier.M_STAT) == 0 && !ancestor.isOverloadedBy(parent) && !ancestor.isOverloadedBy(method))
					method.extraOverrides = new Mthd.Overload(ancestor, method.extraOverrides);
			}
		}

		return true;
	}

	private static boolean isInherited(Unit unit, Mthd parent)
	{
		if ((parent.modifier & Modifier.M_PACP) == 0)
			return true;

		for (Unit owner = unit; owner != parent.owner; owner = owner.extsID.unitDest)
			if (owner.pack.packDest != parent.owner.pack.packDest)
				return false;

		return true;
	}

	private static boolean sameDescriptor(Mthd method, Mthd parent, Context ctx)
	{
		return method.matches(parent, ctx) && Generics.erasedSame(method.retType, parent.retType);
	}

	static boolean bindOverrides(Clss unit, Mthd method, Mthd parent, Context ctx)
	{
		// Returning to the original package restores visibility without generating a bridge.
		boolean inherited = isInherited(unit, parent);

		if (!inherited && !sameDescriptor(method, parent, ctx))
			method.sourceOverride = parent;
		else if (!bind(unit, method, parent, ctx))
			return false;

		for (Mthd.Overload item = method.extraOverrides; item != null; item = item.next)
		{
			if (!sameDescriptor(method, item.method, ctx) && !(inherited && sameDescriptor(parent, item.method, ctx)))
				continue;

			if (!bind(unit, method, item.method, ctx))
				return false;
		}

		return true;
	}

	private static boolean bind(Clss unit, Mthd method, Mthd parent, Context ctx)
	{
		Mthd entry = entry(unit, method, parent, ctx);

		if (entry == null)
			return false;

		if (entry != method && method.sourceOverride == null && method.ovldMthd == null)
			method.sourceOverride = parent;

		if (entry.ovldMthd == null)
		{
			entry.ovldMthd = parent;
			entry.extraSlots = parent.extraSlots;
		}
		else
			entry.extraSlots = new Mthd.Overload(parent, entry.extraSlots);

		parent.modifier |= Modifier.M_OVERLD | Modifier.M_NDDESC;
		parent.addCall(entry);
		return true;
	}

	private static boolean checkVisibility(Mthd method, Mthd parent, Context ctx)
	{
		int mask = Modifier.M_PUB | Modifier.M_PROT | Modifier.M_PACP | Modifier.M_PRIV;

		if ((method.modifier & mask) > (parent.modifier & mask))
		{
			method.printPos(ctx, "method ");
			ctx.out.print(method.name);
			ctx.out.print(" may not reduce visibility level in class ");
			ctx.out.println(method.owner.name);
			return false;
		}

		return true;
	}

	static boolean narrowerReturn(TypeRef self, Mthd method, Mthd parent, Context ctx)
	{
		TypeRef actual = Generics.member(self, method.sourceOwner(), method.retType, ctx);
		TypeRef expected = Generics.inherited(self, method, parent, parent.retType, ctx);

		if (actual.args != null && expected.args == null && Generics.erasedSame(actual, expected))
			return true;

		return !Generics.assignable(actual, expected, ctx) && Generics.assignable(expected, actual, ctx);
	}

	static boolean compatible(TypeRef self, Mthd method, Mthd parent, Context ctx)
	{
		if (method.bridgeTarget != null || parent.bridgeTarget != null || !Generics.subsignature(self, method, self, parent, ctx))
		{
			method.printPos(ctx, "erased method clash between ");
			method.printNamePar(ctx.out);
			ctx.out.print(" and ");
			parent.printNamePar(ctx.out);
			ctx.out.println();
			return false;
		}

		return checkSignature(self, method, parent, ctx);
	}

	private static boolean checkSignature(TypeRef self, Mthd method, Mthd parent, Context ctx)
	{
		if ((parent.modifier & Modifier.M_FIN) != 0 || ((method.modifier ^ parent.modifier) & Modifier.M_STAT) != 0)
		{
			method.printPos(ctx, "invalid override of final or static method ");
			parent.printNamePar(ctx.out);
			ctx.out.println();
			return false;
		}

		TypeRef actual = Generics.member(self, method.sourceOwner(), method.retType, ctx);
		TypeRef expected = Generics.inherited(self, method, parent, parent.retType, ctx);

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
			if (!parent.handlesThrowable(method, list.qid.unitDest, ctx))
				return false;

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
