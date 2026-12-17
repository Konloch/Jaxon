/*
 * Copyright (C) 2026 Konloch
 *
 * This file is part of Jaxon's fork of SJC
 * (Small Java Compiler).
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package sjc.compbase;

import sjc.backend.Instruction;

/**
 * Shares one method body across instantiations. Each concrete allocation gets
 * a type number, and only operations that depend on a parameter dispatch on it.
 *
 * @author Konloch
 * @since 12/12/2026
 */
public class Reified
{
	public Mthd checkMethod, errorMethod;
	public Check arrayStore;
	private Tag tags;
	private int count = StdTypes.MAXBASETYPE;
	private Site sites;
	private Match matches;
	private Validation pending;

	public static abstract class Validation
	{
		Validation next;

		public abstract boolean validate(Context ctx);
	}

	public void defer(Validation check)
	{
		check.next = pending;
		pending = check;
	}

	private static class Tag
	{
		TypeRef type, origin;
		Mthd method;
		int id, depth;
		Tag next;
	}

	private static class Match
	{
		TypeRef type;
		Object ids;
		Match next;
	}

	public static class Case
	{
		public TypeRef type, origin;
		public Expr expr;
		public Instruction label;
		public Case next;
		int receiver, id, depth;
		Match match;
	}

	public static class Site
	{
		public Case cases;
		TypeRef target;
		Unit owner;
		Mthd method, callee;
		Site next;
		int resolved;

		public boolean resolve(Case item, Context ctx)
		{
			return true;
		}

		// Restore spills before branching so every path has the same stack.
		public Instruction start(int receiver, int result, int src, Context ctx)
		{
			Instruction end = ctx.arch.getUnlinkedInstruction();
			for (Case item = cases; item != null; item = item.next)
			{
				int restore = ctx.arch.prepareFreeReg(receiver, src, result, StdTypes.T_INT);
				int reg = ctx.arch.allocReg();

				if (owner == ctx.rteSArray)
					ctx.arch.genLoadVarVal(reg, receiver, null, ctx.rteSArrayStd, StdTypes.T_INT);
				else if (method == null)
					ctx.arch.genLoadVarVal(reg, receiver, null, owner.genericOffset - 1, StdTypes.T_INT);
				else
					ctx.arch.genLoadVarVal(reg, ctx.arch.regBase, null, method.parSize - method.typeArgSize, StdTypes.T_INT);

				int condition = ctx.arch.genCompValToConstVal(reg, item.receiver, StdTypes.T_INT, Ops.C_EQ);
				ctx.arch.deallocRestoreReg(reg, result, restore);

				item.label = ctx.arch.getUnlinkedInstruction();
				ctx.arch.genCondJmp(item.label, condition);
			}

			return end;
		}

		public void store(Object location, Context ctx)
		{
			ctx.mem.putInt(location, target.qid.unitDest.genericOffset - 1, cases.id);
		}

		public void genStore(int reg, Context ctx)
		{
			int offset = target.qid.unitDest.genericOffset - 1;

			if (owner == null)
			{
				ctx.arch.genStoreVarConstVal(reg, null, offset, cases.id, StdTypes.T_INT);
				return;
			}

			Instruction end = start(ctx.arch.regInst, 0, reg, ctx);
			ctx.arch.genJmp(end);

			for (Case item = cases; item != null; item = item.next)
			{
				ctx.arch.appendInstruction(item.label);
				ctx.arch.genStoreVarConstVal(reg, null, offset, item.id, StdTypes.T_INT);
				ctx.arch.genJmp(end);
			}

			ctx.arch.appendInstruction(end);
		}
	}

	public static class Allocation extends Site
	{
		@Override
		public boolean resolve(Case item, Context ctx)
		{
			item.id = ctx.reified.register(item, callee, ctx);
			return item.id != 0;
		}
	}

	// A direct generic helper only needs an extra argument if its body uses
	// a runtime type. Push it first to keep all declared parameter offsets.
	public static class Invocation extends Allocation
	{
		public void genArgument(Context ctx)
		{
			if (owner == null)
			{
				ctx.arch.genPushConstVal(cases.id, StdTypes.T_INT);
				return;
			}

			Instruction end = start(ctx.arch.regInst, 0, 0, ctx);
			ctx.reified.genError(ctx);

			for (Case item = cases; item != null; item = item.next)
			{
				ctx.arch.appendInstruction(item.label);
				ctx.arch.genPushConstVal(item.id, StdTypes.T_INT);
				ctx.arch.genJmp(end);
			}

			ctx.arch.appendInstruction(end);
		}
	}

	public static class Check extends Site
	{
		@Override
		public boolean resolve(Case item, Context ctx)
		{
			TypeRef type = item.type;

			if (type.qid != null)
				type.qid.unitDest.modifier |= Modifier.MA_ACCSSD;

			if (!Generics.reifiable(type))
				item.match = ctx.reified.match(type);

			return true;
		}

		public void genGuard(int src, int receiver, Context ctx)
		{
			genCheck(0, src, receiver, ctx);
		}

		public void genCheck(int dst, int src, int receiver, Context ctx)
		{
			if (owner == null)
			{
				genCall(cases, dst, src, ctx);
				return;
			}

			Instruction end = start(receiver, dst, src, ctx);

			// An unparameterized receiver has no type argument to test.
			if (dst != 0)
				ctx.arch.genLoadConstVal(dst, 0, StdTypes.T_BOOL);

			ctx.arch.genJmp(end);

			for (Case item = cases; item != null; item = item.next)
			{
				ctx.arch.appendInstruction(item.label);
				genCall(item, dst, src, ctx);
				ctx.arch.genJmp(end);
			}

			ctx.arch.appendInstruction(end);
		}

		private void genCall(Case item, int dst, int src, Context ctx)
		{
			TypeRef type = item.type;
			int restore = ctx.arch.ensureFreeRegs(dst, 0, src, 0);
			ctx.arch.genPush(src, StdTypes.T_PTR);

			int saved = ctx.arch.prepareFreeReg(0, 0, 0, StdTypes.T_PTR);
			int reg = ctx.arch.allocReg();

			if (type.qid == null)
				ctx.arch.genPushConstVal(0, StdTypes.T_PTR);
			else
			{
				ctx.arch.genLoadConstUnitContext(reg, type.qid.unitDest.outputLocation);
				ctx.arch.genPush(reg, StdTypes.T_PTR);
			}

			ctx.arch.genPushConstVal(type.baseType, StdTypes.T_INT);
			ctx.arch.genPushConstVal(type.arrDim, StdTypes.T_INT);

			if (item.match == null)
				ctx.arch.genPushConstVal(0, StdTypes.T_PTR);
			else
			{
				ctx.arch.genLoadVarAddr(reg, 0, item.match.ids, 0);
				ctx.arch.genPush(reg, StdTypes.T_PTR);
			}

			ctx.arch.deallocRestoreReg(reg, 0, saved);
			ctx.arch.genPushConstVal(dst == 0 ? 1 : 0, StdTypes.T_BOOL);
			Mthd method = ctx.reified.checkMethod;
			ctx.arch.genCallConst(method, method.parSize);

			if (dst != 0)
				ctx.arch.genMoveFromPrimary(dst, StdTypes.T_BOOL);

			ctx.arch.deallocRestoreReg(0, dst, restore);
		}
	}

	public static boolean generic(Unit unit)
	{
		while (unit != null)
		{
			if (unit.typeParams != null)
				return true;

			for (QualIDList list = unit.extsImplIDList; list != null; list = list.nextQualID)
				if (generic(list.qid.unitDest))
					return true;

			unit = unit.extsID == null ? null : unit.extsID.unitDest;
		}

		return false;
	}

	public static TypeParameter variable(TypeRef type)
	{
		if (type.args != null)
		{
			for (int i = 0; i < type.args.length; i++)
			{
				TypeParameter param = variable(type.args[i]);

				if (param != null)
					return param;
			}
		}

		return type.param;
	}

	public void add(Site site, TypeRef type, Unit owner)
	{
		TypeParameter param = variable(type);
		site.target = type;

		if (param != null)
		{
			site.owner = owner;
			site.method = param.mthd;
		}

		site.next = sites;
		sites = site;
	}

	public Site allocate(TypeRef type, Unit owner)
	{
		if (!generic(type.qid.unitDest))
			return null;

		Allocation site = new Allocation();
		add(site, type, owner);
		return site;
	}

	// For reference arrays the component descriptor occupies _r_unitType.
	// The otherwise unused _r_stdType can identify the full array signature.
	public int[] arrayTypes(Case creation, Context ctx)
	{
		if (arrayStore == null)
		{
			arrayStore = new Check();
			arrayStore.owner = ctx.rteSArray;
		}

		TypeRef type = creation.type;
		int[] ids = new int[type.arrDim];
		for (int i = 0; i < ids.length; i++)
		{
			Case item = new Case();
			item.type = type;
			item.origin = creation.origin;
			int previous = count;
			ids[i] = register(item, null, ctx);
			type = type.copy();
			type.arrDim--;

			if (count == previous)
				continue;

			item.type = type;
			item.receiver = ids[i];
			item.next = arrayStore.cases;
			arrayStore.cases = item;
			arrayStore.resolve(item, ctx);
		}

		return ids;
	}

	private static boolean direct(Mthd method)
	{
		return !method.isConstructor && method.ovldMthd == null && method.sourceOverride == null &&
				(method.modifier & (Modifier.M_OVERLD | Modifier.MA_INTFMD | Modifier.M_ABSTR)) == 0;
	}

	public Invocation invoke(Token call, Unit owner, Mthd method, TypeRef[] args)
	{
		if (!direct(method))
			return null;

		TypeRef type = new TypeRef(call.fileID, call.line, call.col);
		type.baseType = TypeRef.T_QID;
		type.qid = method.owner.getQIDTo();
		type.args = args;

		Invocation site = new Invocation();
		site.callee = method;
		add(site, type, owner);
		return site;
	}

	public Check check(TypeRef type, Unit owner)
	{
		// Only arrays created through T[] carry the substituted component.
		// A cast of an erased backing array cannot supply its missing arguments.
		if (type.arrDim != 0 && type.param == null)
			return null;

		TypeParameter param = variable(type);

		if (param != null && (param.unit != owner || param.mthd != null && !direct(param.mthd)))
			return null;

		Check site = new Check();
		add(site, type, owner);
		return site;
	}

	private int register(Case item, Mthd method, Context ctx)
	{
		for (Tag tag = tags; tag != null; tag = tag.next)
			if (tag.method == method && Generics.same(tag.type, item.type))
				return tag.id;

		// Recursive constructions such as A<T> allocating A<A<T>> never close.
		if (item.depth > 64)
		{
			item.origin.printPos(ctx, "recursive generic allocation does not converge");
			return 0;
		}

		Tag tag = new Tag();
		tag.type = item.type;
		tag.method = method;
		tag.origin = item.origin;
		tag.depth = item.depth;
		tag.id = ++count;
		tag.next = tags;
		tags = tag;
		return tag.id;
	}

	private Match match(TypeRef type)
	{
		for (Match match = matches; match != null; match = match.next)
			if (Generics.same(match.type, type))
				return match;

		Match match = new Match();
		match.type = type;
		match.next = matches;
		matches = match;
		return match;
	}

	// Resolving a constructor can discover more allocations and checks.
	boolean resolve(Context ctx)
	{
		int previous;
		boolean changed;
		Site first;

		do
		{
			previous = count;
			changed = false;
			first = sites;
			for (Site site = first; site != null; site = site.next)
			{
				if (site.callee != null && site.callee.typeArgSize == 0)
					continue;

				if (site.owner == null)
				{
					if (site.cases == null)
					{
						Case item = new Case();
						item.type = item.origin = site.target;
						site.cases = item;

						if (!site.resolve(item, ctx))
							return false;
					}

					continue;
				}

				TypeParameter param = variable(site.target);

				if (param.unit != site.owner || site.method != null && !direct(site.method))
				{
					site.target.printPos(ctx, "runtime type argument requires its declaring instance or a direct generic method");
					ctx.out.println();
					return false;
				}

				if (site.method != null && site.method.typeArgSize == 0)
				{
					site.method.typeArgSize = (4 + ctx.arch.stackClearBits) & ~ctx.arch.stackClearBits;
					site.method.parSize += site.method.typeArgSize;
					changed = true;
				}

				int last = count;
				for (Tag tag = tags; tag != null && tag.id > site.resolved; tag = tag.next)
				{
					if (tag.method != site.method)
						continue;

					TypeRef view = site.method == null ? Generics.view(tag.type, site.owner, ctx) : tag.type;

					if (view == null)
						continue;

					if (view.args == null)
					{
						if (site.method == null && (site instanceof Check || site instanceof Allocation))
							continue;

						tag.origin.printPos(ctx, "a type argument is required for generic allocation");
						ctx.out.println();
						return false;
					}

					TypeParameter[] params = site.method == null ? site.owner.typeParams : site.method.typeParams;
					Case item = new Case();
					item.type = Generics.substitute(site.target, params, view.args, ctx);
					item.origin = tag.origin;
					item.depth = tag.depth + 1;
					item.receiver = tag.id;
					item.next = site.cases;
					site.cases = item;

					if (variable(item.type) != null)
					{
						site.target.printPos(ctx, "unresolved runtime type argument");
						ctx.out.println();
						return false;
					}

					if (!site.resolve(item, ctx))
					{
						ctx.out.println();
						return false;
					}
				}

				site.resolved = last;
			}
		}
		while (changed || count != previous || first != sites);

		for (Validation check = pending; check != null; check = check.next)
			if (!check.validate(ctx))
				return false;

		return true;
	}

	boolean genConstObj(Context ctx)
	{
		if (matches == null)
			return true;

		int[] buffer = new int[count];
		for (Match match = matches; match != null; match = match.next)
		{
			int length = 0;
			for (Tag tag = tags; tag != null; tag = tag.next)
			{
				if (tag.method != null || tag.type.arrDim != match.type.arrDim)
					continue;

				TypeRef view = tag.type.arrDim == 0 ? Generics.view(tag.type, match.type.qid.unitDest, ctx) : tag.type;

				if (view != null && view.args != null && Generics.assignable(match.type, view, ctx))
					buffer[length++] = tag.id;
			}

			int[] ids = new int[length];
			for (int i = 0; i < length; i++)
				ids[i] = buffer[i];

			match.ids = ctx.allocateIntArray(ids);

			if (match.ids == null)
				return false;
		}

		return true;
	}

	public void genError(Context ctx)
	{
		int restore = ctx.arch.ensureFreeRegs(0, 0, 0, 0);
		ctx.arch.genCallConst(errorMethod, errorMethod.parSize);
		ctx.arch.deallocRestoreReg(0, 0, restore);
	}
}
