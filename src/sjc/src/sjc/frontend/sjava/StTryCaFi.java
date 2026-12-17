/* Copyright (C) 2008, 2009, 2010, 2012 Stefan Frenz
 *
 * This file is part of SJC, the Small Java Compiler written by Stefan Frenz.
 *
 * SJC is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * SJC is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with SJC. If not, see <http://www.gnu.org/licenses/>.
 */

package sjc.frontend.sjava;

import sjc.backend.Architecture;
import sjc.backend.Instruction;
import sjc.compbase.*;
import sjc.debug.CodePrinter;

/**
 * StTryCaFi: try-catch-finally block
 *
 * @author S. Frenz
 * @version 121020 fixed method hierarchy
 * version 121016 added support for code printer
 * version 121014 added dummy for code printer
 * version 100526 fixed register saving on cleanup
 * version 100504 extension of StBreakable to support cleanup code generation
 * version 100409 adopted changed TypeRef
 * version 091111 added support for instance final-var-init
 * version 091109 rewriting of var's written state checks
 * version 091021 adopted changed modifier declarations
 * version 091013 adopted changed method signature of genStore*
 * version 091001 adopted changed memory interface
 * version 090724 added support for detailed flow analysis
 * version 090619 adopted changed Architecture
 * version 090508 adopted changes in Stmt
 * version 090507 added flow analysis information
 * version 090208 using genStoreVarConstVal instead of genClearMem
 * version 090207 added copyright notice
 * version 081021 adopted changed Architecture.genComp/genCondJmp
 * version 080616 fixed kill-hints, added support for ctx.noThrowFrames
 * version 080615 added catch-reachable-checking, adopted changed Architecture.throwFrame*
 * version 080610 added throwable-checking
 * version 080603 initial version
 */

public class StTryCaFi extends StBlock
{
	public final static String REGNOTFREE = "registers not clear";
	public final static String UNREACHABLE = "unreachable catch of ";
	
	protected Stmt tryBlock, finallyBlock;
	protected CatchBlock catchBlocks;
	private UnitList runtimeClass;
	private int excFrameOffset, returnOffset;
	private VrblStateList exitState;
	private boolean hasExit;
	private boolean cleanupNeeded;
	private boolean pendingConstructor;
	private boolean abruptFinally;
	private boolean deferExits;
	private PendingExit pendingExits;
	private Thrown tryThrows, catchThrows;
	private Instruction afterAll;
	
	//for description of throw frame, see Architecture
	
	protected StTryCaFi(StBreakable io, StringList ila, int fid, int il, int ic)
	{
		super(io, ila, fid, il, ic);
	}
	
	public void printBreakableStatement(CodePrinter prnt)
	{
		CatchBlock c = catchBlocks;
		prnt.stmtTryStart(tryBlock);
		while (c != null)
		{
			prnt.stmtTryCatch(c.catchVar, c.stmts);
			c = c.nextCatchDecl;
		}
		if (finallyBlock != null)
			prnt.stmtTryFinally(finallyBlock);
	}
	
	protected int innerResolve(int flowCode, Unit unitContext, Mthd mthdContext, Context ctx)
	{
		JMthd mthd;
		TryCaFiContainer myContainer, dummyContainer = null;
		CatchBlock curCatch, cmpCatch;
		Vrbl var;
		int singleRes, globalRes;
		
		//enter ourself in try-container of mthdContext, get exception frame offset
		if (!(mthdContext instanceof JMthd))
		{
			printPos(ctx, "try statement in not-java method is not supported");
			return FA_ERROR;
		}
		mthd = (JMthd) mthdContext;
		if (mthd.freeTryFrames != null)
		{
			myContainer = mthd.freeTryFrames;
			excFrameOffset = myContainer.excFrameOffset;
			dummyContainer = myContainer.nextTryCaFiBlock;
		}
		else
		{
			myContainer = new TryCaFiContainer();
			myContainer.excFrameOffset = excFrameOffset = -(mthdContext.varSize += ctx.arch.throwFrameSize);
		}
		myContainer.stTryCaFi = this;
		myContainer.inCatch = false;
		myContainer.nextTryCaFiBlock = mthd.curTryFrame;
		mthd.curTryFrame = myContainer;
		mthd.freeTryFrames = dummyContainer;
		//check catch-types, required for throwable-checking of blocks
		curCatch = catchBlocks;
		while (curCatch != null)
		{
			var = curCatch.catchVar;
			if (!var.type.resolveType(unitContext, mthdContext, ctx) || !var.checkNameAgainstParam(mthdContext.param, ctx) || !var.checkNameAgainstVrbl(mthdContext.vars, ctx) || !var.enterSize(Vrbl.L_LOCAL, ctx))
				return FA_ERROR;

			if (var.type.param != null)
			{
				var.type.printPos(ctx, "cannot catch type variable ");
				var.type.printType(ctx.out);
				return FA_ERROR;
			}

			if (!var.type.isThrowableType(ctx))
			{
				printPos(ctx, "catch needs throwable type");
				return FA_ERROR;
			}

			cmpCatch = catchBlocks;
			while (cmpCatch != curCatch)
			{
				if (cmpCatch.catchVar.type.qid.unitDest.isParent(var.type.qid.unitDest, ctx))
				{
					curCatch.printPos(ctx, UNREACHABLE);
					ctx.out.print(curCatch.catchVar.type.qid.unitDest.name);
					ctx.out.print(" (already catched)");
					return FA_ERROR;
				}
				cmpCatch = cmpCatch.nextCatchDecl;
			}

			// Exception and Throwable can catch unchecked exceptions even when none are declared.
			if (var.type.qid.unitDest == ctx.excChecked || var.type.qid.unitDest == ctx.excThrowable || !var.type.isCheckedExceptionType(ctx))
				curCatch.isValid = true;

			curCatch.catchVar.type.qid.unitDest.modifier |= Modifier.MA_ACCSSD;
			if (ctx.dynaMem)
				curCatch.importedClass = unitContext.getRefUnit(var.type.qid.unitDest, true);
			var.relOff = excFrameOffset + ctx.arch.throwFrameExcOff;
			var.modifier |= Modifier.MF_ISWRITTEN;
			var.nextVrbl = mthdContext.vars;
			curCatch = curCatch.nextCatchDecl;
		}

		// A catch can be entered before any assignment in the try has taken place.
		VrblStateList preState = ctx.copyVrblListState(mthdContext.vars, mthdContext.checkInitVars);
		exitState = ctx.copyVrblListState(mthdContext.vars, mthdContext.checkInitVars);
		hasExit = false;
		returnOffset = 0;
		tryThrows = catchThrows = null;
		abruptFinally = false;
		breakVars = mthdContext.vars;
		deferExits = finallyBlock != null;

		singleRes = tryBlock.resolve(flowCode, unitContext, mthdContext, ctx);
		globalRes = singleRes & FA_ERROR;
		myContainer.inCatch = true;

		if ((singleRes & FA_NEXT_IS_UNREACHABLE) == 0)
			saveExit();

		ctx.setVrblStatePotential(mthdContext.vars, mthdContext.checkInitVars, preState);

		// A branch that returned or jumped can still have written a blank final.
		for (VrblStateList state = preState; state != null; state = state.next)
			if (state.vrbl.finalWrites != state.finalWrites)
				state.vrbl.modifier = VrblStateList.append(state.vrbl.modifier, Modifier.MF_MAYBEWRITTEN);

		ctx.recycleVrblStatelist(preState);

		VrblStateList catchState = ctx.copyVrblListState(mthdContext.vars, mthdContext.checkInitVars);
		VrblStateList finallyState = finallyBlock == null ? null : ctx.copyVrblListState(mthdContext.vars, mthdContext.checkInitVars);

		curCatch = catchBlocks;
		while (curCatch != null)
		{
			ctx.setVrblListState(mthdContext.vars, mthdContext.checkInitVars, catchState);
			mthdContext.vars = curCatch.catchVar;
			singleRes = curCatch.stmts.resolve(flowCode, unitContext, mthdContext, ctx);
			globalRes |= singleRes & FA_ERROR;
			mthdContext.vars = curCatch.catchVar.nextVrbl;

			if ((singleRes & FA_NEXT_IS_UNREACHABLE) == 0)
				saveExit();

			// Even an abrupt catch can write a final variable before entering finally.
			for (VrblStateList state = finallyState; state != null; state = state.next)
				if (state.vrbl.finalWrites != state.finalWrites || VrblStateList.written(state.vrbl.modifier))
					state.modCopy = VrblStateList.append(state.modCopy, Modifier.MF_MAYBEWRITTEN);

			curCatch = curCatch.nextCatchDecl;
		}

		ctx.recycleVrblStatelist(catchState);
		mthd.curTryFrame = myContainer.nextTryCaFiBlock;

		if (finallyBlock != null)
		{
			ctx.setVrblListState(mthdContext.vars, mthdContext.checkInitVars, finallyState);
			ctx.recycleVrblStatelist(finallyState);

			// Jumps from finally bypass this cleanup and can replace earlier jumps.
			deferExits = false;
			singleRes = finallyBlock.resolve(flowCode, unitContext, mthdContext, ctx);
			globalRes |= singleRes & FA_ERROR;

			if ((singleRes & FA_NEXT_IS_UNREACHABLE) != 0)
			{
				finallyBlock.flowWarn(ctx, "finally block does not end normally");
				abruptFinally = true;
				globalRes |= FA_NEXT_IS_UNREACHABLE;
			}

			if (pendingExits != null && !resolveExits(mthdContext, ctx))
				globalRes |= FA_ERROR;

			ctx.setVrblStateSure(mthdContext.vars, mthdContext.checkInitVars, exitState);
		}
		else
			ctx.setVrblListState(mthdContext.vars, mthdContext.checkInitVars, exitState);

		ctx.recycleVrblStatelist(exitState);
		exitState = null;

		if (!hasExit)
			globalRes |= FA_NEXT_IS_UNREACHABLE;

		globalRes = mergeBreaks(globalRes, mthdContext, ctx);

		//restore exception container of mthdContext
		dummyContainer = myContainer.nextTryCaFiBlock;
		myContainer.nextTryCaFiBlock = mthd.freeTryFrames;
		mthd.freeTryFrames = myContainer;
		mthd.curTryFrame = dummyContainer;

		if (dummyContainer != null)
			dummyContainer.stTryCaFi.recordThrow(this, null, dummyContainer.inCatch);
		else if (pendingConstructor)
			ctx.reified.defer(new CatchValidation(this, mthd));
		else if (!checkExceptions(mthd, null, ctx))
			return FA_ERROR;

		//everything ok, check imports
		if (ctx.dynaMem)
			runtimeClass = unitContext.getRefUnit(ctx.rteDynamicRuntime, true);
		//everything done
		return globalRes;
	}

	private static class PendingExit
	{
		Stmt jump;
		VrblStateList state;
		PendingExit next;
	}

	boolean deferExit(Stmt jump, Mthd mthdContext, Context ctx)
	{
		if (!deferExits)
			return false;

		PendingExit exit = new PendingExit();
		exit.jump = jump;
		exit.state = ctx.copyVrblListState(breakVars, mthdContext.checkInitVars);
		exit.next = pendingExits;
		pendingExits = exit;
		return true;
	}

	private boolean resolveExits(Mthd mthdContext, Context ctx)
	{
		boolean valid = true;
		VrblStateList after = abruptFinally ? null : ctx.copyVrblListState(breakVars, mthdContext.checkInitVars);

		while (pendingExits != null)
		{
			PendingExit exit = pendingExits;
			pendingExits = exit.next;

			if (!abruptFinally)
			{
				// Keep the jump's assignments and include possible writes to final variables.
				ctx.setVrblListState(breakVars, mthdContext.checkInitVars, exit.state);

				for (VrblStateList state = after; state != null; state = state.next)
					state.vrbl.modifier = VrblStateList.append(state.vrbl.modifier, state.modCopy);

				if (exit.jump instanceof StReturn)
				{
					if (!((StReturn) exit.jump).checkReturn(outer, mthdContext, ctx))
						valid = false;
				}
				else
					((StEndLoop) exit.jump).saveExit(outer, mthdContext, ctx);
			}

			ctx.recycleVrblStatelist(exit.state);
		}

		if (!abruptFinally)
		{
			ctx.setVrblListState(breakVars, mthdContext.checkInitVars, after);
			ctx.recycleVrblStatelist(after);
		}

		return valid;
	}

	// Merge paths that fall through the try or a catch.
	private void saveExit()
	{
		for (VrblStateList state = exitState; state != null; state = state.next)
			state.modCopy = hasExit ? VrblStateList.combine(state.modCopy, state.vrbl.modifier) : state.vrbl.modifier & Modifier.MF_WRITE;

		hasExit = true;
	}

	// A return from finally can bypass any register restores after the block.
	int getReturnOffset(Mthd mthd, Context ctx)
	{
		if (finallyBlock == null || returnOffset != 0)
			return returnOffset;

		int type = mthd.retType.getRegType(ctx);
		int size = type == StdTypes.T_PTR ? ctx.arch.relocBytes : type == StdTypes.T_DPTR ? ctx.arch.relocBytes * 2 : TypeRef.getMinSize(type);
		mthd.varSize = (mthd.varSize + size + ctx.arch.stackClearBits) & ~ctx.arch.stackClearBits;
		returnOffset = -mthd.varSize;
		return returnOffset;
	}

	// Try frames are reused before the concrete constructors of new T() are known.
	static TryCaFiContainer snapshot(TryCaFiContainer frame)
	{
		if (frame == null)
			return null;

		TryCaFiContainer copy = new TryCaFiContainer();
		copy.stTryCaFi = frame.stTryCaFi;
		copy.excFrameOffset = frame.excFrameOffset;
		copy.inCatch = frame.inCatch;
		copy.nextTryCaFiBlock = snapshot(frame.nextTryCaFiBlock);
		copy.stTryCaFi.pendingConstructor = true;

		return copy;
	}

	/**
	 * @author Konloch
	 * @since 12/12/2026
	 */
	private static class CatchValidation extends Reified.Validation
	{
		private final StTryCaFi statement;
		private final JMthd method;

		private CatchValidation(StTryCaFi statement, JMthd method)
		{
			this.statement = statement;
			this.method = method;
		}

		@Override
		public boolean validate(Context ctx)
		{
			return statement.checkExceptions(method, null, ctx);
		}
	}

	private static class Thrown
	{
		Token source;
		Unit type;
		Thrown next;
	}

	// Wait for all assignments to catch parameters and all exits from finally.
	void recordThrow(Token source, Unit type, boolean inCatch)
	{
		Thrown entry = new Thrown();
		entry.source = source;
		entry.type = type;
		entry.next = inCatch ? catchThrows : tryThrows;

		if (inCatch)
			catchThrows = entry;
		else
			tryThrows = entry;
	}

	private boolean checkExceptions(JMthd method, TryCaFiContainer parent, Context ctx)
	{
		TryCaFiContainer frame = new TryCaFiContainer();
		frame.stTryCaFi = this;
		frame.nextTryCaFiBlock = parent;

		if (!checkThrows(tryThrows, method, frame, ctx) || !checkCatches(catchBlocks, ctx))
			return false;

		frame.inCatch = true;
		return checkThrows(catchThrows, method, frame, ctx);
	}

	private static boolean checkThrows(Thrown list, JMthd method, TryCaFiContainer frame, Context ctx)
	{
		for (Thrown entry = list; entry != null; entry = entry.next)
		{
			if (entry.source instanceof StTryCaFi)
			{
				if (!((StTryCaFi) entry.source).checkExceptions(method, frame, ctx))
					return false;

				continue;
			}

			if (entry.source instanceof StThrow)
			{
				Expr value = ((StThrow) entry.source).throwVal;
				while (value instanceof ExEnc && ((ExEnc) value).convertTo == null && !((ExEnc) value).identityCast)
					value = ((ExEnc) value).ex;

				if (value.getDestVar() instanceof CatchBlock.Parameter)
				{
					CatchBlock.Parameter param = (CatchBlock.Parameter) value.getDestVar();

					if (!param.assigned)
					{
						for (UnitList type = param.caught; type != null; type = type.next)
							if (!checkThrown(entry.source, type.unit, method, frame, ctx))
								return false;

						continue;
					}
				}
			}

			if (!checkThrown(entry.source, entry.type, method, frame, ctx))
				return false;
		}

		return true;
	}

	private static boolean checkThrown(Token source, Unit type, JMthd method, TryCaFiContainer frame, Context ctx)
	{
		for (TryCaFiContainer block = frame; block != null; block = block.nextTryCaFiBlock)
		{
			StTryCaFi statement = block.stTryCaFi;

			if ((!block.inCatch && statement.handlesThrowable(type, ctx)) || statement.abruptFinally)
				return true;
		}

		return method.handlesThrowable(source, type, ctx);
	}

	private static boolean checkCatches(CatchBlock curCatch, Context ctx)
	{
		while (curCatch != null)
		{
			if (!curCatch.isValid)
			{
				curCatch.printPos(ctx, UNREACHABLE);
				ctx.out.print(curCatch.catchVar.type.qid.unitDest.name);
				ctx.out.print(" (never thrown)");
				return false;
			}

			curCatch = curCatch.nextCatchDecl;
		}

		return true;
	}
	
	private boolean handlesThrowable(Unit thrown, Context ctx)
	{
		boolean handled = false;
		for (CatchBlock curCatch = catchBlocks; curCatch != null; curCatch = curCatch.nextCatchDecl)
		{
			Unit caught = curCatch.catchVar.type.qid.unitDest;
			boolean handles = caught.isParent(thrown, ctx);

			if (!handles && !thrown.isParent(caught, ctx))
				continue;

			curCatch.isValid = true;

			// Later supertypes are legal, but only the first matching catch receives this exception.
			if (handled)
				continue;

			if (curCatch.catchVar instanceof CatchBlock.Parameter)
				((CatchBlock.Parameter) curCatch.catchVar).add(handles ? thrown : caught);

			handled = handles;
		}

		return handled;
	}
	
	protected void genOutput(Context ctx)
	{
		Instruction catchListStart, finallyStart;
		CatchBlock curCatch;
		int regExc, regRes, id, condHnd;

		afterAll = ctx.arch.getUnlinkedInstruction();

		if (ctx.noThrowFrames)
		{ //code-optimized skipping of catch-blocks
			breakDest = finallyBlock == null ? afterAll : ctx.arch.getUnlinkedInstruction();
			cleanupNeeded = true;
			tryBlock.genOutput(ctx);
			cleanupNeeded = false;
			ctx.arch.appendInstruction(breakDest);

			if (finallyBlock != null)
			{
				breakDest = afterAll;
				finallyBlock.genOutput(ctx);
				ctx.arch.appendInstruction(breakDest);
			}
		}
		else
		{ //normal and Java-conforming code
			id = ctx.arch.insertFlowHint(Architecture.F_BLOCKSTART, 0);
			ctx.arch.insertFlowHint(Architecture.F_TRYSTART, id);
			catchListStart = ctx.arch.getUnlinkedInstruction();
			breakDest = finallyStart = ctx.arch.getUnlinkedInstruction();
			if ((regRes = buildGlobalAddress(ctx)) == 0)
				return;
			ctx.arch.genThrowFrameBuild(regRes, catchListStart, excFrameOffset);
			ctx.arch.deallocRestoreReg(regRes, 0, 0);
			cleanupNeeded = true;
			tryBlock.genOutput(ctx);
			if (catchBlocks != null)
			{
				ctx.arch.genJmp(finallyStart);
				ctx.arch.insertFlowHint(Architecture.F_CONDSTART, id);
				ctx.arch.appendInstruction(catchListStart);
				curCatch = catchBlocks;
				while (curCatch != null)
				{
					curCatch.stIns = ctx.arch.getUnlinkedInstruction();
					if (ctx.arch.prepareFreeReg(0, 0, 0, StdTypes.T_BOOL) != 0)
					{
						compErr(ctx, REGNOTFREE);
						return;
					}
					regRes = ctx.arch.allocReg();
					if (ctx.arch.prepareFreeReg(0, 0, regRes, StdTypes.T_PTR) != 0)
					{
						compErr(ctx, REGNOTFREE);
						return;
					}
					regExc = ctx.arch.allocReg();
					ctx.arch.genLoadVarVal(regExc, ctx.arch.regBase, null, excFrameOffset + ctx.arch.throwFrameExcOff, StdTypes.T_PTR);
					ExCheckType.genIsType(regRes, regExc, false, curCatch.catchVar.type, ExCheckType.C_ISINST, runtimeClass, curCatch.importedClass, ctx);
					ctx.arch.deallocRestoreReg(regExc, regRes, 0);
					condHnd = ctx.arch.genCompValToConstVal(regRes, 0, StdTypes.T_BOOL, Ops.C_NE);
					ctx.arch.deallocRestoreReg(regRes, 0, 0);
					ctx.arch.genCondJmp(curCatch.stIns, condHnd);
					curCatch = curCatch.nextCatchDecl;
				}
				ctx.arch.genJmp(finallyStart);

				// A labelled break from a catch completes it just like falling through.
				breakDest = finallyBlock == null ? afterAll : ctx.arch.getUnlinkedInstruction();
				curCatch = catchBlocks;
				while (curCatch != null)
				{
					ctx.arch.insertFlowHint(Architecture.F_CAFISTART, id);
					ctx.arch.appendInstruction(curCatch.stIns);
					curCatch.stIns = null;
					cleanupNeeded = finallyBlock != null;

					if (finallyBlock == null)
					{
						if (!resetFrame(ctx))
							return;
					}
					else
						ctx.arch.genThrowFrameUpdate(catchListStart, finallyStart, excFrameOffset);

					curCatch.stmts.genOutput(ctx);
					ctx.arch.genJmp(breakDest);
					curCatch = curCatch.nextCatchDecl;
				}

				if (finallyBlock != null)
				{
					ctx.arch.appendInstruction(breakDest);
					ctx.arch.genStoreVarConstVal(ctx.arch.regBase, null, excFrameOffset + ctx.arch.throwFrameExcOff, 0, StdTypes.T_PTR);
				}
			}
			else
				ctx.arch.appendInstruction(catchListStart); //dummy-insert, ease conditions above
			ctx.arch.appendInstruction(finallyStart);
			breakDest = afterAll;
			cleanupNeeded = false;
			ctx.arch.insertFlowHint(Architecture.F_CAFISTART, id);
			if (!resetFrame(ctx))
				return;
			if (finallyBlock != null)
				finallyBlock.genOutput(ctx);
			if (ctx.arch.prepareFreeReg(0, 0, 0, StdTypes.T_PTR) != 0)
			{
				compErr(ctx, REGNOTFREE);
				return;
			}
			regExc = ctx.arch.allocReg();
			ctx.arch.genLoadVarVal(regExc, ctx.arch.regBase, null, excFrameOffset + ctx.arch.throwFrameExcOff, StdTypes.T_PTR);
			condHnd = ctx.arch.genCompPtrToNull(regExc, Ops.C_EQ);
			ctx.arch.insertKillHint(regExc);
			ctx.arch.genCondJmp(afterAll, condHnd);
			StThrow.genThrow(regExc, runtimeClass, ctx);
			ctx.arch.deallocRestoreReg(regExc, 0, 0);
			ctx.arch.appendInstruction(afterAll);
			ctx.arch.insertFlowHint(Architecture.F_BLOCKEND, id);
		}

		breakDest = afterAll = null;
	}
	
	protected void innerGenOutputCleanup(Context ctx)
	{
		if (!cleanupNeeded)
			return;

		int restore = ctx.arch.ensureFreeRegs(0, 0, 0, 0);

		if (!ctx.noThrowFrames && !resetFrame(ctx))
			return;

		if (finallyBlock != null)
		{
			Instruction saved = breakDest;
			breakDest = afterAll;
			cleanupNeeded = false;
			finallyBlock.genOutput(ctx);
			cleanupNeeded = true;
			breakDest = saved;
		}

		ctx.arch.deallocRestoreReg(0, 0, restore);
	}

	private boolean resetFrame(Context ctx)
	{
		int reg = buildGlobalAddress(ctx);
		if (reg == 0)
			return false;
		ctx.arch.genThrowFrameReset(reg, excFrameOffset);
		ctx.arch.deallocRestoreReg(reg, 0, 0);
		return true;
	}
	
	private int buildGlobalAddress(Context ctx)
	{
		int regRes, regUnit;
		if (ctx.arch.prepareFreeReg(0, 0, 0, StdTypes.T_PTR) != 0)
		{
			compErr(ctx, REGNOTFREE);
			return 0;
		}
		regRes = ctx.arch.allocReg();
		if (ctx.dynaMem)
		{
			if (ctx.arch.prepareFreeReg(0, 0, regRes, StdTypes.T_PTR) != 0)
			{
				compErr(ctx, REGNOTFREE);
				return 0;
			}
			regUnit = ctx.arch.allocReg();
			ctx.arch.genLoadUnitContext(regUnit, runtimeClass.relOff);
			ctx.arch.genLoadVarAddr(regRes, regUnit, null, ctx.rteThrowFrame);
			ctx.arch.deallocRestoreReg(regUnit, regRes, 0);
		}
		else
			ctx.arch.genLoadVarAddr(regRes, 0, !ctx.embedded ? ctx.rteDynamicRuntime.outputLocation : ctx.ramLoc, ctx.rteThrowFrame);
		return regRes;
	}
}
