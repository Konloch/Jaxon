/*
 * Copyright (C) 2026 Konloch
 *
 * This file is part of the Jaxon project.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package sjc.frontend.sjava;

import sjc.backend.arm.ARM64;
import sjc.compbase.*;
import sjc.frontend.ExVal;
import sjc.output.SharedLibrary;

/**
 * @author Konloch
 * @date 12/17/2026
 */
public class StaticInitialization
{
	public static boolean prepare(Context ctx, UnitList units)
	{
		if (ctx.staticInitMthds == null)
			return true;

		// Kernels use MAGIC.doStaticInit() to register classes before their first use.
		if (ctx.targetPlatform != null && ctx.targetPlatform.equals("baremetal"))
			return true;

		// Run each initializer at its first active use, including recursive initialization.
		for (UnitList entry = units; entry != null; entry = entry.next)
			if (!prepare(entry.unit, ctx))
				return false;

		ctx.staticInitMthds = null;
		return true;
	}

	private static boolean prepare(Unit owner, Context ctx)
	{
		if (!(owner instanceof Clss || owner instanceof Intf) || owner.initGuard != null)
			return true;

		// Initializing an interface does not initialize its superinterfaces.
		Unit parent = owner instanceof Clss && owner.extsID != null ? owner.extsID.unitDest : null;

		if (parent != null && !prepare(parent, ctx))
			return false;

		JMthd method = (JMthd) owner.initStat;

		// A subclass without a block still has to initialize its superclass.
		if (method.block == null && (parent == null || parent.initGuard == null))
			return true;

		Vrbl guard = new Vrbl("<initialized>", Modifier.M_PRIV | Modifier.M_STAT | Modifier.MF_ISWRITTEN, method.fileID, method.line, method.col);
		guard.owner = owner;
		guard.type = ctx.intType;

		if (!guard.enterSize(Vrbl.L_UNIT, ctx))
			return false;

		owner.initGuard = guard;

		if (owner.vars == null)
			owner.vars = guard;
		else
		{
			Vrbl last = owner.vars;
			while (last.nextVrbl != null)
				last = last.nextVrbl;

			last.nextVrbl = guard;
		}

		method.name = Unit.STATICMTHDNAME;
		method.retType = new TypeRef(method.fileID, method.line, method.col);
		method.retType.baseType = StdTypes.T_VOID;
		method.marker = (method.marker & ~Marks.K_FINL) | Marks.K_NINL;
		method.modifier |= Modifier.MA_ACCSSD | Modifier.M_NDCODE;

		if (parent != null && parent.initGuard != null)
			method.addCall(parent.initStat);

		if (!guardInitializer(method, guard, parent, ctx))
			return false;

		// Interface methods have dispatch slots. The initializer is a direct call only.
		if (owner instanceof Clss)
		{
			method.nextMthd = owner.mthds;
			owner.mthds = method;
		}
		else
			method.nextMthd = null;

		return true;
	}

	private static boolean guardInitializer(JMthd method, Vrbl guard, Unit parent, Context ctx)
	{
		// Library initializers have no application exception runtime.
		Unit helper = ctx.imgOut instanceof SharedLibrary || ctx.noThrowFrames || ctx.excThrowable == null ? null : ctx.rte.searchUnit("ClassInitialization");
		Body body = new Body(method, parent, ctx);
		StBlock start = new StBlock(null, null, method.fileID, method.line, method.col);
		StIf first = check(guard, 0, start);
		start.stmts = store(guard, 1);

		// Recursive access sees the fields already assigned. Only a failed attempt blocks later reads.
		if (helper == null)
			start.stmts.nextStmt = body;
		else
		{
			StTryCaFi attempt = new StTryCaFi(start, null, method.fileID, method.line, method.col);
			attempt.tryBlock = body;
			start.stmts.nextStmt = attempt;

			CatchBlock handler = new CatchBlock(method.fileID, method.line, method.col);
			handler.catchVar = new Vrbl("<cause>", 0, method.fileID, method.line, method.col);
			handler.catchVar.type = new TypeRef(method.fileID, method.line, method.col);
			handler.catchVar.type.baseType = StdTypes.T_QID;
			handler.catchVar.type.qid = ctx.excThrowable.getQIDTo();
			attempt.catchBlocks = handler;

			StBlock failed = new StBlock(attempt, null, method.fileID, method.line, method.col);
			failed.stmts = store(guard, 2);
			failed.stmts.nextStmt = failure(helper, new ExVar(handler.catchVar.name, method.fileID, method.line, method.col));
			handler.stmts = failed;

			ExVal nil = new ExVal(method.fileID, method.line, method.col);
			nil.baseType = StdTypes.T_NULL;
			first.faStmt = check(guard, 2, failure(helper, nil));

			// The outer catch must not reuse a frame inside the already resolved body.
			method.freeTryFrames = null;
			ctx.throwUsed = true;
		}

		method.block = new StBlock(null, null, method.fileID, method.line, method.col);
		method.block.stmts = first;

		if (ctx.imgOut instanceof SharedLibrary)
		{
			// Recursive calls see state 1. Other threads wait until the fields are published.
			StSync sync = new StSync(method.block, StSync.SYNC_CLSS, method.fileID, method.line, method.col);
			sync.syncBlock = new StBlock(sync, null, method.fileID, method.line, method.col);
			sync.syncBlock.stmts = first;
			body.nextStmt = new Barrier(method);
			body.nextStmt.nextStmt = store(guard, 3);

			StIf pending = new StIf(method.fileID, method.line, method.col);
			pending.cond = state(guard, Ops.S_CMP << 16 | Ops.C_NE, 3);
			pending.trStmt = sync;
			pending.nextStmt = new Barrier(method);
			method.block.stmts = pending;
		}

		return (method.block.resolve(0, method.owner, method, ctx) & Stmt.FA_ERROR) == 0;
	}

	private static class Barrier extends StEmpty
	{
		Barrier(JMthd method)
		{
			super(method.fileID, method.line, method.col);
			synthetic = true;
		}

		@Override
		protected void innerGenOutput(Context ctx)
		{
			if (ctx.arch instanceof ARM64)
				((ARM64) ctx.arch).libraryBarrier();
		}
	}

	private static ExBin state(Vrbl guard, int operator, int value)
	{
		ExVal number = new ExVal(guard.fileID, guard.line, guard.col);
		number.baseType = StdTypes.T_INT;
		number.intValue = value;

		ExBin expression = new ExBin(operator, operator == (Ops.S_ASN << 16) ? 1 : 8, guard.fileID, guard.line, guard.col);
		expression.le = new ExVar(guard.name, guard.fileID, guard.line, guard.col);
		expression.ri = number;
		return expression;
	}

	private static StIf check(Vrbl guard, int value, Stmt action)
	{
		StIf check = new StIf(guard.fileID, guard.line, guard.col);
		check.cond = state(guard, Ops.S_CMP << 16 | Ops.C_EQ, value);
		check.trStmt = action;
		return check;
	}

	private static StExpr store(Vrbl guard, int value)
	{
		StExpr store = new StExpr(guard.fileID, guard.line, guard.col);
		store.ex = state(guard, Ops.S_ASN << 16, value);
		return store;
	}

	private static StExpr failure(Unit helper, Expr cause)
	{
		ExVar owner = new ExVar(helper.name, cause.fileID, cause.line, cause.col);
		owner.baseType = StdTypes.T_DESC;
		owner.qid = helper.getQIDTo();

		ExCall call = new ExCall(cause.fileID, cause.line, cause.col);
		call.id = "fail";
		call.par = new FilledParam(cause, cause.fileID, cause.line, cause.col);

		ExDeRef access = new ExDeRef(cause.fileID, cause.line, cause.col);
		access.le = new Boxing.Operand(owner);
		access.ri = call;

		StExpr statement = new StExpr(cause.fileID, cause.line, cause.col);
		statement.ex = access;
		return statement;
	}

	private static class Body extends StEmpty
	{
		private final StBlock block;
		private final Unit parent;
		private final UnitList imported;

		Body(JMthd method, Unit parent, Context ctx)
		{
			super(method.fileID, method.line, method.col);
			synthetic = true;

			block = method.block;
			this.parent = parent;
			imported = ctx.dynaMem && parent != null && parent.initGuard != null ? method.owner.getRefUnit(parent, true) : null;
		}

		@Override
		protected void genOutput(Context ctx)
		{
			if (parent != null && parent.initGuard != null)
				parent.genInitCall(0, imported, ctx);

			if (block != null)
				block.genOutput(ctx);
		}
	}
}
