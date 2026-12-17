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
import sjc.compbase.*;
import sjc.debug.CodePrinter;

/**
 * StWhile: while- and do-while-loop
 *
 * @author S. Frenz
 * @version 121017 added code printer support for labels
 * version 120923 added support for code printer
 * version 101015 adopted changed Expr
 * version 100922 added F_LOOPEND
 * version 100505 fixed flow state if condition is not constant
 * version 100411 extension of new parent StLoop
 * version 091111 added support for instance final-var-init
 * version 091109 rewriting of var's written state checks
 * version 091103 added source hint for condition calculation
 * version 091102 adopted changed Stmt
 * version 091021 adopted changed modifier declarations
 * version 091005 adopted changed Expr
 * version 090810 fixed variable flow analysis for inclusive-while
 * version 090724 added detailed flow analysis
 * version 090718 adopted changed Expr, simplified exclusive-while flag
 * version 090508 adopted changes in Stmt
 * version 090507 added flow analysis information
 * version 090207 added copyright notice
 * version 080508 added flow hints
 * version 070909 optimized signature of Expr.resolve, adopted changes in StBreakable
 * version 070908 optimized signature of Stmt.resolve
 * version 070114 reduced access level where possible
 * version 070111 adapted change in printPos and compErr
 * version 061229 removed access to firstInstr
 * version 061203 optimized calls to printPos and compErr
 * version 060607 initial version
 */

public class StWhile extends StLoop
{
	protected Expr cond;
	protected boolean inclusiveWhile;
	private boolean reachesCondition;
	
	protected StWhile(StBreakable io, StringList ila, int fid, int il, int ic)
	{
		super(io, ila, fid, il, ic);
	}
	
	public void printBreakableStatement(CodePrinter prnt)
	{
		prnt.stmtWhile(cond, inclusiveWhile, loStmt);
	}
	
	protected int innerResolve(int flowCode, Unit unitContext, Mthd mthdContext, Context ctx)
	{
		VrblStateList preState = enterLoop(mthdContext, ctx);

		if (inclusiveWhile)
		{
			flowCode = resolveBody(flowCode, unitContext, mthdContext, ctx);

			if ((flowCode & FA_ERROR) != 0)
				return FA_ERROR;

			if ((flowCode & FA_NEXT_IS_UNREACHABLE) != 0)
			{
				// Remember which blank finals the body assigned before resolving the condition.
				for (VrblStateList state = preState; state != null; state = state.next)
					state.finalWrites = state.vrbl.finalWrites - state.finalWrites;

				Condition.markImpossible(preState, false);
			}
		}

		Condition condition = new Condition(mthdContext, ctx);
		int flags = (flowCode & FA_NEXT_IS_UNREACHABLE) == 0 ? getExprFromStmtFlowCode(flowCode) : Expr.RF_DEAD_CODE;
		cond = condition.resolve(cond, false, unitContext, flags);

		if (cond == null)
			return FA_ERROR;

		if (!cond.isBoolType())
		{
			printPos(ctx, "need boolean type in while-condition");
			return FA_ERROR;
		}

		boolean constant = cond.calcConstantType(ctx) == StdTypes.T_INT;
		boolean alwaysFalse = constant && cond.getConstIntValue(ctx) == 0;

		if (!inclusiveWhile && alwaysFalse)
		{
			loStmt.printPos(ctx, ERR_UNREACHABLE_CODE);
			return FA_ERROR;
		}

		if ((flowCode & FA_NEXT_IS_UNREACHABLE) == 0 && (!constant || alwaysFalse))
			saveLoopExit(mthdContext, ctx);

		condition.restore();

		if (!inclusiveWhile)
		{
			flowCode = resolveBody(flowCode, unitContext, mthdContext, ctx);

			if ((flowCode & FA_ERROR) != 0)
				return FA_ERROR;
		}
		else if ((flowCode & FA_NEXT_IS_UNREACHABLE) != 0)
		{
			for (VrblStateList state = preState; state != null; state = state.next)
			{
				if ((state.modCopy & Modifier.M_FIN) != 0 && state.finalWrites != 0 && VrblStateList.written(state.vrbl.modifier))
				{
					printPos(ctx, "final variable may be assigned again in loop");
					ctx.recycleVrblStatelist(preState);
					return FA_ERROR;
				}
			}
		}

		reachesCondition = (flowCode & FA_NEXT_IS_UNREACHABLE) == 0;

		if (alwaysFalse)
			flowCode |= FA_NEXT_IS_UNREACHABLE;

		return finishLoop(flowCode, preState, mthdContext, ctx);
	}
	
	protected void innerGenOutput(Context ctx)
	{
		boolean constant = cond.calcConstantType(ctx) == StdTypes.T_INT;
		boolean alwaysFalse = constant && cond.getConstIntValue(ctx) == 0;

		if (!inclusiveWhile && alwaysFalse)
			return;

		Instruction loopDest = ctx.arch.getUnlinkedInstruction();
		breakDest = ctx.arch.getUnlinkedInstruction();
		int id = ctx.arch.insertFlowHint(Architecture.F_BLOCKSTART, 0);

		if (!reachesCondition || alwaysFalse)
			contDest = breakDest;
		else if (constant)
			contDest = loopDest;
		else
			contDest = ctx.arch.getUnlinkedInstruction();

		if (!inclusiveWhile && reachesCondition && !constant)
			ctx.arch.genJmp(contDest);

		ctx.arch.insertFlowHint(Architecture.F_LOOPSTART, id);

		if (!inclusiveWhile && !reachesCondition && !constant)
		{
			ctx.arch.insertFlowHint(Architecture.F_CONDSTART, id);
			ctx.arch.insertSourceHint(cond);
			cond.genOutputCondJmp(breakDest, false, loopDest, ctx);
			ctx.arch.insertFlowHint(Architecture.F_CONDEND, id);
		}

		ctx.arch.appendInstruction(loopDest);
		loStmt.genOutput(ctx);

		if (contDest == loopDest)
			ctx.arch.genJmp(loopDest);
		else if (contDest != breakDest)
		{
			ctx.arch.insertFlowHint(Architecture.F_CONDSTART, id);
			ctx.arch.appendInstruction(contDest);
			ctx.arch.insertSourceHint(cond);
			cond.genOutputCondJmp(loopDest, true, breakDest, ctx);
			ctx.arch.insertFlowHint(Architecture.F_CONDEND, id);
		}

		ctx.arch.insertFlowHint(Architecture.F_LOOPEND, id);
		ctx.arch.appendInstruction(breakDest);
		ctx.arch.insertFlowHint(Architecture.F_BLOCKEND, id);
		breakDest = contDest = null;
	}
}
