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

import sjc.backend.Architecture;
import sjc.backend.Instruction;
import sjc.compbase.*;
import sjc.debug.CodePrinter;

/**
 * ExChoose: choosing expression
 *
 * @author S. Frenz
 * @version 120925 added support for code printer
 * version 101015 adopted changed Expr
 * version 091111 added support for instance final-var-init
 * version 091109 rewriting of var's written state checks
 * version 091005 adopted changed Expr with support for preferredType in resolving
 * version 090724 adopted changed Expr
 * version 090718 adopted changed Expr
 * version 090207 added copyright notice
 * version 080508 added flow hints
 * version 070910 support for constant null in center expression
 * version 070909 optimized signature of Expr.resolve
 * version 070727 replaced exSubResolve by resolve as there is nothing done anymore
 * version 070628 adopted changes for "Expr extends TypeRef"
 * version 070114 reduced access level where possible
 * version 070111 adapted change in printPos and compErr
 * version 070106 removed genOutputAddr
 * version 061229 removed access to firstInstr
 * version 061225 support for null-conversion
 * version 061203 optimized calls to printPos and compErr
 * version 061126 initial version
 */

public class ExChoose extends ExBin
{
	protected Expr ce; //extends ExBin, so le and ri are recycled
	private ExStr constantString;
	
	protected ExChoose(int iop, int ira, int fid, int il, int ic)
	{
		super(iop, ira, fid, il, ic);
	}
	
	public void printExpression(CodePrinter codePrnt)
	{
		codePrnt.exprChoose(le, ce, ri);
	}
	
	public boolean resolve(Unit unitContext, Mthd mthdContext, int resolveFlags, TypeRef preferredType, Context ctx)
	{
		return resolve(unitContext, mthdContext, resolveFlags, preferredType, ctx, null, true);
	}

	boolean resolve(Unit unitContext, Mthd mthdContext, int resolveFlags, TypeRef preferredType, Context ctx, Condition result, boolean whenTrue)
	{
		Condition condition = new Condition(mthdContext, ctx);
		le = condition.resolve(le, true, unitContext, resolveFlags);

		if (le == null)
			return false;

		// Numeric branches determine their type before any assignment conversion.
		boolean implicit = (mthdContext.marker & Marks.K_EXPC) == 0;
		TypeRef branchType = preferredType;

		if (implicit && branchType != null && branchType.getBaseTypeConvertible() != 0)
			branchType = null;

		Condition middleState = result == null ? null : new Condition(mthdContext, ctx);
		resolveFlags |= RF_CHECKREAD;

		if (middleState == null ? !ce.resolve(unitContext, mthdContext, resolveFlags, branchType, ctx)
				: !middleState.resolve(ce, whenTrue, unitContext, resolveFlags, branchType))
			return false;

		condition.swap();

		// A standalone conditional does not give its first branch's type to a nested conditional.
		if (branchType == null && !implicit)
			branchType = ce;

		if (result == null ? !ri.resolve(unitContext, mthdContext, resolveFlags, branchType, ctx)
				: !result.resolve(ri, whenTrue, unitContext, resolveFlags, branchType))
			return false;

		if (result == null)
			condition.finish(true, true);
		else
			result.mergeBranches(condition, middleState);

		//check types
		if (!le.isBoolType())
		{
			printPos(ctx, "need boolean type before choose operator");
			return false;
		}

		// Keep unboxing inside the selected branch. Two matching wrappers stay references.
		int middle = Boxing.primitive(ce, ctx);
		int right = Boxing.primitive(ri, ctx);

		if (implicit && ce.arrDim == 0 && ri.arrDim == 0 &&
				(middle == T_BOOL || ce.baseType == T_BOOL) == (right == T_BOOL || ri.baseType == T_BOOL) &&
				(middle != 0 && ri.baseType > 0 || right != 0 && ce.baseType > 0 ||
				middle != 0 && right != 0 && middle != right && middle != StdTypes.T_BOOL && right != StdTypes.T_BOOL))
		{
			ce = Boxing.unbox(ce, unitContext, mthdContext, ctx);
			ri = Boxing.unbox(ri, unitContext, mthdContext, ctx);

			if (ce == null || ri == null)
				return false;
		}

		if (implicit && ce.baseType != ri.baseType && ce.getBaseTypeConvertible() != 0 && ri.getBaseTypeConvertible() != 0)
		{
			TypeRef type = numericType(ctx);

			if (ce.baseType != type.baseType)
				ce = ExEnc.getConvertedResolvedExpr(ce, type, unitContext, ctx);

			if (ri.baseType != type.baseType)
				ri = ExEnc.getConvertedResolvedExpr(ri, type, unitContext, ctx);

			if (ce == null || ri == null)
				return false;
		}

		if (ce.isNullType() && ri.isNullType())
		{
			// Keep the null type for overload selection. The caller chooses the pointer width.
			baseType = T_NULL;
			return true;
		}

		if (ce.baseType == StdTypes.T_NULL)
		{
			if (implicit)
				ri = Boxing.convert(ri, ctx.objectType, unitContext, mthdContext, ctx);

			if (ri == null || !nullCopy(ce, ri, ctx))
				return false;
		}
		else if (ri.baseType == StdTypes.T_NULL)
		{
			if (implicit)
				ce = Boxing.convert(ce, ctx.objectType, unitContext, mthdContext, ctx);

			if (ce == null || !nullCopy(ri, ce, ctx))
				return false;
		}

		switch (ce.compareType(ri, true, ctx))
		{
			case TypeRef.C_TT:
			case TypeRef.C_EQ:
				getTypeOf(ce);
				break;
			case TypeRef.C_OT:
				getTypeOf(ri);
				break;
			default:
				// A reference conditional can have two unrelated branches convertible to its target.
				if (implicit && (preferredType == null || preferredType.baseType == T_QID))
				{
					ce = Boxing.convert(ce, ctx.objectType, unitContext, mthdContext, ctx);
					ri = Boxing.convert(ri, ctx.objectType, unitContext, mthdContext, ctx);

					if (ce == null || ri == null)
						return false;
				}

				TypeRef target = preferredType;

				if (target == null && implicit)
					target = commonType(ctx);

				if (target != null && Generics.assignable(target, ce, ctx) && Generics.assignable(target, ri, ctx))
				{
					getTypeOf(target);
					break;
				}

				printPos(ctx, "cannot implicitly convert ");
				ce.printType(ctx.out);
				ctx.out.print("!=");
				ri.printType(ctx.out);
				return false;
		}

		if (isIntfType() || ce.isIntfType() || ri.isIntfType())
		{
			ce = ExEnc.adapt(ce, this, unitContext, ctx);
			ri = ExEnc.adapt(ri, this, unitContext, ctx);
			return ce != null && ri != null;
		}

		if (baseType == T_QID && le.calcConstantType(ctx) == T_INT)
		{
			ExStr yes = ExStr.getConstant(ce, ctx);
			ExStr no = ExStr.getConstant(ri, ctx);

			if (yes != null && no != null)
				constantString = le.getConstIntValue(ctx) == 1 ? yes : no;
		}

		return true;
	}
	
	private TypeRef commonType(Context ctx)
	{
		if (ce.arrDim == ri.arrDim && ce.baseType == T_QID && ri.baseType == T_QID)
		{
			TypeRef bound = ce;
			while (bound.param != null)
			{
				bound = Generics.bound(bound, bound.param.bound);

				if (Generics.assignable(bound, ri, ctx))
					return bound;
			}

			TypeRef element = ce.copy();
			element.arrDim = 0;

			for (Unit unit = element.qid.unitDest; unit.extsID != null; unit = unit.extsID.unitDest)
			{
				TypeRef parent = Generics.view(element, unit.extsID.unitDest, ctx);

				if (parent == null)
					continue;

				parent = parent.copy();
				parent.arrDim = ce.arrDim;

				if (Generics.assignable(parent, ri, ctx))
					return parent;
			}
		}

		if (ce.arrDim > 0 && ri.arrDim > 0)
		{
			// A primitive array is an Object, but its elements are not references.
			int middle = ce.baseType == T_QID ? ce.arrDim : ce.arrDim - 1;
			int right = ri.baseType == T_QID ? ri.arrDim : ri.arrDim - 1;
			TypeRef type = ctx.objectType.copy();
			type.arrDim = middle < right ? middle : right;
			return type;
		}

		return ctx.objectType;
	}

	private TypeRef numericType(Context ctx)
	{
		// An int constant that fits the other branch keeps its narrower type.
		if (ce.baseType == T_INT && ri.baseType < T_INT && ExEnc.canAssignPrimitive(ce, ri, ctx))
			return ri;

		if (ri.baseType == T_INT && ce.baseType < T_INT && ExEnc.canAssignPrimitive(ri, ce, ctx))
			return ce;

		// Mixing char with byte or short promotes both branches to int.
		TypeRef type = ce.getBaseTypeConvertionType(ri, true);
		return type == null ? ctx.intType : type;
	}

	@Override
	public boolean isCompInitConstObject(Context ctx)
	{
		return constantString != null;
	}

	@Override
	public ExConstInitObj getConstInitObj(Context ctx)
	{
		return constantString;
	}

	public int calcConstantType(Context ctx)
	{
		if (le.calcConstantType(ctx) != T_INT)
			return 0;

		int type = ce.calcConstantType(ctx);
		return type != 0 && ri.calcConstantType(ctx) == type ? type : 0;
	}
	
	public int getConstIntValue(Context ctx)
	{
		if (le.calcConstantType(ctx) == StdTypes.T_INT)
		{
			if (le.getConstIntValue(ctx) == 1)
				return ce.getConstIntValue(ctx);
			else
				return ri.getConstIntValue(ctx);
		}
		return 0;
	}
	
	public long getConstLongValue(Context ctx)
	{
		if (le.calcConstantType(ctx) == StdTypes.T_INT)
		{
			if (le.getConstIntValue(ctx) == 1)
				return ce.getConstLongValue(ctx);
			else
				return ri.getConstLongValue(ctx);
		}
		return 0l;
	}
	
	public void genOutputVal(int reg, Context ctx)
	{
		int constType, id;
		Instruction ceIns, riIns, afterwards;

		if (isNullType())
			ce.baseType = ri.baseType = baseType;

		if ((constType = calcConstantType(ctx)) > 0)
		{
			switch (constType)
			{
				case StdTypes.T_INT:
					ctx.arch.genLoadConstVal(reg, getConstIntValue(ctx), getRegType(ctx));
					return;
				case StdTypes.T_LONG:
					ctx.arch.genLoadConstDoubleOrLongVal(reg, getConstLongValue(ctx), getRegType(ctx) == StdTypes.T_DBL);
					return;
				default:
					compErr(ctx, "unkown constant type in ExChoose.genOutputVal");
					return;
			}
		}
		//not a constant condition, generate code
		ceIns = ctx.arch.getUnlinkedInstruction();
		riIns = ctx.arch.getUnlinkedInstruction();
		afterwards = ctx.arch.getUnlinkedInstruction();
		id = ctx.arch.insertFlowHint(Architecture.F_BLOCKSTART, 0);
		ctx.arch.insertFlowHint(Architecture.F_CONDSTART, id);
		le.genOutputCondJmp(riIns, false, ceIns, ctx);
		ctx.arch.insertFlowHint(Architecture.F_TRUESTART, id);
		ctx.arch.appendInstruction(ceIns);
		ce.genOutputVal(reg, ctx);
		ctx.arch.genJmp(afterwards);
		ctx.arch.insertFlowHint(Architecture.F_ELSESTART, id);
		ctx.arch.appendInstruction(riIns);
		ri.genOutputVal(reg, ctx);
		ctx.arch.appendInstruction(afterwards);
		ctx.arch.insertFlowHint(Architecture.F_BLOCKEND, id);
	}
	
	public void genOutputCondJmp(Instruction jumpDest, boolean isTrue, Instruction elseDest, Context ctx)
	{
		int res;
		Instruction ceIns, riIns, afterwards;
		
		if (baseType != StdTypes.T_BOOL || arrDim > 0)
		{
			compErr(ctx, "ExChoose.genOutputCondJump needs boolean type");
			return;
		}
		//check for constant jump
		if (calcConstantType(ctx) == StdTypes.T_INT)
		{
			res = getConstIntValue(ctx);
			//if ((isTrue && res==1) || (!isTrue && res==0)) ctx.arch.genJmp(jumpDest);
			if (res == (isTrue ? 1 : 0))
				ctx.arch.genJmp(jumpDest);
			return;
		}
		//not a constant condition, generate code
		ceIns = ctx.arch.getUnlinkedInstruction();
		riIns = ctx.arch.getUnlinkedInstruction();
		afterwards = ctx.arch.getUnlinkedInstruction();
		le.genOutputCondJmp(riIns, false, ceIns, ctx);
		ctx.arch.appendInstruction(ceIns);
		ce.genOutputCondJmp(jumpDest, isTrue, elseDest, ctx);
		ctx.arch.genJmp(afterwards);
		ctx.arch.appendInstruction(riIns);
		ri.genOutputCondJmp(jumpDest, isTrue, elseDest, ctx);
		ctx.arch.appendInstruction(afterwards);
	}
	
	private boolean nullCopy(Expr to, Expr from, Context ctx)
	{
		int res;
		
		res = from.getRegType(ctx);
		if (res == StdTypes.T_PTR)
			to.baseType = StdTypes.T_NNPT;
		else if (res == StdTypes.T_DPTR)
			to.baseType = StdTypes.T_NDPT;
		else
		{
			printPos(ctx, "not a pointer type");
			return false;
		}
		return true;
	}
}
