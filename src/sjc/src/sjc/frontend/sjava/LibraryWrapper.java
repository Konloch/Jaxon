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
 * @date 12/20/2026
 */
class LibraryWrapper
{
	Unit unit;
	int field, offset;

	private static boolean plain(ExNew object, Context ctx)
	{
		if (object.stackOffset != 0 || object.par != null || object.canBeDoneAtCompileTime || !object.plainObject(ctx))
			return false;

		Unit owner = object.dest.owner;
		return owner instanceof Clss && !((Clss) owner).anonymous && !((Clss) owner).explicitOuter &&
				(owner.outerUnit == null || (owner.modifier & Modifier.M_STAT) != 0) && owner.typeParams == null &&
				owner.extsID != null && owner.extsID.unitDest == ctx.langRoot && owner.instScalarTableSize <= LibraryStack.LIMIT &&
				owner.instRelocTableEntries > 0 && owner.instRelocTableEntries <= LibraryStack.LIMIT / ctx.arch.relocBytes;
	}

	// The only executable statement must be the implicit call to Object().
	private static boolean empty(Mthd method, Context ctx)
	{
		if (!(method instanceof JMthd) || !method.isConstructor || method.param != null || method.redirect != null ||
				(method.modifier & (Modifier.M_EXINIT | Modifier.M_NAT)) != 0)
			return false;

		StBlock block = ((JMthd) method).block;

		if (block == null || !(block.stmts instanceof StExpr) || !(((StExpr) block.stmts).ex instanceof ExCall))
			return false;

		ExCall call = (ExCall) ((StExpr) block.stmts).ex;

		if (!call.id.equals(SJava.KEY_SUPER) || call.par != null || call.dest != ctx.langRoot.initDyna)
			return false;

		for (Stmt stmt = block.stmts.nextStmt; stmt != null; stmt = stmt.nextStmt)
			if (!(stmt instanceof StRetMissing) && !(stmt instanceof StEmpty))
				return false;

		return true;
	}

	static void reserve(JMthd method, Context ctx)
	{
		for (Stmt stmt = method.block.stmts; stmt != null && method.varSize < LibraryStack.LIMIT; stmt = stmt.nextStmt)
		{
			if (!(stmt instanceof StVrbl) || !LibraryLifetime.local((StVrbl) stmt))
				continue;

			Vrbl var = ((StVrbl) stmt).varList;

			if (!(var.init instanceof ExNew) || var.type.arrDim != 0 || var.type.qid == null)
				continue;

			ExNew object = (ExNew) var.init;

			if (!plain(object, ctx) || !empty(object.dest, ctx))
				continue;

			Unit owner = object.dest.owner;
			VrblList init = owner.instInitVars;

			if (owner != var.type.qid.unitDest || owner.instRelocTableEntries != ctx.langRoot.instRelocTableEntries + 1 ||
					init == null || init.next != null || init.vrbl == null)
				continue;

			Vrbl field = init.vrbl;

			if (field.location != AccVar.L_INSTREL || (field.modifier & Modifier.M_FIN) == 0 ||
					field.type.arrDim != 0 || field.type.qid == null || !(field.init instanceof ExNew))
				continue;

			ExNew child = (ExNew) field.init;

			if (!plain(child, ctx))
				continue;

			Unit unit = child.dest.owner;

			if (unit != field.type.qid.unitDest || child.dest != unit.initDyna || unit.instInitVars != null || unit.initGuard != null ||
					!LibraryLifetime.safe(stmt.nextStmt, var, ctx))
				continue;

			int parent = (method.varSize + (owner.instScalarTableSize < 8 ? 8 : owner.instScalarTableSize) + 7) & -8;
			int offset = (parent + owner.instRelocTableEntries * ctx.arch.relocBytes + (unit.instScalarTableSize < 8 ? 8 : unit.instScalarTableSize) + 7) & -8;
			int size = (offset + unit.instRelocTableEntries * ctx.arch.relocBytes + 7) & -8;

			if (size > LibraryStack.LIMIT)
				continue;

			// The field initializer is shared by every allocation site. Keep both offsets on the local new expression.
			LibraryWrapper wrapper = new LibraryWrapper();
			wrapper.unit = unit;
			wrapper.field = field.relOff;
			wrapper.offset = -offset;
			object.wrapper = wrapper;
			object.stackOffset = -parent;
			method.varSize = size;
		}
	}
}
