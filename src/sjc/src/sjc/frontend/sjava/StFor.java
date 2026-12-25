/* Copyright (C) 2005, 2006, 2007, 2008, 2009, 2010, 2012 Stefan Frenz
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
import sjc.backend.arm.ARM7;
import sjc.compbase.*;
import sjc.debug.CodePrinter;
import sjc.frontend.ExVal;
import sjc.output.SharedLibrary;

/**
 * StFor: for-loop
 *
 * @author S. Frenz
 * @version 121029 added support for multiple init-/lupd-statements in call to code printer
 * version 121017 added code printer support for labels
 * version 120923 added support for code printer
 * version 101015 adopted changed Expr
 * version 100924 fixed loop flow check
 * version 100922 added F_LOOPEND
 * version 100826 added null-check for loop-update-statement in nested endless loops
 * version 100823 optimized innerGenOutput, added F_CONDEND flowhint
 * version 100411 extension of new parent StLoop
 * version 091111 added support for instance final-var-init
 * version 091109 rewriting of var's written state checks
 * version 091103 added source hint for condition calculation and loop update
 * version 091102 adopted changed Stmt
 * version 091021 adopted changed modifier declarations
 * version 091005 adopted changed Expr
 * version 090809 fixed flow analysis for cond==null
 * version 090724 added flow detailed analysis
 * version 090817 adopted changed Expr
 * version 090508 adopted changes in Stmt
 * version 090506 added flow analysis information
 * version 090207 added copyright notice
 * version 080610 removed conversion to JMthd as it is no longer required
 * version 080508 added flow hints
 * version 070913 made init and lupd of type Stmt, added support for spread local variable declaration
 * version 070909 optimized signature of Expr.resolve, fixed position of contDest, adopted changes in StBreakable
 * version 070908 optimized signature of Stmt.resolve
 * version 070114 reduced access level where possible
 * version 070111 adapted change in printPos and compErr
 * version 061229 removed access to firstInstr
 * version 061203 optimized calls to printPos and compErr
 * version 061128 added support for expression lists
 * version 060607 initial version
 */

public class StFor extends StLoop
{
	protected Stmt init, lupd;
	protected Expr cond;
	Instruction scanDest;
	private Stmt[] furtherInit, furtherLupd;
	private boolean reachesUpdate;
	private int boundOffset;
	private boolean fill;
	private boolean vectorize;
	
	protected StFor(StBreakable io, StringList ila, int fid, int il, int ic)
	{
		super(io, ila, fid, il, ic);
	}
	
	public void printBreakableStatement(CodePrinter prnt)
	{
		if (furtherInit == null && init != null && init.nextStmt != null)
			furtherInit = getStmtArray(init.nextStmt);
		if (furtherLupd == null && lupd != null && lupd.nextStmt != null)
			furtherLupd = getStmtArray(lupd.nextStmt);
		prnt.stmtFor(init, furtherInit, lupd, furtherLupd, cond, loStmt);
	}
	
	protected int innerResolve(int flowCode, Unit unitContext, Mthd mthdContext, Context ctx)
	{
		Stmt jel;
		Vrbl oldVarState;
		
		oldVarState = mthdContext.vars;
		jel = init;
		while (jel != null)
		{
			if ((jel.resolve(flowCode, unitContext, mthdContext, ctx) & FA_ERROR) != 0)
				return FA_ERROR; //init-stmts may not change flow

			jel = jel.nextStmt;
		}

		VrblStateList preState = enterLoop(mthdContext, ctx);

		if (cond != null)
		{
			Condition condition = new Condition(mthdContext, ctx);
			cond = condition.resolve(cond, false, unitContext, getExprFromStmtFlowCode(flowCode));

			if (cond == null)
				return FA_ERROR;

			if (!cond.isBoolType())
			{
				printPos(ctx, "need boolean type in for-condition");
				return FA_ERROR;
			}

			if (cond.calcConstantType(ctx) == StdTypes.T_INT)
			{
				if (cond.getConstIntValue(ctx) == 0)
				{
					loStmt.printPos(ctx, ERR_UNREACHABLE_CODE);
					return FA_ERROR;
				}
			}
			else
				saveLoopExit(mthdContext, ctx);

			condition.restore();
		}

		flowCode = resolveBody(flowCode, unitContext, mthdContext, ctx);

		if ((flowCode & FA_ERROR) != 0)
			return FA_ERROR;

		reachesUpdate = (flowCode & FA_NEXT_IS_UNREACHABLE) == 0;

		if (!reachesUpdate && lupd != null)
			Condition.markImpossible(preState, false);

		jel = lupd;
		while (jel != null)
		{
			if ((jel.resolve(reachesUpdate ? flowCode : FA_DEAD_CODE, unitContext, mthdContext, ctx) & FA_ERROR) != 0)
				return FA_ERROR; //update-stmts may not change flow

			jel = jel.nextStmt;
		}

		flowCode = finishLoop(flowCode, preState, mthdContext, ctx);
		mthdContext.vars = oldVarState;

		boundOffset = 0;
		vectorize = (ctx.arch.supportsVectorLoops() || ctx.arch.supportsPrimitiveCopy()) && reachesUpdate && !ctx.debugCode && !ctx.indirScalars && !ctx.globalProfiling &&
				!ctx.globalStackExtreme && !(ctx.imgOut instanceof SharedLibrary) &&
				(mthdContext.marker & (Marks.K_NOPT | Marks.K_NINL | Marks.K_INTR | Marks.K_NTCB | Marks.K_PROF | Marks.K_SEPC)) == 0;

		fill = reachesUpdate && (mthdContext.marker & Marks.K_NOPT) == 0 && ctx.arch instanceof ARM7 &&
				!ctx.doBoundCheck && !ctx.runtimeNull && !ctx.indirScalars && intFill(oldVarState);

		if (!fill && reachesUpdate && (mthdContext.marker & Marks.K_NOPT) == 0 &&
				(ctx.doBoundCheck && countedArray(oldVarState, ctx) || invariantBound(ctx)))
		{
			mthdContext.varSize = (mthdContext.varSize + 4 + ctx.arch.stackClearBits) & ~ctx.arch.stackClearBits;
			boundOffset = -mthdContext.varSize;
		}

		return flowCode;
	}

	// for (int i = 0; i < length; i++) array[index++] = value;
	private boolean intFill(Vrbl oldVarState)
	{
		if (!(init instanceof StVrbl) || init.nextStmt != null || !(cond instanceof ExBin) || !(lupd instanceof StExpr) || lupd.nextStmt != null)
			return false;

		Vrbl counter = ((StVrbl) init).varList;
		if (counter.nextVrbl != oldVarState || !counter.type.isIntType() || !(counter.init instanceof ExVal) || !counter.init.isConstZero())
			return false;

		ExBin test = (ExBin) cond;
		if (test.op != (Ops.S_CMP << 16 | Ops.C_LW) || !(test.le instanceof ExVar) || test.le.getDestVar() != counter ||
				!(test.ri instanceof ExVar) || !((ExVar) test.ri).isFrameOperand(StdTypes.T_INT) || test.ri.getDestVar() == counter)
			return false;

		Expr update = ((StExpr) lupd).ex;
		if (!(update instanceof ExPrePst) || ((ExPrePst) update).op != (Ops.S_PFX << 16 | Ops.P_INC) ||
				!(((ExPrePst) update).ex instanceof ExVar) || ((ExPrePst) update).ex.getDestVar() != counter)
			return false;

		Stmt body = loStmt instanceof StBlock ? ((StBlock) loStmt).stmts : loStmt;
		if (!(body instanceof StExpr) || body.nextStmt != null || !(((StExpr) body).ex instanceof ExBin))
			return false;

		ExBin store = (ExBin) ((StExpr) body).ex;
		if (store.op >>> 16 != Ops.S_ASN || !(store.le instanceof ExDeArray) || !store.le.isIntType() ||
				!(store.ri instanceof ExVar) || !((ExVar) store.ri).isFrameOperand(StdTypes.T_INT) || store.ri.getDestVar() == counter)
			return false;

		ExDeArray element = (ExDeArray) store.le;
		if (!(element.le instanceof ExVar) || element.le.typeSpecial != TypeRef.S_NOSPECIAL || element.le.arrDim != 1 ||
				!(element.ind instanceof ExPrePst) || element.le.getDestVar() == null ||
				!element.le.isAddrOnStack() && (element.le.getDestVar().modifier & (Modifier.M_FIN | Modifier.M_VOLAT)) != Modifier.M_FIN)
			return false;

		ExPrePst index = (ExPrePst) element.ind;
		if (index.pre || index.op != (Ops.S_PFX << 16 | Ops.P_INC) || !(index.ex instanceof ExVar) || !((ExVar) index.ex).isFrameOperand(StdTypes.T_INT))
			return false;

		AccVar written = index.ex.getDestVar();
		return written != counter && written != store.ri.getDestVar() && written != test.ri.getDestVar();
	}

	private boolean countedArray(Vrbl oldVarState, Context ctx)
	{
		if (!(init instanceof StVrbl) || init.nextStmt != null || !(cond instanceof ExBin) || !(lupd instanceof StExpr) || lupd.nextStmt != null)
			return false;

		Vrbl counter = ((StVrbl) init).varList;
		if (counter.nextVrbl != oldVarState || !counter.type.isIntType() || !(counter.init instanceof ExVal) || !counter.init.isConstZero())
			return false;

		ExBin test = (ExBin) cond;
		if (test.op != (Ops.S_CMP << 16 | Ops.C_LW) || !(test.le instanceof ExVar) || test.le.getDestVar() != counter || !(test.ri instanceof ExDeRef))
			return false;

		ExDeRef length = (ExDeRef) test.ri;
		if (!(length.le instanceof ExVar) || !length.le.isAddrOnStack() || ((ExVar) length.le).bufferLength != null ||
				length.le.arrDim != 1 || length.le.typeSpecial != TypeRef.S_NOSPECIAL || !(length.ri instanceof ExVar))
			return false;

		AccVar field = length.ri.getDestVar();
		if (field == null || field.owner != ctx.rteSArray || !field.name.equals("length") || !field.type.isIntType() ||
				(field.modifier & (Modifier.M_STAT | Modifier.M_VOLAT)) != 0)
			return false;

		Expr update = ((StExpr) lupd).ex;
		if (!(update instanceof ExPrePst) || ((ExPrePst) update).op != (Ops.S_PFX << 16 | Ops.P_INC) ||
				!(((ExPrePst) update).ex instanceof ExVar) || ((ExPrePst) update).ex.getDestVar() != counter)
			return false;

		// A single primitive assignment cannot change the array reference, index or length through a call or alias.
		Stmt body = loStmt instanceof StBlock ? ((StBlock) loStmt).stmts : loStmt;
		if (!(body instanceof StExpr) || body.nextStmt != null || !(((StExpr) body).ex instanceof ExBin))
			return false;

		ExBin assignment = (ExBin) ((StExpr) body).ex;
		int op = assignment.op >>> 16;
		if (op != Ops.S_ASN && op != Ops.S_ASNARI)
			return false;

		Expr access;
		if (assignment.le instanceof ExVar && ((ExVar) assignment.le).isFrameOperand(StdTypes.T_INT) && assignment.le.getDestVar() != counter)
			access = assignment.ri;
		else if (assignment.le instanceof ExDeArray && assignment.le.isIntType() &&
				(assignment.ri instanceof ExVal || assignment.ri instanceof ExVar && ((ExVar) assignment.ri).isFrameOperand(StdTypes.T_INT)))
			access = assignment.le;
		else
			return false;

		while (access instanceof ExEnc)
			access = ((ExEnc) access).ex;

		if (!(access instanceof ExDeArray) || access.baseType < StdTypes.T_BYTE || access.baseType > StdTypes.T_INT)
			return false;

		ExDeArray element = (ExDeArray) access;
		if (!(element.le instanceof ExVar) || element.le.getDestVar() != length.le.getDestVar() ||
				!(element.ind instanceof ExVar) || element.ind.getDestVar() != counter)
			return false;

		element.countedElement = true;
		return true;
	}

	private boolean invariantBound(Context ctx)
	{
		if (!(cond instanceof ExBin) || !(lupd instanceof StExpr) || lupd.nextStmt != null)
			return false;

		ExBin test = (ExBin) cond;

		if (test.op >>> 16 != Ops.S_CMP || !(test.le instanceof ExVar) || !((ExVar) test.le).isFrameOperand(StdTypes.T_INT))
			return false;

		Expr bound = test.ri;
		while (bound instanceof ExEnc && ((ExEnc) bound).convertTo == null)
			bound = ((ExEnc) bound).ex;

		if (!(bound instanceof ExBin) || bound.calcConstantType(ctx) != 0)
			return false;

		Expr update = ((StExpr) lupd).ex;

		if (!(update instanceof ExPrePst) || !(((ExPrePst) update).ex instanceof ExVar) ||
				((ExPrePst) update).ex.getDestVar() != test.le.getDestVar() || !pureInt(bound, test.le.getDestVar(), 0, ctx))
			return false;

		// Every write must target a frame slot outside the bound. Reject calls and indirect accesses.
		Stmt body = loStmt instanceof StBlock ? ((StBlock) loStmt).stmts : loStmt;

		// A try statement keeps its body and cleanup outside the ordinary statement list.
		if (body == null || loStmt instanceof StTryCaFi)
			return false;

		for (Stmt stmt = body; stmt != null; stmt = stmt.nextStmt)
		{
			if (!(stmt instanceof StExpr) || !(((StExpr) stmt).ex instanceof ExBin))
				return false;

			ExBin assignment = (ExBin) ((StExpr) stmt).ex;
			int op = assignment.op >>> 16;

			if (op != Ops.S_ASN && op != Ops.S_ASNARI && op != Ops.S_ASNBSH)
				return false;

			if (op != Ops.S_ASN && !directOperation(assignment.op & 0xFFFF, ctx))
				return false;

			if (!(assignment.le instanceof ExVar) || !((ExVar) assignment.le).isFrameOperand(StdTypes.T_INT) ||
					!pureInt(assignment.ri, null, 0, ctx) || !pureInt(bound, assignment.le.getDestVar(), 0, ctx))
				return false;
		}

		return true;
	}

	private boolean pureInt(Expr value, AccVar written, int depth, Context ctx)
	{
		while (value instanceof ExEnc && ((ExEnc) value).convertTo == null)
			value = ((ExEnc) value).ex;

		if (!value.isIntType())
			return false;

		if (value instanceof ExVar)
			return ((ExVar) value).isFrameOperand(StdTypes.T_INT) && value.getDestVar() != written;

		if (value instanceof ExVal)
			return true;

		// Bound the work per statement and leave trapping arithmetic in its original position.
		if (!(value instanceof ExBin) || depth >= 8)
			return false;

		ExBin binary = (ExBin) value;
		int op = binary.op >>> 16;

		if (op != Ops.S_ARI && op != Ops.S_BSH || !directOperation(binary.op & 0xFFFF, ctx))
			return false;

		return pureInt(binary.le, written, depth + 1, ctx) && pureInt(binary.ri, written, depth + 1, ctx);
	}

	private boolean directOperation(int operation, Context ctx)
	{
		return operation != Ops.A_DIV && operation != Ops.A_MOD && (ctx.arch.binAriCall[StdTypes.T_INT] & (1 << (operation - Ops.MSKBSE))) == 0;
	}

	private void storeBound(Context ctx)
	{
		int restore = ctx.arch.prepareFreeReg(0, 0, 0, StdTypes.T_INT);
		int reg = ctx.arch.allocReg();
		((ExBin) cond).ri.genOutputVal(reg, ctx);
		ctx.arch.genStoreVarVal(ctx.arch.regBase, null, boundOffset, reg, StdTypes.T_INT);
		ctx.arch.deallocRestoreReg(reg, 0, restore);
	}

	private void compareBound(Instruction loopDest, Context ctx)
	{
		ExBin test = (ExBin) cond;
		int restore = ctx.arch.prepareFreeReg(0, 0, 0, StdTypes.T_INT);
		int index = ctx.arch.allocReg();
		test.le.genOutputVal(index, ctx);

		int restoreBound = ctx.arch.prepareFreeReg(index, 0, 0, StdTypes.T_INT);
		int bound = ctx.arch.allocReg();
		ctx.arch.genLoadVarVal(bound, ctx.arch.regBase, null, boundOffset, StdTypes.T_INT);
		int condition = ctx.arch.genComp(index, bound, StdTypes.T_INT, test.op & 0xFFFF);
		ctx.arch.deallocRestoreReg(bound, 0, restoreBound);
		ctx.arch.deallocRestoreReg(index, 0, restore);
		ctx.arch.genCondJmp(loopDest, condition);
	}
	
	protected void innerGenOutput(Context ctx)
	{
		if (fill)
		{
			Stmt body = loStmt instanceof StBlock ? ((StBlock) loStmt).stmts : loStmt;
			ExBin store = (ExBin) ((StExpr) body).ex;
			ExDeArray element = (ExDeArray) store.le;
			if (((ARM7) ctx.arch).genIntFill(element.le, ((ExPrePst) element.ind).ex, ((ExBin) cond).ri, store.ri))
				return;
		}

		boolean check = cond != null && cond.calcConstantType(ctx) != StdTypes.T_INT;
		Instruction loopDest = ctx.arch.getUnlinkedInstruction();
		Instruction condDest = null;
		breakDest = ctx.arch.getUnlinkedInstruction();
		int id = ctx.arch.insertFlowHint(Architecture.F_BLOCKSTART, 0);

		if (!reachesUpdate)
			contDest = breakDest;
		else if (lupd == null && !check)
			contDest = loopDest;
		else
			contDest = ctx.arch.getUnlinkedInstruction();

		Stmt jel = init;
		while (jel != null)
		{
			jel.genOutput(ctx);
			jel = jel.nextStmt;
		}

		if (reachesUpdate && check)
		{
			if (boundOffset != 0)
				storeBound(ctx);
			else if (vectorize)
				Vectorizer.generate(this, ctx);

			condDest = ctx.arch.getUnlinkedInstruction();
			ctx.arch.genJmp(condDest);
		}

		ctx.arch.insertFlowHint(Architecture.F_LOOPSTART, id);

		if (!reachesUpdate && check)
		{
			ctx.arch.insertFlowHint(Architecture.F_CONDSTART, id);
			ctx.arch.insertSourceHint(cond);
			cond.genOutputCondJmp(breakDest, false, loopDest, ctx);
			ctx.arch.insertFlowHint(Architecture.F_CONDEND, id);
		}

		ctx.arch.appendInstruction(loopDest);
		scanDest = loopDest;
		loStmt.genOutput(ctx);

		if (reachesUpdate)
		{
			if (contDest != loopDest)
				ctx.arch.appendInstruction(contDest);

			jel = lupd;
			while (jel != null)
			{
				jel.genOutput(ctx);
				jel = jel.nextStmt;
			}
		}

		if (condDest != null)
		{
			ctx.arch.insertFlowHint(Architecture.F_CONDSTART, id);
			ctx.arch.appendInstruction(condDest);
			ctx.arch.insertSourceHint(cond);

			if (boundOffset != 0)
				compareBound(loopDest, ctx);
			else
				cond.genOutputCondJmp(scanDest, true, breakDest, ctx);

			ctx.arch.insertFlowHint(Architecture.F_CONDEND, id);
		}
		else if (reachesUpdate)
			ctx.arch.genJmp(loopDest);

		ctx.arch.insertFlowHint(Architecture.F_LOOPEND, id);
		ctx.arch.appendInstruction(breakDest);
		ctx.arch.insertFlowHint(Architecture.F_BLOCKEND, id);
		scanDest = contDest = breakDest = null;
	}
	
	private static Stmt[] getStmtArray(Stmt list)
	{
		Stmt[] arr = null;
		Stmt tmp = list;
		int cnt = 0;
		while (tmp != null)
		{
			cnt++;
			tmp = tmp.nextStmt;
		}
		arr = new Stmt[cnt];
		cnt = 0;
		while (list != null)
		{
			arr[cnt++] = list;
			list = list.nextStmt;
		}
		return arr;
	}
}
