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
 * @date 12/20/2026
 */
class LibraryRegion
{
	private static class Local
	{
		Vrbl var;
		Local next;
	}

	private static class Field
	{
		ExDeRef access;
		Field next;
	}

	private static class Call
	{
		ExCall call;
		Call next;
	}

	private Context ctx;
	private Vrbl root;
	private Local locals;
	private Field fields;
	private Call calls;
	private boolean published;

	static void reserve(JMthd method, Context ctx)
	{
		if (method == method.owner.initStat || (method.modifier & Modifier.M_STAT) == 0 ||
				(method.marker & Marks.K_FINL) != 0 || method.usesArena)
			return;

		LibraryRegion region = new LibraryRegion();
		region.ctx = ctx;

		// Nothing can observe the graph until its root is assigned to a static field.
		// Keep that store on the normal ownership path and commit only after proving
		// the whole body, including every loop iteration.
		if (!region.statements(method.block.stmts, true) || !region.published || region.fields == null && region.calls == null)
			return;

		for (Local local = region.locals; local != null; local = local.next)
			if (local.var.init instanceof ExNew)
				((ExNew) local.var.init).regionRoot = region.root;

		for (Field field = region.fields; field != null; field = field.next)
		{
			field.access.arenaAccess = true;
			field.access.ri.arenaAccess = true;
		}

		for (Call call = region.calls; call != null; call = call.next)
			call.call.regionCall = true;
	}

	private boolean declare(Vrbl var, boolean outer)
	{
		if (LibraryConstructor.scalar(var.type))
			return var.init == null || scalar(var.init);

		if (var.location != AccVar.L_LOCAL || var.relOff == AccVar.INV_RELOFF || var.addressTaken || var.captured ||
				!LibraryRegionHelper.node(var.type, ctx))
			return false;

		if (var.init instanceof ExNew)
		{
			ExNew allocation = (ExNew) var.init;

			if (allocation.stackOffset != 0 || allocation.par != null || !allocation.canStackObject(ctx))
				return false;

			Unit owner = allocation.dest.owner;

			if (var.type.qid.unitDest != owner || allocation.dest != owner.initDyna || owner.instInitVars != null ||
					owner.instRelocTableEntries < 1)
				return false;

			if (root == null)
			{
				if (!outer || owner.instRelocTableEntries == 1)
					return false;

				root = var;
			}
		}
		else if (!reference(var.init))
			return false;

		Local local = new Local();
		local.var = var;
		local.next = locals;
		locals = local;
		return true;
	}

	private boolean reference(Expr value)
	{
		if (value instanceof ExVal && value.isNullType())
			return true;

		if (value instanceof ExVar)
		{
			for (Local local = locals; local != null; local = local.next)
				if (value.getDestVar() == local.var)
					return true;

			return false;
		}

		return field(value, AccVar.L_INSTREL);
	}

	private boolean field(Expr value, int location)
	{
		if (!(value instanceof ExDeRef) || value instanceof ExStrConcat)
			return false;

		ExDeRef access = (ExDeRef) value;

		if (!(access.ri instanceof ExVar) || ((ExVar) access.ri).outerLevel != 0 ||
				!LibraryRegionHelper.node(access.le, ctx) || !reference(access.le))
			return false;

		AccVar var = access.ri.getDestVar();

		if (var == null || var.owner != access.le.qid.unitDest || var.location != location || (var.modifier & Modifier.M_VOLAT) != 0)
			return false;

		if (location == AccVar.L_INSTSCL)
			return LibraryConstructor.scalar(var.type);

		if (!LibraryRegionHelper.node(var.type, ctx))
			return false;

		Field field = new Field();
		field.access = access;
		field.next = fields;
		fields = field;
		return true;
	}

	private boolean invoke(ExCall call)
	{
		if (root == null || call.magicType != 0 || call.outerLevel != 0 || call.forwardTarget != null ||
				call.dest == null || (call.dest.modifier & Modifier.M_STAT) == 0)
			return false;

		for (FilledParam arg = call.par; arg != null; arg = arg.nextParam)
		{
			if (LibraryConstructor.scalar(arg.expr))
			{
				if (!scalar(arg.expr))
					return false;
			}
			else if (!reference(arg.expr))
				return false;
		}

		if (!LibraryRegionHelper.safe(call, ctx))
			return false;

		Call entry = new Call();
		entry.call = call;
		entry.next = calls;
		calls = entry;
		return true;
	}

	private boolean helper(Expr value)
	{
		if (value instanceof ExCall)
			return invoke((ExCall) value);

		if (!(value instanceof ExDeRef) || value instanceof ExStrConcat)
			return false;

		ExDeRef access = (ExDeRef) value;
		return access.le instanceof ExVar && access.le.baseType == StdTypes.T_DESC &&
				access.ri instanceof ExCall && invoke((ExCall) access.ri);
	}

	private boolean scalar(Expr value)
	{
		if (!LibraryConstructor.scalar(value))
			return false;

		if (value instanceof ExVal || value instanceof ExVar)
			return true;

		if (value instanceof ExBin && !(value instanceof ExChoose))
		{
			ExBin binary = (ExBin) value;

			if (binary.op >>> 16 == Ops.S_CMP && reference(binary.le) && reference(binary.ri))
				return true;

			return scalar(binary.le) && scalar(binary.ri);
		}

		if (value instanceof ExPrePst)
			return scalar(((ExPrePst) value).ex);

		if (value instanceof ExUna)
			return scalar(((ExUna) value).ex);

		if (value instanceof ExEnc)
			return scalar(((ExEnc) value).ex);

		return field(value, AccVar.L_INSTSCL) || helper(value);
	}

	private boolean expression(Expr value, boolean outer)
	{
		if (value.baseType == StdTypes.T_VOID)
			return helper(value);

		if (!(value instanceof ExBin) || ((ExBin) value).op >>> 16 != Ops.S_ASN)
			return scalar(value);

		ExBin assignment = (ExBin) value;

		if (LibraryConstructor.scalar(assignment.le))
			return scalar(value);

		if (root == null)
			return false;

		if (assignment.le instanceof ExVar)
		{
			AccVar dest = assignment.le.getDestVar();

			if (dest == null || dest == root)
				return false;

			if (dest.location == AccVar.L_CLSSREL)
			{
				if (!outer || !LibraryRegionHelper.node(dest.type, ctx) || !(assignment.ri instanceof ExVar) || assignment.ri.getDestVar() != root)
					return false;

				published = true;
				return true;
			}
		}

		return reference(assignment.le) && reference(assignment.ri);
	}

	private boolean statement(Stmt stmt, boolean outer)
	{
		if (stmt instanceof StRetMissing || stmt instanceof StEmpty)
			return true;

		if (stmt instanceof StReturn)
		{
			Expr value = ((StReturn) stmt).retVal;
			return outer && published && (value == null || (value instanceof ExVal || value instanceof ExVar) && LibraryConstructor.scalar(value));
		}

		if (published)
			return false;

		if (stmt instanceof StVrbl)
		{
			StVrbl declaration = (StVrbl) stmt;
			Vrbl var = declaration.varList;
			for (int i = 0; i < declaration.varCount; i++, var = var.nextVrbl)
				if (!declare(var, outer))
					return false;

			return true;
		}

		if (stmt instanceof StExpr)
			return expression(((StExpr) stmt).ex, outer);

		if (stmt instanceof StBlock && !(stmt instanceof StTryCaFi))
			return statements(((StBlock) stmt).stmts, false);

		if (stmt instanceof StIf)
		{
			StIf branch = (StIf) stmt;
			return scalar(branch.cond) && statements(branch.trStmt, false) && statements(branch.faStmt, false);
		}

		if (stmt instanceof StFor)
		{
			StFor loop = (StFor) stmt;
			return statements(loop.init, false) && scalar(loop.cond) &&
					statements(loop.lupd, false) && statements(loop.loStmt, false);
		}

		if (stmt instanceof StWhile)
		{
			StWhile loop = (StWhile) stmt;
			return scalar(loop.cond) && statements(loop.loStmt, false);
		}

		return false;
	}

	private boolean statements(Stmt first, boolean outer)
	{
		for (Stmt stmt = first; stmt != null; stmt = stmt.nextStmt)
			if (!statement(stmt, outer))
				return false;

		return true;
	}
}
