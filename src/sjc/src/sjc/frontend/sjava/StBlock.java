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

import sjc.backend.x86.IA32Opti;
import sjc.backend.x86.X86Registers;
import sjc.compbase.*;
import sjc.debug.CodePrinter;
import sjc.frontend.ExVal;
import sjc.output.SharedLibrary;

/**
 * StBlock: block of statements
 *
 * @author S. Frenz
 * @version 121020 added support for "report block end" option in printBreakableStatement
 * version 121017 added code printer support for labels
 * version 120923 added support for code printer
 * version 100504 adopted changed StBreakable, got this-/super-call checks from JMthd
 * version 091111 added support for instance final-var-init
 * version 091109 added support for abbreviation
 * version 091103 overwrote genOutput to avoid source hinting for blocks
 * version 091102 adopted changed Stmt
 * version 090724 adopted changed Expr
 * version 090718 added break on first erroneous statement, added support for unwrittenVars
 * version 090616 adopted changed ExCall
 * version 090508 adopted changes in Stmt
 * version 090507 added flow analysis
 * version 090505 added basic flow analysis
 * version 090207 added copyright notice
 * version 080610 removed conversion to JMthd as it is no longer required
 * version 070913 added support for spread local variable declaration
 * version 070909 optimized signature of Expr.resolve, made StBlock breakable
 * version 070908 optimized signature of Stmt.resolve
 * version 070905 added support for this(.)-calls
 * version 070903 adopted changes in AccVar.checkNameAgainst*, now also checking locals against parameter
 * version 070812 added support for double
 * version 070701 added hint for architecture when local variables pushed
 * version 070628 adopted changes for "Expr extends TypeRef"
 * version 070527 added possibility to save instance context for inline array constructors
 * version 070127 moved complex initialization of variables to Vrbl.genInitCode
 * version 070114 reduced access level where possible
 * version 070111 adapted change in printPos and compErr
 * version 061203 optimized calls to printPos and compErr
 * version 061128 added comments
 * version 061027 optimized check for special names
 * version 060621 inserted missing type-test for initialized variables
 * version 060607 initial version
 */

public class StBlock extends StBreakable
{
	protected Stmt stmts;
	private LibraryLifetime owners;
	int poolOffset;
	int scopeOffset;
	int frameOffset;
	boolean rewind;
	boolean repeat;
	LibraryIteration.Cache frameCaches;
	LibraryIteration.Root carried;
	LibraryLocalGraph.Scope scopes;
	LibraryOwnership exits;
	
	protected StBlock(StBreakable io, StringList ila, int fid, int il, int ic)
	{
		super(io, ila, fid, il, ic);
	}
	
	public void printBreakableStatement(CodePrinter prnt)
	{
		Stmt stmt = stmts;
		boolean reportEnd = prnt.stmtBlockStart();
		while (stmt != null)
		{
			stmt.printToken(prnt);
			stmt = stmt.nextStmt;
		}
		if (reportEnd)
			prnt.stmtBlockEnd();
	}
	
	protected int innerResolve(int flowEntryCode, Unit unitContext, Mthd mthdContext, Context ctx)
	{
		return innerResolve(flowEntryCode, false, unitContext, mthdContext, ctx); //call is not from mthd
	}
	
	protected int innerResolve(int flowCode, boolean isOutestInConstr, Unit unitContext, Mthd mthdContext, Context ctx)
	{
		Stmt stmt;
		ExCall call;
		StExpr news;
		
		//remember block variable state
		breakVars = mthdContext.vars;

		//check constructor specials
		if (isOutestInConstr)
		{ //in constructors, first statement has to be call to super
			if (stmts == null || !stmts.isSuperThisCallStmt(ctx))
			{ //no statement or not super/this-statement
				//insert call to super
				news = new StExpr(fileID, line, col);
				call = new ExCall(fileID, line, col);
				news.ex = call;
				call.id = SJava.KEY_SUPER;
				//ok, insert the call into the stmts-list
				news.nextStmt = stmts;
				stmts = news;
			}
			if (!stmts.resolveSuperThisCallStmt(unitContext, mthdContext, ctx))
				return FA_ERROR;

			if (((ExCall) ((StExpr) stmts).ex).id.equals(SJava.KEY_SUPER))
			{
				JUnit owner = (JUnit) unitContext;

				if (owner.initializerState != null)
					ctx.setVrblListState(null, mthdContext.checkInitVars, owner.initializerState);

				if (mthdContext.varSize < owner.initDyna.varSize)
					mthdContext.varSize = owner.initDyna.varSize;
			}

			//super- or this-call is resolved, start normal resolving at second statement
			stmt = stmts.nextStmt;
		}
		else
			stmt = stmts;

		//check statements
		while (stmt != null)
		{
			if ((flowCode = stmt.resolve(flowCode, unitContext, mthdContext, ctx)) == FA_ERROR)
				return flowCode; //break on error

			if (mthdContext == unitContext.initStat && this == ((JMthd) mthdContext).block && (flowCode & FA_NEXT_IS_UNREACHABLE) != 0)
			{
				stmt.printPos(ctx, "initializer block must be able to complete normally");
				ctx.out.println();
				return FA_ERROR;
			}

			stmt = stmt.nextStmt;
		}

		mthdContext.vars = breakVars;
		flowCode = mergeBreaks(flowCode, mthdContext, ctx);

		//check if all variables are set if constructor
		if (isOutestInConstr && mthdContext.checkInitVars != null && (flowCode & FA_NEXT_IS_UNREACHABLE) == 0 && !mthdContext.checkVarWriteState(mthdContext, ctx))
			return FA_ERROR;

		return flowCode;
	}
	
	protected boolean isBreakContDest(boolean named, boolean contNotBreak)
	{
		return !contNotBreak && named; //only breakable (not continuable) and only if named
	}
	
	protected void genOutput(Context ctx)
	{
		genOutput(ctx, null);
	}
	
	protected void innerGenOutput(Context ctx)
	{
		genOutput(ctx, null);
	}

	private StReturn tailReturn(Context ctx)
	{
		if (outer != null || !(stmts instanceof StIf) || !(stmts.nextStmt instanceof StReturn))
			return null;

		StReturn tail = (StReturn) stmts.nextStmt;

		if (tail.nextStmt != null && !(tail.nextStmt instanceof StRetMissing))
			return null;

		if (!(tail.retVal instanceof ExCall) || !(ctx.arch instanceof X86Registers) || ctx.arch instanceof IA32Opti)
			return null;

		ExCall call = (ExCall) tail.retVal;
		Mthd method = call.dest;

		if (!(method instanceof JMthd) || !method.inGenOutput || ((JMthd) method).block != this || call.implContextSwitch || call.magicType != 0 ||
				method.varSize != 0 || method.typeArgSize != 0 || method.owner.initGuard != null || !method.retType.isIntType())
			return null;

		if ((method.modifier & (Modifier.M_STAT | Modifier.M_SYNC | Modifier.M_NAT)) != Modifier.M_STAT ||
				(method.marker & (Marks.K_INTR | Marks.K_FINL | Marks.K_PROF | Marks.K_NOPT | Marks.K_SEPC | Marks.K_NTCB | Marks.K_EXPORT)) != 0 ||
				ctx.globalProfiling || ctx.globalStackExtreme)
			return null;

		// Only a guard and two returns. No cleanup, calls or escaped frame addresses.
		StIf guard = (StIf) stmts;

		if (guard.faStmt != null || !(guard.trStmt instanceof StReturn) || !(guard.cond instanceof ExBin))
			return null;

		ExBin test = (ExBin) guard.cond;

		if (test.op >>> 16 != Ops.S_CMP || !tailOperand(test.le) || !tailOperand(test.ri) || !tailOperand(((StReturn) guard.trStmt).retVal))
			return null;

		if (method.parCnt < 1 || method.parCnt > 2)
			return null;

		FilledParam arg = call.par;
		for (Param param = method.param; param != null; param = param.nextParam)
		{
			if (!param.type.isIntType() || arg == null || !tailOperand(arg.expr))
				return null;

			arg = arg.nextParam;
		}

		return arg == null ? tail : null;
	}

	private boolean tailOperand(Expr value)
	{
		if (value == null || !value.isIntType())
			return false;

		if (value instanceof ExVal)
			return true;

		if (value instanceof ExVar)
			return ((ExVar) value).isFrameOperand(StdTypes.T_INT) && value.getDestVar() instanceof Param;

		if (!(value instanceof ExBin))
			return false;

		ExBin binary = (ExBin) value;
		int operation = binary.op & 0xFFFF;

		if (binary.op >>> 16 != Ops.S_ARI || operation == Ops.A_DIV || operation == Ops.A_MOD)
			return false;

		return tailOperand(binary.le) && tailOperand(binary.ri);
	}
	
	boolean hasOwners()
	{
		return owners != null;
	}

	protected void innerGenOutputCleanup(Context ctx)
	{
		if (owners != null)
			LibraryLifetime.close(owners, ctx);
	}

	protected void genOutput(Context ctx, VrblList inits)
	{
		breakDest = ctx.arch.getUnlinkedInstruction();
		Stmt stmt = stmts;

		StReturn tail = tailReturn(ctx);

		if (tail != null)
		{
			tail.tailDest = ctx.arch.getUnlinkedInstruction();
			ctx.arch.appendInstruction(tail.tailDest);
		}

		if (inits != null)
		{
			// Resolution puts the explicit or implicit super call first.
			stmt.genOutput(ctx);
			stmt = stmt.nextStmt;

			for (VrblList init = inits; init != null; init = init.next)
			{
				if (init instanceof JUnit.InstanceBlock)
					((JUnit.InstanceBlock) init).block.genOutput(ctx);
				else
					init.vrbl.genInitCode(true, ctx);
			}
		}

		LibraryLifetime previous = owners;
		owners = poolOffset == 0 ? null : LibraryLifetime.pool(poolOffset, ctx);

		if (frameOffset != 0 && !ctx.arenaBody && !ctx.regionBody)
		{
			// A cached pointer is valid only while the frame holding its pin is live.
			for (LibraryIteration.Cache cache = frameCaches; cache != null; cache = cache.next)
				LibraryTransferOutput.clear(cache.offset, ctx);

			if (rewind)
				LibraryShares.close("releaseSince", frameOffset, ctx);
			else
				owners = LibraryLifetime.frame(this, owners, ctx);
		}

		LibraryLocalGraph.Scope scope = scopes;
		while (stmt != null)
		{
			if (ctx.imgOut instanceof SharedLibrary)
			{
				if (scope != null && scope.first == stmt)
				{
					owners = LibraryLifetime.scope(scopeOffset, scope.last, owners, ctx);
					scope = scope.next;
				}

				owners = LibraryLifetime.output(stmt, owners, ctx);
				LibraryLifetime.finish(stmt, owners, ctx);

				for (LibraryOwnership exit = exits; exit != null; exit = exit.next)
					if (exit.last == stmt)
						LibraryLifetime.exit(exit, ctx);
			}
			else
				stmt.genOutput(ctx);

			stmt = stmt.nextStmt;
		}

		if (owners != null)
			LibraryLifetime.close(owners, ctx);

		owners = previous;

		if (tail != null)
			tail.tailDest = null;

		ctx.arch.appendInstruction(breakDest);
		breakDest = null;
	}
}
