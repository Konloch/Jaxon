/* Copyright (C) 2010 Stefan Frenz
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

import sjc.compbase.*;

/**
 * StLoop: loop container
 *
 * @author S. Frenz
 * @version 100504 adopted changed StBreakable
 * version 100411 initial version
 */

public abstract class StLoop extends StBreakable
{
	protected Stmt loStmt;
	protected VrblStateList continueState;
	
	protected StLoop(StBreakable io, StringList ila, int fid, int il, int ic)
	{
		super(io, ila, fid, il, ic);
	}
	
	@Override
	protected void genOutput(Context ctx)
	{
		if (loStmt instanceof StBlock && !ctx.arenaBody && !ctx.regionBody)
		{
			StBlock body = (StBlock) loStmt;

			if (body.carried != null || body.rewind || body.repeat)
				LibraryIteration.prepare(body, ctx);

			if (body.repeat)
				LibraryIteration.call("openLoop", body.frameOffset, ctx);
		}

		super.genOutput(ctx);
		innerGenOutputCleanup(ctx);
	}

	@Override
	protected void innerGenOutputCleanup(Context ctx)
	{
		if (loStmt instanceof StBlock && ((StBlock) loStmt).repeat && !ctx.arenaBody && !ctx.regionBody)
			LibraryIteration.call("closeLoop", ((StBlock) loStmt).frameOffset, ctx);
	}

	protected VrblStateList enterLoop(Mthd mthdContext, Context ctx)
	{
		if (mthdContext instanceof JMthd)
			((JMthd) mthdContext).loopDepth++;

		breakVars = mthdContext.vars;
		return ctx.copyVrblListState(breakVars, mthdContext.checkInitVars);
	}

	protected void saveLoopExit(Mthd mthdContext, Context ctx)
	{
		flowAnalysisBuffer |= FA_HAS_ENDBLOCK;
		breakState = saveExitState(breakState, mthdContext, ctx);
	}

	protected int resolveBody(int flowCode, Unit unitContext, Mthd mthdContext, Context ctx)
	{
		flowCode = loStmt.resolve(flowCode, unitContext, mthdContext, ctx);

		if ((flowCode & FA_ERROR) != 0)
			return FA_ERROR;

		return mergeContinues(flowCode, mthdContext, ctx);
	}

	protected int finishLoop(int flowCode, VrblStateList preState, Mthd mthdContext, Context ctx)
	{
		if (mthdContext instanceof JMthd)
			((JMthd) mthdContext).loopDepth--;

		if ((flowCode & FA_NEXT_IS_UNREACHABLE) == 0)
		{
			for (VrblStateList state = preState; state != null; state = state.next)
			{
				if (VrblStateList.written(state.modCopy) || !VrblStateList.written(state.vrbl.modifier))
					continue;

				if ((state.modCopy & Modifier.M_FIN) != 0)
				{
					printPos(ctx, "final variable may be assigned again in loop");
					ctx.recycleVrblStatelist(preState);
					return FA_ERROR;
				}

				if (state.vrbl.location == AccVar.L_LOCAL && !state.vrbl.invalidateCapture(this, ctx))
				{
					ctx.recycleVrblStatelist(preState);
					return FA_ERROR;
				}
			}
		}

		ctx.recycleVrblStatelist(preState);
		return mergeBreaks(flowCode | FA_NEXT_IS_UNREACHABLE, mthdContext, ctx);
	}

	private int mergeContinues(int flowCode, Mthd mthdContext, Context ctx)
	{
		if ((flowAnalysisBuffer & FA_HAS_CONTINUE) != 0)
			flowCode = mergeExitState(flowCode, continueState, mthdContext, ctx);

		continueState = null;
		return flowCode;
	}

	protected boolean isBreakContDest(boolean named, boolean contNotBreak)
	{
		return true; //loops are always breakable and continuable
	}
}
