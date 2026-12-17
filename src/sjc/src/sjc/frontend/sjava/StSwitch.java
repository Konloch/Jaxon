/* Copyright (C) 2005, 2006, 2007, 2008, 2009, 2010, 2012, 2015 Stefan Frenz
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
import sjc.backend.x86.IA32Opti;
import sjc.backend.x86.X86Registers;
import sjc.compbase.*;
import sjc.debug.CodePrinter;
import sjc.frontend.ExVal;

/**
 * StSwitch: switch-case-statement
 *
 * @author S. Frenz
 * @version 150926 added test for unique case constants
 * version 121017 added code printer support for labels
 * version 120923 added support for code printer
 * version 101015 adopted changed Expr
 * version 100616 fixed unreachable warning
 * version 100504 adopted changed StBreakable
 * version 091111 added support for instance final-var-init
 * version 091109 added variable-write analysis
 * version 091102 adopted changed Stmt
 * version 091005 adopted changed Expr
 * version 090809 adopted changed Expr, added support for detailed flow analysis
 * version 090718 adopted changed Expr
 * version 090508 adopted changes in Stmt
 * version 090506 added flow analysis information
 * version 090207 added copyright notice
 * version 081021 adopted changed Architecture.genComp/genCondJmp
 * version 080604 better internal error message
 * version 080525 adopted changed genCondJmp signature
 * version 080508 added flow hints
 * version 071108 fixed check for exact type match for constant case-expression
 * version 070913 added support for spread local variable declaration
 * version 070909 optimized signature of Expr.resolve, adopted changes in StBreakable
 * version 070908 optimized signature of Stmt.resolve
 * version 070809 adopted changed for float/double
 * version 070628 adopted changes for "Expr extends TypeRef"
 * version 070625 using StdTypes instead of TypeRef for standard types
 * version 070114 reduced access level where possible
 * version 070111 adapted change in printPos and compErr
 * version 061231 optimized genOutput
 * version 061229 removed access to firstInstr
 * version 061203 optimized calls to printPos and compErr
 * version 060620 added kill-on-jump
 * version 060607 initial version
 */

public class StSwitch extends StBreakable
{
	protected Expr cond;
	protected Stmt stmts, def;
	protected CondStmt caseConds;
	private CondStmt[] dispatch;
	private int constType;
	private StVrbl selector;
	private StIf nullCheck;
	private ExVar receiver;
	
	protected StSwitch(StBreakable io, StringList ila, int fid, int il, int ic)
	{
		super(io, ila, fid, il, ic);
	}
	
	public void printBreakableStatement(CodePrinter prnt)
	{
		Stmt stmt = stmts;
		CondStmt cc = caseConds;
		prnt.stmtSwitchStart(cond);
		while (stmt != null)
		{
			if (cc != null && stmt == cc.stmt)
			{
				prnt.stmtSwitchCase(cc.cond);
				cc = cc.nextCondStmt;
				stmt = stmt.nextStmt; //skip StEmpty which is inserted for this particular case
			}
			else if (stmt == def)
			{
				prnt.stmtSwitchCase(null);
				stmt = stmt.nextStmt; //skip StEmpty which is inserted for default
			}
			else
			{
				stmt.printToken(prnt);
				stmt = stmt.nextStmt;
			}
		}
		prnt.stmtSwitchEnd();
	}
	
	protected int innerResolve(int flowCode, Unit unitContext, Mthd mthdContext, Context ctx)
	{
		Stmt stmt;
		CondStmt cases, cmp;
		int singleRes = flowCode;
		VrblStateList preState;
		
		//remember variable state
		breakVars = mthdContext.vars;

		//resolve condition
		if (!cond.resolve(unitContext, mthdContext, getExprFromStmtFlowCode(flowCode) | Expr.RF_CHECKREAD, null, ctx))
		{
			ctx.out.print(" in switch-condition");
			return FA_ERROR;
		}

		if (cond.arrDim > 0)
		{
			printPos(ctx, "switch does not accept arrays");
			return FA_ERROR;
		}

		boolean boxed = Boxing.compatible(cond, ctx.intType, ctx);

		if (cond.baseType == StdTypes.T_QID && cond.param == null && cond.qid.unitDest instanceof EnumClass)
		{
			if (!resolveEnum((EnumClass) cond.qid.unitDest, flowCode, unitContext, mthdContext, ctx))
				return FA_ERROR;
		}
		else if (boxed)
		{
			cond = Boxing.unbox(cond, unitContext, mthdContext, ctx);

			if (cond == null)
				return FA_ERROR;
		}

		switch (cond.baseType)
		{
			case StdTypes.T_BYTE:
			case StdTypes.T_SHRT:
			case StdTypes.T_CHAR:
			case StdTypes.T_INT:
				constType = StdTypes.T_INT;
				break;
			case StdTypes.T_LONG:
				constType = StdTypes.T_LONG;
				break;
			default:
				if (!ExStrConcat.isString(cond, ctx))
				{
					printPos(ctx, "type of condition must be byte, short, char, int, long, String or an enum");
					return FA_ERROR;
				}

				if (!resolveString(flowCode, unitContext, mthdContext, ctx))
					return FA_ERROR;

				constType = StdTypes.T_QID;
				break;
		}

		// Check the complete constant before narrowing it. Long switches keep their 64-bit literals.
		TypeRef preferred = constType == StdTypes.T_LONG ? cond : null;

		preState = ctx.copyVrblListState(mthdContext.vars, mthdContext.checkInitVars);

		//resolve cases and statements
		stmt = stmts;
		cases = caseConds;
		while (stmt != null)
		{
			//handle case conditions if this is their place
			if (def == stmt || (cases != null && cases.stmt == stmt))
			{ //only one of def==stmt and cases.stmt==stmt may be true
				if ((singleRes & FA_NEXT_IS_UNREACHABLE) != 0)
					ctx.setVrblListState(mthdContext.vars, mthdContext.checkInitVars, preState);
				else
					ctx.setVrblStateCombined(mthdContext.vars, mthdContext.checkInitVars, preState);

				singleRes = flowCode;

				//resolve condition if case-statement
				if (def != stmt)
				{ //if def!=stmt, then cases!=null && cases.stmt==stmt
					//resolve expression
					if (!cases.cond.resolve(unitContext, mthdContext, getExprFromStmtFlowCode(flowCode) | Expr.RF_CHECKREAD, preferred, ctx))
					{
						ctx.out.print(" in case-condition");
						ctx.recycleVrblStatelist(preState);
						ctx.recycleVrblStatelist(breakState);
						return FA_ERROR;
					}

					if (constType == StdTypes.T_QID)
					{
						if (!resolveStringLabel(cases, flowCode, unitContext, mthdContext, ctx))
						{
							ctx.recycleVrblStatelist(preState);
							ctx.recycleVrblStatelist(breakState);
							return FA_ERROR;
						}
					}
					else if (!validLabel(cases.cond, boxed, ctx))
					{
						printPos(ctx, "condition is not constant or has wrong type (must match switch expression)");
						ctx.recycleVrblStatelist(preState);
						ctx.recycleVrblStatelist(breakState);
						return FA_ERROR;
					}

					//set case-check to next case
					cases = cases.nextCondStmt;
				}
			}
			//handle statement
			if (((singleRes = stmt.resolve(singleRes, unitContext, mthdContext, ctx)) & FA_ERROR) != 0)
			{
				ctx.out.print(" in switch-statement");
				ctx.recycleVrblStatelist(preState);
				ctx.recycleVrblStatelist(breakState);
				return FA_ERROR;
			}

			stmt = stmt.nextStmt;
		}

		mthdContext.vars = breakVars;

		// Without a default, an unmatched selector reaches the end with the entry state.
		if (def == null)
			singleRes = mergeExitState(singleRes, preState, mthdContext, ctx);
		else
		{
			if ((singleRes & FA_NEXT_IS_UNREACHABLE) != 0)
				ctx.setVrblListState(breakVars, mthdContext.checkInitVars, preState);

			ctx.recycleVrblStatelist(preState);
		}

		singleRes = mergeBreaks(singleRes, mthdContext, ctx);

		//check if case constants are unique
		int count = 0;
		cases = caseConds;
		while (cases != null)
		{
			count++;
			cmp = cases.nextCondStmt;
			while (cmp != null)
			{
				if (sameLabel(cases.cond, cmp.cond, ctx))
				{
					printPos(ctx, "case constant already used");
					return FA_ERROR;
				}
				cmp = cmp.nextCondStmt;
			}
			cases = cases.nextCondStmt;
		}

		// Small switches benefit from predictable equality branches.
		if (count >= 128 && cond.baseType == StdTypes.T_INT && ctx.arch instanceof X86Registers &&
				!(ctx.arch instanceof IA32Opti) && (mthdContext.marker & Marks.K_NOPT) == 0)
			sortCases(count, ctx);

		return flowCode | (singleRes & FA_NEXT_IS_UNREACHABLE);
	}

	private void sortCases(int count, Context ctx)
	{
		// Only reorder comparisons. The statement list still determines fallthrough.
		dispatch = new CondStmt[count];
		int used = 0;
		for (CondStmt item = caseConds; item != null; item = item.nextCondStmt)
		{
			int value = item.cond.getConstIntValue(ctx);
			int index = used++;
			while (index > 0 && value < dispatch[index - 1].cond.getConstIntValue(ctx))
			{
				dispatch[index] = dispatch[index - 1];
				index--;
			}

			dispatch[index] = item;
		}
	}

	private boolean resolveString(int flowCode, Unit unitContext, Mthd mthdContext, Context ctx)
	{
		if (!EnumMethods.canCheckNull(ctx))
		{
			printPos(ctx, "String switch requires NullPointerException support");
			return false;
		}

		Vrbl value = new Vrbl("<switch>", 0, fileID, line, col);
		value.type = ctx.stringType.copy();
		value.init = new EnumMethods.Resolved(cond);
		selector = new StVrbl(value, false);
		nullCheck = EnumMethods.nullCheck(cond, value.name, "String switch value is null");
		receiver = new ExVar(value.name, fileID, line, col);

		// Only the null check and the receiver need the temporary in scope.
		boolean resolved = (selector.resolve(flowCode, unitContext, mthdContext, ctx) & FA_ERROR) == 0 &&
				(nullCheck.resolve(flowCode, unitContext, mthdContext, ctx) & FA_ERROR) == 0 &&
				receiver.resolve(unitContext, mthdContext, getExprFromStmtFlowCode(flowCode) | Expr.RF_CHECKREAD, null, ctx);
		mthdContext.vars = breakVars;
		return resolved;
	}

	private boolean resolveStringLabel(CondStmt item, int flowCode, Unit unitContext, Mthd mthdContext, Context ctx)
	{
		Expr label = item.cond;

		if (ExStr.getConstant(label, ctx) == null)
		{
			label.printPos(ctx, "case label must be a constant String");
			return false;
		}

		ExCall equals = new ExCall(label.fileID, label.line, label.col);
		equals.id = "equals";
		equals.par = new FilledParam(new EnumMethods.Resolved(label), label.fileID, label.line, label.col);

		ExDeRef call = new ExDeRef(label.fileID, label.line, label.col);
		call.le = new EnumMethods.Resolved(receiver);
		call.ri = equals;
		item.stringMatch = call;
		return call.resolve(unitContext, mthdContext, getExprFromStmtFlowCode(flowCode) | Expr.RF_CHECKREAD, null, ctx);
	}

	private boolean sameLabel(Expr first, Expr second, Context ctx)
	{
		if (constType == StdTypes.T_QID)
			return ExStr.getConstant(first, ctx).value.equals(ExStr.getConstant(second, ctx).value);

		if (constType == StdTypes.T_INT)
			return first.getConstIntValue(ctx) == second.getConstIntValue(ctx);

		return first.getConstLongValue(ctx) == second.getConstLongValue(ctx);
	}

	private boolean validLabel(Expr label, boolean boxed, Context ctx)
	{
		if (label.arrDim != 0 || label.calcConstantType(ctx) != constType)
			return false;

		if (boxed && cond.baseType == StdTypes.T_INT || constType == StdTypes.T_LONG)
			return label.baseType == cond.baseType;

		if (label.baseType < StdTypes.T_BYTE || label.baseType > StdTypes.T_INT)
			return false;

		if (cond.baseType == StdTypes.T_INT)
			return true;

		int value = label.getConstIntValue(ctx);
		return cond.baseType == StdTypes.T_BYTE && value == (byte) value || cond.baseType == StdTypes.T_SHRT && value == (short) value ||
				cond.baseType == StdTypes.T_CHAR && value == (char) value;
	}

	private boolean resolveEnum(EnumClass type, int flowCode, Unit unitContext, Mthd mthdContext, Context ctx)
	{
		Unit helper = EnumMethods.canCheckNull(ctx) ? type.extsID.unitDest : null;
		ExDeRef ordinal = EnumMethods.ordinal(new EnumMethods.Resolved(cond), helper);

		if (!ordinal.resolve(unitContext, mthdContext, getExprFromStmtFlowCode(flowCode) | Expr.RF_CHECKREAD, null, ctx))
			return false;

		cond = ordinal;

		for (CondStmt item = caseConds; item != null; item = item.nextCondStmt)
		{
			Expr label = item.cond;

			if (!(label instanceof ExVar))
			{
				label.printPos(ctx, "case label must be an unqualified enum constant");
				return false;
			}

			String name = ((ExVar) label).id;
			Vrbl constant = type.vars;
			int index = 0;
			while (index < type.enumCount && !name.equals(constant.name))
			{
				constant = constant.nextVrbl;
				index++;
			}

			if (index == type.enumCount)
			{
				label.printPos(ctx, "unknown enum constant ");
				ctx.out.print(type.name);
				ctx.out.print('.');
				ctx.out.print(name);
				return false;
			}

			ExVal value = new ExVal(label.fileID, label.line, label.col);
			value.baseType = StdTypes.T_INT;
			value.intValue = index;
			item.cond = value;
		}

		return true;
	}

	protected boolean isBreakContDest(boolean named, boolean contNotBreak)
	{
		return !contNotBreak; //only breakable, named irrelevant
	}
	
	private void genComparison(CondStmt item, int reg, Context ctx)
	{
		int condHnd;

		if (constType == StdTypes.T_INT)
			condHnd = ctx.arch.genCompValToConstVal(reg, item.cond.getConstIntValue(ctx), cond.baseType, Ops.C_EQ);
		else
			condHnd = ctx.arch.genCompValToConstDoubleOrLongVal(reg, item.cond.getConstLongValue(ctx), false, Ops.C_EQ);

		item.stIns = ctx.arch.getUnlinkedInstruction();
		ctx.arch.genCondJmp(item.stIns, condHnd);
	}

	private void genDispatch(int first, int end, int reg, Instruction miss, Context ctx)
	{
		if (end - first <= 24)
		{
			for (int i = first; i < end; i++)
				genComparison(dispatch[i], reg, ctx);

			return;
		}

		int middle = (first + end) >>> 1;
		int value = dispatch[middle].cond.getConstIntValue(ctx);
		Instruction upper = ctx.arch.getUnlinkedInstruction();
		int condHnd = ctx.arch.genCompValToConstVal(reg, value, StdTypes.T_INT, Ops.C_GE);
		ctx.arch.genCondJmp(upper, condHnd);

		genDispatch(first, middle, reg, miss, ctx);
		ctx.arch.genJmp(miss);

		ctx.arch.appendInstruction(upper);
		genDispatch(middle, end, reg, miss, ctx);
	}

	private boolean genComparisons(Instruction miss, Context ctx)
	{
		if (constType == StdTypes.T_QID)
		{
			selector.genOutput(ctx);
			nullCheck.genOutput(ctx);

			for (CondStmt item = caseConds; item != null; item = item.nextCondStmt)
			{
				item.stIns = ctx.arch.getUnlinkedInstruction();
				item.stringMatch.genOutputCondJmp(item.stIns, true, null, ctx);
			}

			return true;
		}

		if (ctx.arch.prepareFreeReg(0, 0, 0, cond.baseType) != 0)
		{ //should be 0 always
			compErr(ctx, "no free reg at beginning of switch");
			return false;
		}

		int reg = ctx.arch.allocReg();
		cond.genOutputVal(reg, ctx);
		ctx.arch.insertKillHint(reg);

		if (dispatch != null)
			genDispatch(0, dispatch.length, reg, miss, ctx);
		else
		{
			for (CondStmt item = caseConds; item != null; item = item.nextCondStmt)
				genComparison(item, reg, ctx);
		}

		ctx.arch.deallocRestoreReg(reg, 0, 0);
		return true;
	}

	protected void innerGenOutput(Context ctx)
	{
		Stmt stmt;
		CondStmt condstmt;
		int id;

		breakDest = ctx.arch.getUnlinkedInstruction();
		Instruction miss = def == null ? breakDest : ctx.arch.getUnlinkedInstruction();
		id = ctx.arch.insertFlowHint(Architecture.F_BLOCKSTART, 0);
		ctx.arch.insertFlowHint(Architecture.F_CONDSTART, id);

		if (!genComparisons(miss, ctx))
			return;

		ctx.arch.genJmp(miss);

		stmt = stmts;
		condstmt = caseConds;
		ctx.arch.insertFlowHint(Architecture.F_SWSBSTART, id);
		while (stmt != null)
		{
			while (condstmt != null && condstmt.stmt == stmt)
			{
				ctx.arch.appendInstruction(condstmt.stIns);
				condstmt.stIns = null;
				condstmt = condstmt.nextCondStmt;
			}
			if (def == stmt)
				ctx.arch.appendInstruction(miss);
			stmt.genOutput(ctx);
			stmt = stmt.nextStmt;
		}
		ctx.arch.appendInstruction(breakDest);
		ctx.arch.insertFlowHint(Architecture.F_BLOCKEND, id);
		breakDest = null;
	}
}
