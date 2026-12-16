/* Copyright (C) 2006, 2007, 2008, 2009, 2010, 2012 Stefan Frenz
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

import sjc.backend.Instruction;
import sjc.compbase.*;
import sjc.debug.CodePrinter;

/**
 * StBreakable: base type of construct that may be broken or continued
 *
 * @author S. Frenz
 * @version 121017 added code printer support for labels
 * version 100504 added genOutputCleanup and isBreakContDest
 * version 090506 added flowAnalysisBuffer
 * version 090207 added copyright notice
 * version 070909 added support for labels
 * version 070114 reduced access level where possible
 * version 061229 initial version
 */

public abstract class StBreakable extends Stmt
{
	protected Instruction breakDest, contDest;
	protected StBreakable outer;
	protected StringList labels;
	protected int flowAnalysisBuffer;
	protected Vrbl breakVars;
	protected VrblStateList breakState;
	
	protected StBreakable(StBreakable io, StringList ila, int fid, int il, int ic)
	{
		super(fid, il, ic);
		outer = io;
		labels = ila;
	}
	
	protected abstract void printBreakableStatement(CodePrinter prnt);
	
	public void printToken(CodePrinter prnt)
	{
		StringList l = labels;
		while (l != null)
		{
			prnt.blockLabel(l.str);
			l = l.next;
		}
		printBreakableStatement(prnt);
	}
	
	protected abstract boolean isBreakContDest(boolean named, boolean contNotBreak);

	// Save only variables in scope at the target, before an enclosing if discards the path.
	protected VrblStateList saveExitState(VrblStateList exitState, Mthd mthdContext, Context ctx)
	{
		if (exitState == null)
			return ctx.copyVrblListState(breakVars, mthdContext.checkInitVars);

		for (VrblStateList state = exitState; state != null; state = state.next)
			state.modCopy = VrblStateList.combine(state.modCopy, state.vrbl.modifier);

		return exitState;
	}

	protected int mergeExitState(int flowCode, VrblStateList exitState, Mthd mthdContext, Context ctx)
	{
		if ((flowCode & FA_NEXT_IS_UNREACHABLE) != 0)
			ctx.setVrblListState(breakVars, mthdContext.checkInitVars, exitState);
		else
			ctx.setVrblStateCombined(breakVars, mthdContext.checkInitVars, exitState);

		ctx.recycleVrblStatelist(exitState);
		return flowCode & ~FA_NEXT_IS_UNREACHABLE;
	}

	protected int mergeBreaks(int flowCode, Mthd mthdContext, Context ctx)
	{
		if ((flowAnalysisBuffer & FA_HAS_ENDBLOCK) != 0)
			flowCode = mergeExitState(flowCode, breakState, mthdContext, ctx);

		breakState = null;
		breakVars = null;
		return flowCode;
	}

	protected void innerGenOutputCleanup(Context ctx)
	{
		//default: nothing to clean up
	}
	
	protected void genOutputCleanup(StBreakable stopBefore, Context ctx)
	{
		if (stopBefore == this)
			return;
		innerGenOutputCleanup(ctx);
		if (outer != null)
			outer.genOutputCleanup(stopBefore, ctx);
	}
}
