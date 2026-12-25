/*
 * Copyright (C) 2026 Konloch
 *
 * This file is part of the Jaxon project.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package sjc.frontend.sjava;

import sjc.backend.Instruction;
import sjc.compbase.*;
import sjc.output.SharedLibrary;

/**
 * @author Konloch
 * @date 12/20/2026
 */
class LibraryIteration extends LibraryLastUse
{
	static class Cache
	{
		int offset;
		Cache next;
	}

	static class Root
	{
		AccVar var;
		StVrbl declaration;
		boolean overwritten;
		int offset;
		Root next;
	}

	private static class Exit
	{
		StReturn statement;
		Exit next;
	}

	private Exit exits;
	private Expr planned;
	private Cache caches;
	private VrblList locals;
	private Root carried;
	private JMthd method;
	private Context ctx;
	private int count;
	private boolean needed;
	private boolean produces;
	private boolean addresses;
	private boolean pins;
	private boolean stores;
	private boolean header;
	private LibraryAddress.Calls calls = new LibraryAddress.Calls();

	static void reserve(JMthd method, Context ctx)
	{
		if (method.usesArena || method.block.poolOffset != 0 || (method.marker & Marks.K_FINL) != 0 || method == method.owner.initStat)
			return;

		loops(method.block.stmts, method, ctx);
	}

	private static void loops(Stmt first, JMthd method, Context ctx)
	{
		for (Stmt stmt = first; stmt != null; stmt = stmt.nextStmt)
		{
			if (stmt instanceof StLoop)
			{
				StLoop loop = (StLoop) stmt;
				Stmt body = loop.loStmt;

				if (body instanceof StBlock && !(body instanceof StTryCaFi))
					reserve(loop, (StBlock) body, method, ctx);

				loops(body, method, ctx);
			}
			else if (stmt instanceof StBlock && !(stmt instanceof StTryCaFi))
				loops(((StBlock) stmt).stmts, method, ctx);
			else if (stmt instanceof StSwitch)
				loops(((StSwitch) stmt).stmts, method, ctx);
			else if (stmt instanceof StIf)
			{
				StIf branch = (StIf) stmt;
				loops(branch.trStmt, method, ctx);
				loops(branch.faStmt, method, ctx);
			}
		}
	}

	private static void reserve(StLoop loop, StBlock body, JMthd method, Context ctx)
	{
		if (body.exits != null || body.scopes != null)
			return;

		LibraryIteration scan = new LibraryIteration();
		scan.method = method;
		scan.ctx = ctx;
		scan.block(body.stmts);

		if (!scan.needed || scan.unknown)
			return;

		int size = 40;

		// A return never crosses the back edge. If nothing else survives,
		// rewind only when another iteration actually starts.
		if (scan.carried == null && scan.exits != null && !scan.addresses && !scan.pins && scan.caches == null && scalarHeader(loop))
		{
			body.rewind = true;
			size = ctx.arch.relocBytes;
		}
		else if (scan.carried != null || scan.exits != null || scan.addresses)
		{
			// Following existing edges uses the enclosing graph's read pins.
			// A separate root table is needed when the loop produces new values.
			if (!scan.produces)
				return;

			// An update or condition can copy a surviving root into another
			// local outside the body. Include those assignments in the proof.
			if (loop instanceof StFor)
			{
				StFor iteration = (StFor) loop;
				scan.expression(iteration.cond);
				scan.block(iteration.lupd);
			}
			else if (loop instanceof StWhile)
				scan.expression(((StWhile) loop).cond);
			else
				return;

			if (scan.unknown)
				return;

			if (scan.addresses && !LibraryAddress.track(loop, scan, ctx, method))
				return;

			if (scan.exits != null)
				scan.reserveResult();

			Root first = scan.carried;
			boolean single = scan.count == 1 && first.declaration != null && first.declaration.varCount == 1 && scalarHeader(loop);

			if (single && LibraryGrowth.retains(body, (Vrbl) first.var, ctx))
				return;

			for (Root item = first; item != null; item = item.next)
			{
				if (item.declaration == null)
					continue;

				Vrbl var = (Vrbl) item.var;
				item.overwritten = LibraryLastUse.overwritten(loop, body, var);

				// A skipped assignment must never expose a stale slot to leaveLoop.
				if (var.init == null && (!item.overwritten || scan.stores))
					item.declaration.clearReferences = true;
			}

			size = 56 + scan.count * ctx.arch.relocBytes;
			body.carried = scan.carried;

			// A scalar header cannot observe the temporary allocations. Keep
			// the frame linked across iterations unless entry drops an old root.
			body.repeat = scalarHeader(loop, scan.addresses);

			for (Root item = first; item != null; item = item.next)
				if (item.overwritten && !scan.stores)
					body.repeat = false;

			if (single && first.overwritten && !body.repeat)
			{
				if (LibraryLastUse.last(first.declaration, ctx, true) == loop)
				{
					body.carried = null;
					size = 40;
				}
				else if (body.stmts.nextStmt == null && scan.caches == null)
				{
					body.rewind = true;
					size = ctx.arch.relocBytes;
				}
			}
		}
		else if (scan.stores && scalarHeader(loop))
		{
			body.repeat = true;
			size = 56;
		}

		// currentFrame selects the nearest enclosing stack address. Reserve
		// outer records before inner records on the downward-growing stack.
		method.varSize = (method.varSize + size + ctx.arch.stackClearBits) & ~ctx.arch.stackClearBits;
		body.frameOffset = -method.varSize;
		body.frameCaches = scan.caches;
	}

	// StReturn saves the result before unwinding. Every enclosing loop must
	// retain that same slot before releasing its own allocations and pins.
	private void reserveResult()
	{
		Root result = new Root();
		result.offset = exits.statement.returnOffset;

		if (result.offset == 0)
		{
			method.varSize = (method.varSize + ctx.arch.relocBytes + ctx.arch.stackClearBits) & ~ctx.arch.stackClearBits;
			result.offset = -method.varSize;
		}

		for (Exit exit = exits; exit != null; exit = exit.next)
			exit.statement.returnOffset = result.offset;

		result.next = carried;
		carried = result;
		count++;
	}

	// Rewind to the same allocation boundary only if the header cannot
	// create or keep references between successive overwrites.
	private static boolean scalarHeader(StLoop loop)
	{
		return scalarHeader(loop, false);
	}

	private static boolean scalarHeader(StLoop loop, boolean addresses)
	{
		LibraryIteration scan = new LibraryIteration();
		scan.header = true;
		scan.addresses = addresses;

		if (loop instanceof StFor)
		{
			StFor iteration = (StFor) loop;
			scan.block(iteration.init);
			scan.expression(iteration.cond);
			scan.block(iteration.lupd);
		}
		else if (loop instanceof StWhile)
			scan.expression(((StWhile) loop).cond);
		else
			return false;

		return !scan.unknown;
	}

	@Override
	protected void statement(Stmt stmt)
	{
		if (unknown)
			return;

		if (stmt instanceof StVrbl)
		{
			StVrbl declaration = (StVrbl) stmt;
			LibraryOwnership owner = declaration.ownership;

			if (owner != null && (owner.transfer != null || owner.destination || owner.poolOffset != 0))
			{
				unknown = true;
				return;
			}

			Vrbl var = declaration.varList;
			for (int i = 0; i < declaration.varCount; i++, var = var.nextVrbl)
			{
				if (LibraryConstructor.scalar(var.type))
					continue;

				if (header || var.captured || var.addressTaken)
				{
					unknown = true;
					return;
				}

				VrblList local = new VrblList(var);
				local.next = locals;
				locals = local;

				if ((owner == null || owner.var == null) && root(var.init))
					needed = true;
			}

			if (owner != null && owner.var != null)
				planned = owner.var.init;

			super.statement(stmt);
			planned = null;
			return;
		}
		else if (stmt instanceof StReturn)
		{
			Expr result = ((StReturn) stmt).retVal;

			if (result != null && !LibraryConstructor.scalar(result))
			{
				if (result.getRegType(ctx) != StdTypes.T_PTR || result.isStructType())
				{
					unknown = true;
					return;
				}

				Exit exit = new Exit();
				exit.statement = (StReturn) stmt;
				exit.next = exits;
				exits = exit;
			}
		}
		else if (stmt instanceof StBlock && ((StBlock) stmt).exits != null)
			unknown = true;

		super.statement(stmt);
	}

	private boolean root(Expr value)
	{
		while (value instanceof ExEnc)
			value = ((ExEnc) value).ex;

		if (value instanceof ExNew)
			return ((ExNew) value).stackOffset == 0 && !((ExNew) value).canBeDoneAtCompileTime;

		return value instanceof ExCall || value instanceof ExDeRef || value instanceof ExDeArray || value instanceof ExChoose;
	}

	void address(Vrbl var)
	{
		Root entry = new Root();
		entry.var = var;
		entry.offset = var.relOff;
		entry.next = carried;
		carried = entry;
		count++;
	}

	private boolean local(AccVar var)
	{
		for (VrblList item = locals; item != null; item = item.next)
			if (item.vrbl == var)
				return true;

		if (var == null || var.captured || var.relOff == AccVar.INV_RELOFF ||
				var.location != AccVar.L_LOCAL && var.location != AccVar.L_PARAM)
			return false;

		for (Root item = carried; item != null; item = item.next)
			if (item.var == var)
				return true;

		if (var.type.typeSpecial != TypeRef.S_NOSPECIAL || var.type.isIntfType() || var.type.isStructType() ||
				var.type.getRegType(ctx) != StdTypes.T_PTR)
			return false;

		Root entry = new Root();
		entry.var = var;
		entry.offset = var.relOff;

		if (var instanceof Vrbl && !((Vrbl) var).addressTaken)
		{
			StVrbl declaration = LibraryShares.find(method.block.stmts, (Vrbl) var);

			if (declaration == null || declaration.ownership != null && declaration.ownership.var != null)
				return false;

			entry.declaration = declaration;
		}
		else if (var instanceof Param && !((Param) var).addressTaken && (method.marker & Marks.K_EXPORT) == 0)
		{
			Param parameter = method.param;
			while (parameter != null && parameter != var)
				parameter = parameter.nextParam;

			if (parameter == null)
				return false;
		}
		else
			return false;

		entry.next = carried;
		carried = entry;
		count++;
		return true;
	}

	@Override
	protected void expression(Expr value)
	{
		if (value == null || unknown)
			return;

		// A verified address copy from a local does not allocate or pin.
		if (header && addresses && value instanceof ExDeRef && ((ExDeRef) value).ri instanceof ExCall &&
				((ExCall) ((ExDeRef) value).ri).magicType == Magic.M_CST2REF)
		{
			expression(((ExDeRef) value).ri);
			return;
		}

		if (header && addresses && LibraryAddress.forward(value) && ((ExCall) value).par != null &&
				((ExCall) value).par.nextParam == null && ((ExCall) value).par.expr instanceof ExVar)
		{
			AccVar var = ((ExCall) value).par.expr.getDestVar();

			if (var != null && (var.location == AccVar.L_LOCAL || var.location == AccVar.L_PARAM))
				return;
		}

		if (header && (!LibraryConstructor.scalar(value) || value instanceof ExCall || value instanceof ExNew))
		{
			unknown = true;
			return;
		}

		if (value instanceof ExNew && ((ExNew) value).stackOffset == 0 && !((ExNew) value).canBeDoneAtCompileTime ||
				value instanceof ExCall && !LibraryConstructor.scalar(value) && value.baseType != StdTypes.T_VOID)
		{
			produces = true;

			if (value != planned)
				needed = true;
		}

		if ((value instanceof ExDeArray || value instanceof ExDeRef && ((ExDeRef) value).ri instanceof ExVar) && !LibraryConstructor.scalar(value))
			pins = true;

		if (value.borrowOffset != 0)
		{
			Cache cache = new Cache();
			cache.offset = value.borrowOffset;
			cache.next = caches;
			caches = cache;
		}

		if (value instanceof ExNew && ((ExNew) value).regionRoot != null || value instanceof ExCall && ((ExCall) value).regionCall)
		{
			unknown = true;
			return;
		}

		if (value instanceof ExCall && ((ExCall) value).magicType != 0)
		{
			int type = ((ExCall) value).magicType;

			if (type != Magic.M_CST2REF && type != Magic.M_CST2OBJ)
			{
				unknown = true;
				return;
			}

			addresses = true;
		}
		else if (value instanceof ExAbsCall)
		{
			if (LibraryAddress.forward(value))
				addresses = true;
			else if (!calls.safe(((ExAbsCall) value).dest, ctx))
			{
				unknown = true;
				return;
			}
		}

		if (value instanceof ExBin && ((ExBin) value).op >>> 16 == Ops.S_ASN)
		{
			ExBin assignment = (ExBin) value;

			if (!LibraryConstructor.scalar(assignment.le))
			{
				// Local aliases need a root. Managed destinations retain their own
				// values, but the receiver, index and source still need analysis.
				Expr target = assignment.referenceTarget();

				if (assignment.retainedStore(target, ctx))
					stores = true;
				else if (!(target instanceof ExVar && local(target.getDestVar())))
				{
					unknown = true;
					return;
				}

				if (root(assignment.ri))
					needed = true;
			}
		}

		super.expression(value);
	}

	static void prepare(StBlock body, Context ctx)
	{
		int offset = body.frameOffset;

		if (body.rewind)
		{
			LibraryLifetime.scope(offset, null, null, ctx);
			return;
		}

		LibraryTransferOutput.clear(offset + 48, ctx);

		int restore = ctx.arch.ensureFreeRegs(0, 0, 0, 0);
		int saved = ctx.arch.prepareFreeReg(0, 0, 0, StdTypes.T_PTR);
		int reg = ctx.arch.allocReg();

		int overwrite = -1;
		int count = 0;
		for (Root item = body.carried; item != null; item = item.next)
		{
			if (item.overwritten)
				overwrite = count;

			if (item.var == null)
				LibraryTransferOutput.clear(item.offset, ctx);

			ctx.arch.genLoadVarAddr(reg, ctx.arch.regBase, null, item.offset);
			ctx.arch.genStoreVarVal(ctx.arch.regBase, null, offset + 56 + count * ctx.arch.relocBytes, reg, StdTypes.T_PTR);
			count++;
		}

		ctx.arch.genStoreVarConstVal(ctx.arch.regBase, null, offset + 40, count, StdTypes.T_INT);
		ctx.arch.genStoreVarConstVal(ctx.arch.regBase, null, offset + 44, overwrite, StdTypes.T_INT);
		ctx.arch.deallocRestoreReg(reg, 0, saved);
		ctx.arch.deallocRestoreReg(0, 0, restore);
	}

	static void advance(int offset, Context ctx)
	{
		Mthd method = ((SharedLibrary) ctx.imgOut).arrayHelper("advanceLoop");
		Instruction done = ctx.arch.getUnlinkedInstruction();
		int restore = ctx.arch.ensureFreeRegs(0, 0, 0, 0);
		int saved = ctx.arch.prepareFreeReg(0, 0, 0, StdTypes.T_PTR);
		int reg = ctx.arch.allocReg();

		// Bound the lifetime of pins even when later iterations allocate nothing.
		ctx.arch.genLoadVarVal(reg, ctx.arch.regBase, null, offset, StdTypes.T_PTR);
		ctx.arch.genLoadVarAddr(reg, reg, null, 32);
		ctx.arch.genDecMem(reg, StdTypes.T_INT);
		ctx.arch.genLoadVarVal(reg, reg, null, 0, StdTypes.T_INT);
		ctx.arch.genCondJmp(done, ctx.arch.genCompValToConstVal(reg, 0, StdTypes.T_INT, Ops.C_GT));

		ctx.arch.genLoadVarAddr(reg, ctx.arch.regBase, null, offset);
		ctx.arch.genPush(reg, StdTypes.T_PTR);
		ctx.arch.genCallConst(method, method.parSize);

		ctx.arch.appendInstruction(done);
		ctx.arch.deallocRestoreReg(reg, 0, saved);
		ctx.arch.deallocRestoreReg(0, 0, restore);
	}

	static void call(String name, int offset, Context ctx)
	{
		Mthd method = ((SharedLibrary) ctx.imgOut).arrayHelper(name);
		int restore = ctx.arch.ensureFreeRegs(0, 0, 0, 0);
		int saved = ctx.arch.prepareFreeReg(0, 0, 0, StdTypes.T_PTR);
		int reg = ctx.arch.allocReg();
		ctx.arch.genLoadVarAddr(reg, ctx.arch.regBase, null, offset);
		ctx.arch.genPush(reg, StdTypes.T_PTR);
		ctx.arch.genCallConst(method, method.parSize);
		ctx.arch.deallocRestoreReg(reg, 0, saved);
		ctx.arch.deallocRestoreReg(0, 0, restore);
	}
}
