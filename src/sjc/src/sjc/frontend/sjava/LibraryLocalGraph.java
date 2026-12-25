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
class LibraryLocalGraph
{
	static class Scope
	{
		Stmt first, last;
		Scope next;
	}

	private static class Local
	{
		Vrbl var;
		int offset;
		Local next;
	}

	private static class Field
	{
		Expr access;
		Field next;
	}

	private Local locals;
	private Field fields;
	private int size;
	private Context ctx;
	private boolean frame;
	private boolean allocated;
	private boolean scalarOnly;

	static void reserve(JMthd method, Context ctx)
	{
		if (method.varSize >= LibraryStack.LIMIT || (method.marker & Marks.K_FINL) != 0)
			return;

		LibraryLocalGraph graph = new LibraryLocalGraph();
		graph.size = method.varSize;
		graph.ctx = ctx;

		// Commit all offsets and field accesses together. One escaping alias
		// leaves the entire graph on the ordinary heap.
		if (!graph.statements(method.block.stmts, true) || graph.size == method.varSize)
			return;

		method.varSize = graph.size;
		for (Local local = graph.locals; local != null; local = local.next)
			if (local.offset != 0)
				((ExNew) local.var.init).stackOffset = local.offset;

		for (Field field = graph.fields; field != null; field = field.next)
		{
			field.access.arenaAccess = true;
			((ExDeRef) field.access).ri.arenaAccess = true;
		}
	}

	// Every allocation in a closed graph already has an owner in the call
	// frame. A read cannot outlive that owner, even when another edge changes.
	static void reads(JMthd method, Context ctx)
	{
		if (method.usesArena || (method.marker & Marks.K_FINL) != 0 || method == method.owner.initStat)
			return;

		scope(method.block, method, ctx);
	}

	private static void nested(Stmt first, JMthd method, Context ctx)
	{
		for (Stmt stmt = first; stmt != null; stmt = stmt.nextStmt)
		{
			if (stmt instanceof StBlock && !(stmt instanceof StTryCaFi))
				scope((StBlock) stmt, method, ctx);
			else if (stmt instanceof StLoop)
				nested(((StLoop) stmt).loStmt, method, ctx);
			else if (stmt instanceof StSwitch)
				nested(((StSwitch) stmt).stmts, method, ctx);
			else if (stmt instanceof StIf)
			{
				StIf branch = (StIf) stmt;
				nested(branch.trStmt, method, ctx);
				nested(branch.faStmt, method, ctx);
			}
		}
	}

	private static void scope(StBlock block, JMthd method, Context ctx)
	{
		nested(block.stmts, method, ctx);

		if (block.exits != null || block.poolOffset != 0)
			return;

		Scope tail = null;
		Stmt first = block.stmts;
		while (first != null)
		{
			// An earlier independent owner may unlink the allocation at the
			// head of the frame. Do not use that allocation as a watermark.
			if (first instanceof StVrbl)
			{
				LibraryOwnership owner = ((StVrbl) first).ownership;

				if (owner != null && owner.var != null)
					return;
			}

			Scope scope = new Scope();
			scope.first = first;

			if (!region(scope, ctx))
			{
				first = scope.first;
				continue;
			}

			// Only the exported entry owns a native frame. A helper returning
			// a scalar must release its private graph before its caller resumes.
			if (scope.last == null && block == method.block && (method.marker & Marks.K_EXPORT) != 0)
				return;

			if (tail == null)
			{
				method.varSize = (method.varSize + ctx.arch.relocBytes + ctx.arch.stackClearBits) & ~ctx.arch.stackClearBits;
				block.scopeOffset = -method.varSize;
				block.scopes = scope;
			}
			else
				tail.next = scope;

			if (scope.last == null)
				return;

			tail = scope;
			first = scope.last.nextStmt;
		}
	}

	// A region begins with no borrowed roots. Stop before the first opaque
	// statement and prove none of the local aliases are used beyond it.
	private static boolean region(Scope scope, Context ctx)
	{
		LibraryLocalGraph graph = new LibraryLocalGraph();
		graph.frame = true;
		graph.ctx = ctx;

		Stmt last = null;
		for (Stmt stmt = scope.first; stmt != null; stmt = stmt.nextStmt)
		{
			Local roots = graph.locals;
			Field reads = graph.fields;
			boolean allocated = graph.allocated;

			if (graph.statement(stmt, true))
			{
				last = stmt;
				continue;
			}

			// Discard the partial proof for this statement. A callback or other
			// opaque operation may follow the graph's final use.
			if (!allocated || last == null || last instanceof StEndLoop || last instanceof StReturn)
			{
				scope.first = stmt == scope.first ? stmt.nextStmt : stmt;
				return false;
			}

			VrblList aliases = null;
			for (Local local = roots; local != null; local = local.next)
			{
				VrblList alias = new VrblList(local.var);
				alias.next = aliases;
				aliases = alias;
			}

			if (!LibraryLastUse.unused(stmt, aliases))
			{
				scope.first = scope.first.nextStmt;
				return false;
			}

			graph.fields = reads;
			scope.last = last;
			break;
		}

		if (!graph.allocated)
		{
			scope.first = null;
			return false;
		}

		for (Field field = graph.fields; field != null; field = field.next)
		{
			field.access.arenaAccess = true;

			if (field.access instanceof ExDeRef)
				((ExDeRef) field.access).ri.arenaAccess = true;
		}

		return true;
	}

	private boolean fresh(Expr value)
	{
		if (!(value instanceof ExNew) || value instanceof ExArrayValues)
			return false;

		ExNew object = (ExNew) value;

		if (object.stackOffset != 0 || object.poolOffset != 0 || object.regionRoot != null || object.arena != null || object.canBeDoneAtCompileTime)
			return false;

		allocated = true;

		if (object.asArray)
			return object.obj.arrDim == 1 && object.obj.baseType == StdTypes.T_QID && object.par != null && scalar(object.par.expr);

		return LibraryRegionHelper.node(object, ctx) && object.par == null && object.canStackObject(ctx) &&
				object.dest == object.dest.owner.initDyna && object.dest.owner.instInitVars == null;
	}

	private boolean declare(Vrbl var, boolean outer)
	{
		if (LibraryConstructor.scalar(var.type))
			return var.init == null || scalar(var.init);

		if (scalarOnly || var.location != AccVar.L_LOCAL || var.relOff == AccVar.INV_RELOFF || var.addressTaken || var.captured ||
				var.type.arrDim > (frame ? 1 : 0) || var.type.baseType != StdTypes.T_QID || var.type.isIntfType() || var.type.isStructType())
			return false;

		Local local = new Local();

		if (frame)
		{
			if (var.init != null && !reference(var.init))
				return false;
		}
		else if (var.init instanceof ExNew)
		{
			ExNew allocation = (ExNew) var.init;

			if (!outer || allocation.stackOffset != 0 || allocation.par != null || !allocation.canStackObject(ctx))
				return false;

			Unit unit = allocation.dest.owner;

			if (allocation.dest != unit.initDyna || unit.extsID == null || unit.extsID.unitDest != ctx.langRoot ||
					unit.instRelocTableEntries <= 1 || unit.instScalarTableSize > LibraryStack.LIMIT ||
					unit.instRelocTableEntries > LibraryStack.LIMIT / ctx.arch.relocBytes)
				return false;

			// Field slots grow down from the object address and scalars grow up.
			int offset = (size + (unit.instScalarTableSize == 0 ? 8 : unit.instScalarTableSize) + 7) & -8;
			size = (offset + unit.instRelocTableEntries * ctx.arch.relocBytes + 7) & -8;

			if (size > LibraryStack.LIMIT)
				return false;

			local.offset = -offset;
		}
		else if (!reference(var.init))
			return false;

		local.var = var;
		local.next = locals;
		locals = local;
		return true;
	}

	private boolean reference(Expr value)
	{
		if (frame)
		{
			if (value instanceof ExChoose)
			{
				ExChoose choice = (ExChoose) value;
				return scalar(choice.le) && reference(choice.ce) && reference(choice.ri);
			}

			if (value instanceof ExNew)
				return fresh(value);

			if (value instanceof ExDeArray)
			{
				ExDeArray access = (ExDeArray) value;

				if (!reference(access.le) || !scalar(access.ind))
					return false;

				Field field = new Field();
				field.access = access;
				field.next = fields;
				fields = field;
				return true;
			}
		}

		if (value instanceof ExVal)
			return value.isNullType();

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

		if (!(access.ri instanceof ExVar) || !reference(access.le))
			return false;

		AccVar var = access.ri.getDestVar();

		if (var == null || var.location != location || (var.modifier & Modifier.M_VOLAT) != 0)
			return false;

		if (location == AccVar.L_INSTSCL)
			return LibraryConstructor.scalar(var.type);

		if (var.type.arrDim > (frame ? 1 : 0) || var.type.baseType != StdTypes.T_QID || var.type.param != null || var.type.args != null ||
				var.type.isIntfType() || var.type.isStructType())
			return false;

		Field field = new Field();
		field.access = access;
		field.next = fields;
		fields = field;
		return true;
	}

	// A scalar helper can run between two uses of the same live graph.
	// Check its body with no caller roots and no permission to allocate.
	private boolean helper(ExCall call)
	{
		Mthd method = call.dest;

		if (!(method instanceof JMthd) || call.magicType != 0 || call.forwardTarget != null || method.redirect != null ||
				method.bridgeTarget != null || method.typeParams != null || method.linkSymbol != null || method.importModule != null ||
				method.nativeAddress != null || (method.modifier & (Modifier.M_STAT | Modifier.M_NAT | Modifier.M_ABSTR | Modifier.M_SYNC)) != Modifier.M_STAT ||
				(method.marker & (Marks.K_EXPORT | Marks.K_CALLBACK | Marks.K_INTR | Marks.K_NTCB)) != 0)
			return false;

		StBlock block = ((JMthd) method).block;

		if (block == null || block instanceof StTryCaFi)
			return false;

		Param param = method.param;
		for (FilledParam arg = call.par; arg != null; arg = arg.nextParam)
		{
			if (param == null || param.varargs || !LibraryConstructor.scalar(param.type) || !scalar(arg.expr))
				return false;

			param = param.nextParam;
		}

		LibraryLocalGraph body = new LibraryLocalGraph();
		body.ctx = ctx;
		body.scalarOnly = true;
		return param == null && body.statements(block.stmts, true);
	}

	private boolean scalar(Expr value)
	{
		if (!LibraryConstructor.scalar(value))
			return false;

		if (value instanceof ExVal || value instanceof ExVar)
			return true;

		if (frame && value instanceof ExCall)
			return helper((ExCall) value);

		if (value instanceof ExBin)
		{
			ExBin op = (ExBin) value;

			if (op instanceof ExChoose && !scalar(((ExChoose) op).ce))
				return false;

			if (op.op >>> 16 == Ops.S_CMP && !LibraryConstructor.scalar(op.le))
				return reference(op.le) && reference(op.ri);

			return scalar(op.le) && scalar(op.ri);
		}

		if (value instanceof ExPrePst)
			return scalar(((ExPrePst) value).ex);

		if (value instanceof ExUna)
			return scalar(((ExUna) value).ex);

		if (value instanceof ExEnc)
			return scalar(((ExEnc) value).ex);

		return field(value, AccVar.L_INSTSCL);
	}

	private boolean statement(Stmt stmt, boolean outer)
	{
		if (stmt instanceof StVrbl)
		{
			StVrbl declaration = (StVrbl) stmt;

			if (frame && declaration.ownership != null && declaration.ownership.var != null)
				return false;

			Vrbl var = declaration.varList;
			for (int i = 0; i < declaration.varCount; i++, var = var.nextVrbl)
				if (!declare(var, outer))
					return false;

			return true;
		}

		if (stmt instanceof StExpr)
		{
			Expr value = ((StExpr) stmt).ex;

			if (value instanceof ExBin && ((ExBin) value).op >>> 16 == Ops.S_ASN)
			{
				ExBin assignment = (ExBin) value;

				if (!LibraryConstructor.scalar(assignment.le))
				{
					if (!reference(assignment.le))
						return false;

					// Only reads can skip the pin. Stores maintain the ownership graph.
					if (frame && fields != null && fields.access == assignment.le)
						fields = fields.next;

					return reference(assignment.ri);
				}
			}

			return scalar(value);
		}

		if (stmt instanceof StReturn)
		{
			Expr result = ((StReturn) stmt).retVal;
			return result == null || scalar(result);
		}

		if (stmt instanceof StBlock && !(stmt instanceof StTryCaFi))
		{
			StBlock block = (StBlock) stmt;

			if (frame && (block.exits != null || block.poolOffset != 0))
				return false;

			return frame && block.scopes != null && block.scopes.first == block.stmts && block.scopes.last == null ||
					statements(block.stmts, false);
		}

		if (frame && stmt instanceof StSwitch)
		{
			StSwitch selection = (StSwitch) stmt;
			return scalar(selection.cond) && statements(selection.stmts, false);
		}

		if (stmt instanceof StIf)
		{
			StIf branch = (StIf) stmt;
			return scalar(branch.cond) && statements(branch.trStmt, false) && statements(branch.faStmt, false);
		}

		if (stmt instanceof StFor)
		{
			StFor loop = (StFor) stmt;
			return statements(loop.init, false) && (loop.cond == null || scalar(loop.cond)) &&
					statements(loop.lupd, false) && statements(loop.loStmt, false);
		}

		if (stmt instanceof StWhile)
		{
			StWhile loop = (StWhile) stmt;
			return scalar(loop.cond) && statements(loop.loStmt, false);
		}

		return stmt instanceof StEndLoop || stmt instanceof StRetMissing || StEmpty.empty(stmt);
	}

	private boolean statements(Stmt first, boolean outer)
	{
		for (Stmt stmt = first; stmt != null; stmt = stmt.nextStmt)
			if (!statement(stmt, outer))
				return false;

		return true;
	}
}
