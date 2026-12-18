/*
 * Copyright (C) 2026 Konloch
 *
 * This file is part of the Jaxon project.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package sjc.compbase;

import sjc.osio.TextPrinter;

/**
 * @author Konloch
 * @date 12/17/2026
 */
public class Generics
{
	// Signature bounds can mention a class whose implements list is still unresolved.
	static class Bounds
	{
		TypeRef type;
		TypeParameter param;
		Bounds next;

		void add(TypeRef type, TypeParameter param)
		{
			Bounds entry = new Bounds();
			entry.type = type;
			entry.param = param;
			entry.next = next;
			next = entry;
		}

		boolean check(Context ctx)
		{
			for (Bounds entry = next; entry != null; entry = entry.next)
			{
				TypeRef type = entry.type;
				boolean valid = entry.param != null ? checkIntersection(entry.param, ctx) :
						checkBounds(type.qid.unitDest.typeParams, type.args, type, true, ctx);

				if (!valid)
				{
					ctx.out.println();
					return false;
				}
			}

			return true;
		}
	}

	public static boolean resolveDeclaration(Unit unit, Context ctx)
	{
		if (unit.typeParams != null)
		{
			if (ctx.excThrowable != null && ctx.excThrowable.isParent(unit, ctx))
			{
				unit.typeParams[0].printPos(ctx, "a throwable class cannot declare type parameters");
				return false;
			}

			if ((unit.modifier & (Modifier.M_STRUCT | Modifier.MM_FLASH)) != 0)
			{
				unit.typeParams[0].printPos(ctx, "STRUCT and FLASH classes cannot declare type parameters");
				return false;
			}

			if (!resolveParams(unit.typeParams, unit, null, ctx))
				return false;
		}

		if (unit.extsID != null && unit.extsID.parentType != null && !unit.extsID.parentType.resolveType(unit, ctx))
			return false;

		for (QualIDList list = unit.extsImplIDList; list != null; list = list.nextQualID)
		{
			if (list.qid.parentType != null && !list.qid.parentType.resolveType(unit, ctx))
				return false;
		}

		return true;
	}

	public static boolean resolveParams(TypeParameter[] params, Unit unit, Mthd mthd, Context ctx)
	{
		for (int i = 0; i < params.length; i++)
		{
			TypeParameter param = params[i];
			param.unit = unit;
			param.mthd = mthd;
			param.index = i;

			for (int j = 0; j < i; j++)
			{
				if (param.name.equals(params[j].name))
				{
					param.printPos(ctx, "duplicate type parameter ");
					ctx.out.print(param.name);
					return false;
				}
			}

			if (param.bound == null)
				param.bound = ctx.objectType;
			else if (param.bound.arrDim != 0 || param.bound.baseType != TypeRef.T_QID)
			{
				param.bound.printPos(ctx, "type parameter bound must be a class, interface or type variable");
				return false;
			}
		}

		// Resolve erasures before nested arguments, e.g. T extends Ordered<T>.
		for (int i = 0; i < params.length; i++)
		{
			if (!resolveBound(params[i], ctx))
				return false;
		}

		for (int i = 0; i < params.length; i++)
		{
			TypeParameter param = params[i];
			TypeRef bound = param.bound;
			if (bound != ctx.objectType && (!bound.resolveType(unit, mthd, ctx) || !reference(bound, true, ctx)))
				return false;

			if (param.additional == null)
				continue;

			if (bound.param != null)
			{
				bound.printPos(ctx, "a type variable cannot be followed by additional bounds");
				return false;
			}

			for (int j = 0; j < param.additional.length; j++)
			{
				TypeRef type = param.additional[j];
				if (!type.resolveType(unit, mthd, ctx) || !reference(type, true, ctx))
					return false;

				if (type.param != null || type.arrDim != 0 || !type.isIntfType())
				{
					type.printPos(ctx, "additional type parameter bound must be an interface");
					return false;
				}
			}

			if (ctx.bounds != null)
				ctx.bounds.add(null, param);
			else if (!checkIntersection(param, ctx))
				return false;
		}

		return true;
	}

	private static boolean checkIntersection(TypeParameter param, Context ctx)
	{
		for (int i = 1; i < param.boundCount(); i++)
		{
			TypeRef type = param.getBound(i);
			for (int j = 0; j < i; j++)
			{
				TypeRef other = param.getBound(j);

				if (type.qid.unitDest == other.qid.unitDest || !compatibleParents(type, other, type.qid.unitDest, ctx))
				{
					type.printPos(ctx, "repeated or incompatible type parameter bound ");
					type.printType(ctx.out);
					return false;
				}

				if (!compatibleMethods(param, type, other, ctx))
					return false;
			}
		}

		return true;
	}

	private static boolean inheritedMethod(Unit unit, Mthd method)
	{
		if (method.isConstructor || method.bridgeTarget != null || (method.modifier & (Modifier.M_PRIV | Modifier.M_STAT)) != 0)
			return false;

		return (method.modifier & Modifier.M_PACP) == 0 || method.owner.pack.packDest == unit.pack.packDest;
	}

	// Interfaces already include copies of their inherited methods.
	private static boolean compatibleMethods(TypeParameter param, TypeRef type, TypeRef other, Context ctx)
	{
		for (Mthd method = type.qid.unitDest.mthds; method != null; method = method.nextMthd)
		{
			if (!inheritedMethod(param.unit, method))
				continue;

			for (Unit owner = other.qid.unitDest; owner != null; owner = owner.extsID == null ? null : owner.extsID.unitDest)
			{
				for (Mthd candidate = owner.mthds; candidate != null; candidate = candidate.nextMthd)
				{
					if (candidate.parCnt != method.parCnt || !candidate.name.equals(method.name) || !inheritedMethod(param.unit, candidate))
						continue;

					if (overridden(other.qid.unitDest, owner, candidate) || compatibleMethod(param, type, method, other, candidate, ctx))
						continue;

					type.printPos(ctx, "incompatible inherited methods ");
					method.printNamePar(ctx.out);
					ctx.out.print(" and ");
					candidate.printNamePar(ctx.out);
					return false;
				}
			}
		}

		return true;
	}

	private static boolean overridden(Unit unit, Unit owner, Mthd candidate)
	{
		for (; unit != owner; unit = unit.extsID.unitDest)
		{
			for (Mthd method = unit.mthds; method != null; method = method.nextMthd)
			{
				if (method.bridgeTarget == null && candidate.isOverloadedBy(method))
					return true;
			}
		}

		return false;
	}

	private static boolean compatibleMethod(TypeParameter parameter, TypeRef type, Mthd method, TypeRef other, Mthd candidate, Context ctx)
	{
		if (!other.isIntfType() && (candidate.modifier & Modifier.M_ABSTR) == 0 && subsignature(other, candidate, type, method, ctx))
		{
			TypeRef actual = member(other, candidate.sourceOwner(), candidate.retType, ctx);
			TypeRef expected = inherited(type, candidate, method, method.retType, ctx);
			return (candidate.modifier & Modifier.M_PUB) != 0 && assignable(expected, actual, ctx);
		}

		if (subsignature(type, method, other, candidate, ctx))
			return compatibleReturns(parameter, type, method, other, candidate, ctx);

		if (subsignature(other, candidate, type, method, ctx))
			return compatibleReturns(parameter, other, candidate, type, method, ctx);

		if (method.matches(candidate, ctx))
			return false;

		Param required = candidate.param;
		for (Param param = method.param; param != null; param = param.nextParam)
		{
			TypeRef first = member(type, method.sourceOwner(), param.type, ctx);
			TypeRef second = member(other, candidate.sourceOwner(), required.type, ctx);

			if (!erasedSame(first, second))
				return true;

			required = required.nextParam;
		}

		return false;
	}

	private static boolean compatibleReturns(TypeParameter param, TypeRef type, Mthd method, TypeRef other, Mthd candidate, Context ctx)
	{
		TypeRef first = member(type, method.sourceOwner(), method.retType, ctx);
		TypeRef second = inherited(other, method, candidate, candidate.retType, ctx);

		if (assignable(first, second, ctx) || assignable(second, first, ctx))
			return true;

		// A third bound can supply a return type that satisfies both declarations.
		for (int i = 0; i < param.boundCount(); i++)
		{
			TypeRef bound = param.getBound(i);

			if (bound == type || bound == other)
				continue;

			for (Mthd match = bound.qid.unitDest.mthds; match != null; match = match.nextMthd)
			{
				if (!match.name.equals(method.name) || !inheritedMethod(param.unit, match))
					continue;

				if (!subsignature(bound, match, type, method, ctx) || !subsignature(bound, match, other, candidate, ctx))
					continue;

				TypeRef result = member(bound, match.sourceOwner(), match.retType, ctx);

				if (assignable(inherited(type, match, method, method.retType, ctx), result, ctx) &&
						assignable(inherited(other, match, candidate, candidate.retType, ctx), result, ctx))
					return true;
			}
		}

		return false;
	}

	private static boolean resolveBound(TypeParameter param, Context ctx)
	{
		if (param.resolving)
		{
			param.printPos(ctx, "cyclic type parameter bound for ");
			ctx.out.print(param.name);
			return false;
		}

		param.resolving = true;
		boolean valid = param.bound.resolveName(param.unit, param.mthd, ctx);
		param.resolving = false;
		return valid;
	}

	public static TypeParameter find(String name, Unit unit, Mthd mthd)
	{
		if (mthd != null && mthd.typeParams != null)
		{
			for (int i = 0; i < mthd.typeParams.length; i++)
			{
				if (name.equals(mthd.typeParams[i].name))
					return mthd.typeParams[i];
			}
		}

		for (; unit != null; unit = unit.outerUnit)
		{
			if (unit.typeParams == null)
				continue;

			for (int i = 0; i < unit.typeParams.length; i++)
			{
				if (name.equals(unit.typeParams[i].name))
					return unit.typeParams[i];
			}
		}

		return null;
	}

	static boolean bind(TypeRef type, Unit unit, Mthd mthd, Context ctx)
	{
		TypeParameter param = type.param;
		if (type.args != null)
		{
			type.printPos(ctx, "type parameter cannot take type arguments");
			return false;
		}

		if (param.mthd == null)
		{
			boolean stat = mthd != null && (mthd.modifier & Modifier.M_STAT) != 0;
			for (; unit != null && unit != param.unit; unit = unit.outerUnit)
				stat |= (unit.modifier & (Modifier.M_STAT | Modifier.M_INDIR)) != 0;

			if (stat)
			{
				type.printPos(ctx, "cannot use type parameter ");
				ctx.out.print(param.name);
				ctx.out.print(" in a static context");
				return false;
			}
		}

		if (!resolveBound(param, ctx))
			return false;

		type.qid = param.bound.qid;
		return true;
	}

	static TypeRef qualifier(QualID id, Unit unit, Context ctx)
	{
		if (id.name == null || id.name.next == null)
			return null;

		StringList prefix = null, last = null;
		for (StringList name = id.name; name.next != null; name = name.next)
		{
			last = new StringList(last, name.str);
			if (prefix == null)
				prefix = last;
		}

		Unit dest = unit.searchUnitInView(prefix, false);
		if (dest == null)
			dest = ctx.defUnits.searchUnit(prefix);
		if (dest == null)
			dest = ctx.root.searchUnit(prefix);

		if (dest == null)
			return null;

		TypeRef type = new TypeRef(id.fileID, id.line, id.col);
		type.baseType = TypeRef.T_QID;
		type.qid = new QualID(prefix, QualID.Q_UNIT, id.fileID, id.line, id.col);
		type.qid.unitDest = dest;
		return type;
	}

	static Unit memberUnit(Unit unit, String name)
	{
		for (; unit != null; unit = unit.extsID == null ? null : unit.extsID.unitDest)
		{
			for (Unit member = unit.innerUnits; member != null; member = member.nextUnit)
			{
				if (member.name.equals(name))
					return member;
			}
		}

		return null;
	}

	public static boolean genericOwner(Unit member)
	{
		Unit owner = member.outerUnit;
		return owner != null && (member.modifier & Modifier.M_STAT) == 0 && (owner.typeParams != null || genericOwner(owner));
	}

	static TypeRef ownerType(Unit owner, TypeRef receiver, Unit unit, Mthd mthd, Context ctx)
	{
		if (receiver == null)
		{
			boolean stat = mthd != null && (mthd.modifier & Modifier.M_STAT) != 0;
			for (; unit != null; unit = unit.outerUnit)
			{
				if (owner.isParent(unit, ctx))
				{
					if (stat && owner == unit)
						return null;

					receiver = self(unit, ctx);
					break;
				}

				stat |= (unit.modifier & (Modifier.M_STAT | Modifier.M_INDIR)) != 0;
			}
		}

		TypeRef projected = view(receiver, owner, ctx);

		if (projected == null || projected.args == null && projected.enclosing == null)
			return null;

		return projected.copy();
	}

	static boolean resolveArguments(TypeRef type, Unit unit, Mthd mthd, Context ctx)
	{
		Unit dest = type.qid.unitDest;
		int count = dest.typeParams == null ? 0 : dest.typeParams.length;

		if (count == 0 || type.args.length != 0 && type.args.length != count)
		{
			type.printPos(ctx, dest.name);
			ctx.out.print(" requires ");
			ctx.out.print(count);
			ctx.out.print(" type arguments, found ");
			ctx.out.print(type.args.length);
			return false;
		}

		if (type.enclosing == null && genericOwner(dest))
		{
			type.printPos(ctx, "cannot supply type arguments to a member of a raw type");
			return false;
		}

		if (type.args.length == 0)
			return true;

		for (int i = 0; i < type.args.length; i++)
		{
			TypeRef arg = type.args[i];
			if (!arg.resolveType(unit, mthd, ctx) || !reference(arg, true, ctx))
				return false;
		}

		if (ctx.bounds == null)
			return checkBounds(dest.typeParams, type.args, type, true, ctx);

		ctx.bounds.add(type, null);
		return true;
	}

	public static boolean reference(TypeRef type, boolean report, Context ctx)
	{
		if ((type.baseType == TypeRef.T_QID || type.arrDim > 0 && type.baseType != TypeRef.T_VOID) &&
				type.typeSpecial == TypeRef.S_NOSPECIAL && !type.isStructType() && !type.isFlashType())
			return true;

		if (report)
		{
			type.printPos(ctx, "type argument ");
			type.printType(ctx.out);
			ctx.out.print(" must be an ordinary reference type");
		}

		return false;
	}

	public static boolean checkBounds(TypeParameter[] params, TypeRef[] args, TypeRef receiver, boolean report, Context ctx)
	{
		if (params == null || args == null || args.length != params.length)
			return params == null && args == null;

		for (int i = 0; i < params.length; i++)
		{
			TypeRef arg = args[i];
			if (arg == null || !reference(arg, report, ctx))
				return false;

			TypeParameter param = params[i];
			if (arg.wildcard == TypeRef.WILDCARD)
				continue;

			TypeRef actual = plain(arg);
			for (int j = 0; j < param.boundCount(); j++)
			{
				TypeRef bound = param.getBound(j);
				if (bound == ctx.objectType)
					continue;

				if (receiver != null)
					bound = param.mthd == null ? substituteOwner(bound, receiver.enclosing, ctx) : member(receiver, param.unit, bound, ctx);

				bound = substitute(bound, params, args, ctx);

				if (assignable(bound, actual, ctx) || arg.wildcard == TypeRef.EXTENDS && intersects(bound, actual, ctx))
					continue;

				if (report)
				{
					arg.printPos(ctx, "type argument ");
					arg.printType(ctx.out);
					ctx.out.print(" does not satisfy ");
					ctx.out.print(param.name);
					ctx.out.print(" extends ");
					bound.printType(ctx.out);
				}

				return false;
			}
		}

		return true;
	}

	private static boolean intersects(TypeRef bound, TypeRef actual, Context ctx)
	{
		if (assignable(actual, bound, ctx))
			return true;

		if (bound.arrDim != 0 || actual.arrDim != 0 || !bound.isIntfType() && !actual.isIntfType())
			return false;

		if ((bound.qid.unitDest.modifier & Modifier.M_FIN) != 0 || (actual.qid.unitDest.modifier & Modifier.M_FIN) != 0)
			return false;

		return compatibleParents(bound, actual, bound.qid.unitDest, ctx);
	}

	// Equality also permits references that can denote a common subtype.
	public static boolean comparable(TypeRef a, TypeRef b, Context ctx)
	{
		if (a.baseType != TypeRef.T_QID || b.baseType != TypeRef.T_QID || a.arrDim != b.arrDim)
			return false;

		if (a.arrDim != 0)
		{
			a = a.copy();
			b = b.copy();
			a.arrDim = b.arrDim = 0;
		}

		Unit left = a.qid.unitDest, right = b.qid.unitDest;

		if (!left.isParent(right, ctx) && !right.isParent(left, ctx))
		{
			if (!a.isIntfType() && !b.isIntfType())
				return false;

			if ((left.modifier & Modifier.M_FIN) != 0 || (right.modifier & Modifier.M_FIN) != 0)
				return false;
		}

		return compatibleParents(a, b, left, ctx);
	}

	private static TypeRef comparisonBound(TypeRef type, TypeRef limit)
	{
		TypeRef result = bound(type, limit);
		while (result.param != null)
			result = bound(result, result.param.bound);

		if (result.args == null)
			return result;

		// Keep concrete arguments and stop at the erasure of nested variables for T extends Ordered<T>.
		TypeRef original = result;
		for (int i = 0; i < original.args.length; i++)
		{
			TypeRef arg = original.args[i];
			if (arg.param == null)
				continue;

			if (result == original)
			{
				result = original.copy();
				result.args = new TypeRef[original.args.length];
				for (int j = 0; j < original.args.length; j++)
					result.args[j] = original.args[j];
			}

			result.args[i] = erase(arg);
			result.args[i].wildcard = arg.wildcard == TypeRef.SUPER ? TypeRef.WILDCARD : TypeRef.EXTENDS;
		}

		return result;
	}

	private static boolean matchesBound(TypeRef type, TypeRef actual, Context ctx)
	{
		for (int i = 0; i < type.param.boundCount(); i++)
		{
			if (!assignable(comparisonBound(type, type.param.getBound(i)), actual, ctx))
				return false;
		}

		return true;
	}

	private static boolean overlappingArguments(TypeRef a, TypeRef b, Context ctx)
	{
		if (a.param != null && a.wildcard == 0 && a.param.lower == null && b.param == null && b.wildcard == 0)
			return matchesBound(a, b, ctx);

		if (b.param != null && b.wildcard == 0 && b.param.lower == null && a.param == null && a.wildcard == 0)
			return matchesBound(b, a, ctx);

		if (a.param != null && a.param.source != null)
			a = a.param.source;

		if (b.param != null && b.param.source != null)
			b = b.param.source;

		if (contains(a, b, ctx) || contains(b, a, ctx))
			return true;

		if (a.wildcard == 0 && b.wildcard == 0 && a.param == null && b.param == null)
			return false;

		TypeRef first = a.param == null ? upper(a, ctx) : erase(a);
		TypeRef second = b.param == null ? upper(b, ctx) : erase(b);

		if (a.wildcard == TypeRef.SUPER || b.wildcard == TypeRef.SUPER)
		{
			if (a.wildcard == TypeRef.SUPER && b.wildcard == TypeRef.SUPER)
				return true;

			return a.wildcard == TypeRef.SUPER ? assignable(second, plain(a), ctx) : assignable(first, plain(b), ctx);
		}

		if (a.wildcard == 0 && a.param == null)
			return assignable(second, a, ctx);

		if (b.wildcard == 0 && b.param == null)
			return assignable(first, b, ctx);

		return assignable(first, second, ctx) || intersects(first, second, ctx);
	}

	private static boolean compatibleParents(TypeRef bound, TypeRef actual, Unit unit, Context ctx)
	{
		if (unit.typeParams != null || genericOwner(unit))
		{
			TypeRef first = view(bound, unit, ctx), second = view(actual, unit, ctx);

			while (first != null && second != null)
			{
				if (first.args != null && second.args != null)
				{
					for (int i = 0; i < first.args.length; i++)
					{
						if (!overlappingArguments(first.args[i], second.args[i], ctx))
							return false;
					}
				}

				first = first.enclosing;
				second = second.enclosing;
			}
		}

		if (unit.extsID != null && !compatibleParents(bound, actual, unit.extsID.unitDest, ctx))
			return false;

		for (QualIDList list = unit.extsImplIDList; list != null; list = list.nextQualID)
		{
			if (!compatibleParents(bound, actual, list.qid.unitDest, ctx))
				return false;
		}

		return true;
	}

	public static TypeRef inherited(TypeRef self, Mthd method, Mthd parent, TypeRef type, Context ctx)
	{
		type = member(self, parent.sourceOwner(), type, ctx);

		if (parent.typeParams == null)
			return type;

		if (method.typeParams == null)
			return erase(type);

		return substitute(type, parent.typeParams, variables(method.typeParams), ctx);
	}

	public static boolean subsignature(TypeRef self, Mthd method, TypeRef receiver, Mthd parent, Context ctx)
	{
		if (method.parCnt != parent.parCnt)
			return false;

		if (method.typeParams != null)
		{
			if (parent.typeParams == null || method.typeParams.length != parent.typeParams.length)
				return false;

			for (int i = 0; i < method.typeParams.length; i++)
			{
				TypeParameter param = method.typeParams[i], required = parent.typeParams[i];

				if (param.boundCount() != required.boundCount())
					return false;

				for (int j = 0; j < param.boundCount(); j++)
				{
					TypeRef actual = member(self, method.sourceOwner(), param.getBound(j), ctx);
					TypeRef expected = inherited(receiver, method, parent, required.getBound(j), ctx);

					if (!same(actual, expected))
						return false;
				}
			}
		}

		boolean exact = method.typeParams != null || parent.typeParams == null;
		boolean erased = method.typeParams == null;

		Param required = parent.param;
		for (Param param = method.param; param != null; param = param.nextParam)
		{
			TypeRef actual = member(self, method.sourceOwner(), param.type, ctx);
			TypeRef expected = inherited(receiver, method, parent, required.type, ctx);

			exact = exact && same(actual, expected);
			erased = erased && same(actual, erase(expected));

			if (!exact && !erased)
				return false;

			required = required.nextParam;
		}

		return true;
	}

	public static boolean genericSignature(Mthd mthd)
	{
		if (mthd.typeParams != null || mthd.retType != null && (mthd.retType.param != null || mthd.retType.args != null || mthd.retType.enclosing != null))
			return true;

		for (Param par = mthd.param; par != null; par = par.nextParam)
		{
			if (par.type.param != null || par.type.args != null || par.type.enclosing != null)
				return true;
		}

		return false;
	}

	public static void printErased(Mthd mthd, TextPrinter out)
	{
		out.print(mthd.name);
		out.print('(');
		for (Param par = mthd.param; par != null; par = par.nextParam)
		{
			if (par != mthd.param)
				out.print(',');

			erase(par.type).printType(out);
		}
		out.print(')');
	}

	public static boolean reifiable(TypeRef type)
	{
		if (type.param != null || type.enclosing != null && !reifiable(type.enclosing))
			return false;

		if (type.args == null)
			return true;

		for (int i = 0; i < type.args.length; i++)
		{
			if (type.args[i].wildcard != TypeRef.WILDCARD)
				return false;
		}

		return type.args.length != 0;
	}

	public static boolean erasedSame(TypeRef a, TypeRef b)
	{
		if (a == b)
			return true;

		if (a == null || b == null || a.baseType != b.baseType || a.arrDim != b.arrDim)
			return false;

		return a.baseType != TypeRef.T_QID || a.qid.unitDest == b.qid.unitDest;
	}

	public static boolean same(TypeRef a, TypeRef b)
	{
		if (a == b)
			return true;

		if (!erasedSame(a, b) || a.param != b.param || a.wildcard != b.wildcard || a.typeSpecial != b.typeSpecial)
			return false;

		if (!same(a.enclosing, b.enclosing))
			return false;

		if (a.args == b.args)
			return true;

		if (a.args == null || b.args == null || a.args.length != b.args.length)
			return false;

		for (int i = 0; i < a.args.length; i++)
		{
			if (!same(a.args[i], b.args[i]))
				return false;
		}

		return true;
	}

	// Resolution already placed the erased class in qid. Never strip a shared type in place.
	public static TypeRef erase(TypeRef type)
	{
		if (type == null || type.args == null && type.param == null && type.wildcard == 0 && type.enclosing == null)
			return type;

		TypeRef erased = type.copy();
		erased.args = null;
		erased.enclosing = null;
		erased.param = null;
		erased.wildcard = 0;
		return erased;
	}

	public static TypeRef variable(TypeParameter param)
	{
		TypeRef type = new TypeRef(param.fileID, param.line, param.col);
		type.baseType = param.bound.baseType;
		type.qid = param.bound.qid;
		type.arrDim = param.bound.arrDim;
		type.param = param;
		return type;
	}

	public static TypeRef[] variables(TypeParameter[] params)
	{
		if (params == null)
			return null;

		TypeRef[] args = new TypeRef[params.length];
		for (int i = 0; i < args.length; i++)
			args[i] = variable(params[i]);

		return args;
	}

	public static TypeRef self(Unit unit, Context ctx)
	{
		TypeRef type = new TypeRef(unit.fileID, unit.line, unit.col);
		type.baseType = TypeRef.T_QID;
		type.qid = unit.getQIDTo();
		type.args = variables(unit.typeParams);

		if (genericOwner(unit))
			type.enclosing = self(unit.outerUnit, ctx);

		return type;
	}

	// Unchanged structure is shared. Only allocate along a substituted path.
	public static TypeRef substitute(TypeRef type, TypeParameter[] params, TypeRef[] args, Context ctx)
	{
		if (type == null || params == null || args == null)
			return type;

		if (type.param != null)
		{
			int index = type.param.index;
			if (index >= params.length || index >= args.length || params[index] != type.param || args[index] == null)
				return type;

			TypeRef actual = args[index];
			if (type.arrDim == 0 && type.wildcard == 0)
				return actual;

			TypeRef result = actual.copy();
			result.arrDim += type.arrDim;

			if (type.wildcard != 0)
				result.wildcard = type.wildcard;

			return result;
		}

		TypeRef result = type;
		TypeRef enclosing = substitute(type.enclosing, params, args, ctx);

		if (enclosing != type.enclosing)
		{
			result = type.copy();
			result.enclosing = enclosing;
		}

		if (type.args == null)
			return result;

		for (int i = 0; i < type.args.length; i++)
		{
			TypeRef actual = substitute(type.args[i], params, args, ctx);
			if (actual == type.args[i])
				continue;

			if (result.args == type.args)
			{
				if (result == type)
					result = type.copy();

				result.args = new TypeRef[type.args.length];
				for (int j = 0; j < type.args.length; j++)
					result.args[j] = type.args[j];
			}

			result.args[i] = actual;
		}

		return result;
	}

	private static TypeRef substituteOwner(TypeRef type, TypeRef receiver, Context ctx)
	{
		for (; receiver != null; receiver = receiver.enclosing)
			type = substitute(type, receiver.qid.unitDest.typeParams, receiver.args, ctx);

		return type;
	}

	private static TypeRef parent(TypeRef receiver, QualID edge, Unit owner, Context ctx)
	{
		if (edge == null || edge.unitDest == null || !owner.isParent(edge.unitDest, ctx))
			return null;

		Unit unit = receiver.qid.unitDest;
		TypeRef type = edge.parentType;

		if (type == null)
		{
			type = new TypeRef(edge.fileID, edge.line, edge.col);
			type.baseType = TypeRef.T_QID;
			type.qid = edge;
		}
		else if (unit.typeParams != null && receiver.args == null || genericOwner(unit) && receiver.enclosing == null)
			type = erase(type);
		else
			type = substituteOwner(type, receiver, ctx);

		return view(type, owner, ctx);
	}

	public static TypeRef view(TypeRef receiver, Unit owner, Context ctx)
	{
		if (receiver == null || receiver.qid == null || receiver.arrDim != 0)
			return null;

		while (receiver.param != null)
		{
			for (int i = 1; i < receiver.param.boundCount(); i++)
			{
				TypeRef type = receiver.param.getBound(i);
				if (owner.isParent(type.qid.unitDest, ctx))
					return view(type, owner, ctx);
			}

			receiver = receiver.param.bound;
		}

		Unit unit = receiver.qid.unitDest;
		if (unit == owner)
			return receiver;

		if (owner == ctx.langRoot)
			return ctx.objectType;

		// A wildcard may occur inside an invariant argument of the parent.
		receiver = capture(receiver, ctx);
		TypeRef type = parent(receiver, unit.extsID, owner, ctx);
		if (type != null)
			return type;

		for (QualIDList list = unit.extsImplIDList; list != null; list = list.nextQualID)
		{
			type = parent(receiver, list.qid, owner, ctx);
			if (type != null)
				return type;
		}

		return null;
	}

	public static TypeRef member(TypeRef receiver, Unit owner, TypeRef type, Context ctx)
	{
		if (type == null || owner.typeParams == null && !genericOwner(owner) || type.param == null && type.args == null && type.enclosing == null)
			return type;

		TypeRef projected = view(receiver, owner, ctx);
		if (projected == null)
			return type;

		if (projected.args == null && projected.enclosing == null)
			return erase(type);

		return substituteOwner(type, capture(projected, ctx), ctx);
	}

	private static TypeRef plain(TypeRef type)
	{
		if (type.wildcard == 0)
			return type;

		TypeRef result = type.copy();
		result.wildcard = 0;
		return result;
	}

	public static TypeRef bound(TypeRef type, TypeRef bound)
	{
		int extra = type.arrDim - type.param.bound.arrDim;
		if (extra == 0 || bound == null)
			return bound;

		TypeRef result = bound.copy();
		result.arrDim += extra;
		return result;
	}

	public static TypeRef upper(TypeRef type, Context ctx)
	{
		if (type.wildcard == TypeRef.WILDCARD || type.wildcard == TypeRef.SUPER)
			return ctx.objectType;

		if (type.param != null && type.param.wildcard != 0 && type.param.additional == null)
			return bound(type, type.param.bound);

		return plain(type);
	}

	public static TypeRef lower(TypeRef type)
	{
		if (type.wildcard == TypeRef.WILDCARD || type.wildcard == TypeRef.EXTENDS)
			return null;

		if (type.param != null && type.param.wildcard != 0)
			return bound(type, type.param.lower);

		return plain(type);
	}

	// Capture only the arguments of this receiver. Each use gets distinct variables.
	public static TypeRef capture(TypeRef type, Context ctx)
	{
		if (type == null)
			return null;

		TypeRef enclosing = capture(type.enclosing, ctx);

		if (enclosing != type.enclosing)
		{
			type = type.copy();
			type.enclosing = enclosing;
		}

		if (type.args == null)
			return type;

		TypeRef result = type;
		for (int i = 0; i < type.args.length; i++)
		{
			TypeRef arg = type.args[i];
			if (arg.wildcard == 0)
				continue;

			if (result == type)
			{
				result = type.copy();
				result.args = new TypeRef[type.args.length];
				for (int j = 0; j < type.args.length; j++)
					result.args[j] = type.args[j];
			}

			TypeParameter param = new TypeParameter(null, ctx.objectType, arg.fileID, arg.line, arg.col);
			param.source = arg;
			param.wildcard = arg.wildcard;
			param.lower = lower(arg);
			result.args[i] = variable(param);
		}

		if (result == type)
			return type;

		TypeParameter[] params = type.qid.unitDest.typeParams;
		for (int i = 0; i < type.args.length; i++)
		{
			TypeRef arg = type.args[i];
			if (arg.wildcard == 0)
				continue;

			TypeRef captured = result.args[i];
			TypeRef limit = substituteOwner(params[i].bound, result, ctx);
			TypeRef extra = null;

			if (arg.wildcard == TypeRef.EXTENDS)
			{
				TypeRef upper = plain(arg);

				if (assignable(limit, upper, ctx))
					limit = upper;
				else if (!assignable(upper, limit, ctx))
				{
					// Keep the class first so field lookup and the native receiver use its layout.
					if (upper.isIntfType())
						extra = upper;
					else
					{
						extra = limit;
						limit = upper;
					}
				}
			}

			if (extra != null || params[i].additional != null)
			{
				int count = params[i].boundCount() - 1;

				if (extra != null)
				{
					for (int j = 0; j < count; j++)
					{
						if (params[i].additional[j].qid.unitDest == extra.qid.unitDest)
						{
							extra = null;
							break;
						}
					}
				}

				captured.param.additional = new TypeRef[extra == null ? count : count + 1];
				for (int j = 0; j < count; j++)
					captured.param.additional[j] = substituteOwner(params[i].additional[j], result, ctx);

				if (extra != null)
					captured.param.additional[count] = extra;
			}

			captured.param.bound = limit;
			captured.baseType = limit.baseType;
			captured.qid = limit.qid;
			captured.arrDim = limit.arrDim;
		}

		return result;
	}

	private static boolean contains(TypeRef expected, TypeRef actual, Context ctx)
	{
		if (expected.wildcard == TypeRef.WILDCARD)
			return true;

		if (expected.wildcard == TypeRef.EXTENDS)
			return assignable(plain(expected), upper(actual, ctx), ctx);

		if (expected.wildcard == TypeRef.SUPER)
		{
			TypeRef lower = lower(actual);
			return lower != null && assignable(lower, plain(expected), ctx);
		}

		return same(expected, actual);
	}

	public static boolean assignable(TypeRef expected, TypeRef actual, Context ctx)
	{
		if (same(expected, actual))
			return true;

		if (expected == null || actual == null)
			return false;

		if (actual.isNullType())
			return expected.baseType == TypeRef.T_QID || expected.arrDim > 0;

		if (actual.typeSpecial != TypeRef.S_NOSPECIAL || expected.typeSpecial != TypeRef.S_NOSPECIAL ||
				actual.isStructType() || actual.isFlashType() || expected.isStructType() || expected.isFlashType())
			return false;

		if (expected.wildcard != 0)
			return contains(expected, actual, ctx);

		if (actual.param != null)
		{
			for (int i = 0; i < actual.param.boundCount(); i++)
			{
				if (assignable(expected, bound(actual, actual.param.getBound(i)), ctx))
					return true;
			}
		}

		if (expected.param != null)
			return expected.param.lower != null && assignable(bound(expected, expected.param.lower), actual, ctx);

		if (expected.arrDim != actual.arrDim)
			return expected.arrDim < actual.arrDim && expected.acceptsArray(ctx);

		if (expected.baseType != TypeRef.T_QID || actual.baseType != TypeRef.T_QID)
			return false;

		Unit owner = expected.qid.unitDest;
		if (owner == ctx.langRoot)
			return true;

		if (expected.args == null && expected.enclosing == null)
			return owner.isParent(actual.qid.unitDest, ctx);

		if (actual.arrDim != 0)
		{
			actual = actual.copy();
			actual.arrDim = 0;
		}

		TypeRef projected = view(actual, owner, ctx);
		if (projected == null)
			return false;

		if (expected.enclosing != null && projected.enclosing != null && !assignable(expected.enclosing, projected.enclosing, ctx))
			return false;

		if (projected.args == null || expected.args == null)
			return true;

		if (expected.args.length != projected.args.length)
			return false;

		for (int i = 0; i < expected.args.length; i++)
		{
			// The upper bound of ? and ? super T comes from the declaration.
			if (expected.args[i].wildcard == TypeRef.EXTENDS &&
					(projected.args[i].wildcard == TypeRef.WILDCARD || projected.args[i].wildcard == TypeRef.SUPER))
				projected = capture(projected, ctx);

			if (!contains(expected.args[i], projected.args[i], ctx))
				return false;
		}

		return true;
	}

	static int compare(TypeRef a, TypeRef b, boolean searchParent, Context ctx)
	{
		if (same(a, b))
			return TypeRef.C_EQ;

		if (!searchParent)
			return TypeRef.C_NP;

		boolean takeA = assignable(a, b, ctx);
		boolean takeB = assignable(b, a, ctx);

		if (takeA)
			return takeB ? TypeRef.C_EQ : TypeRef.C_TT;

		return takeB ? TypeRef.C_OT : TypeRef.C_NP;
	}
}
