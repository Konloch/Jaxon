/* Copyright (C) 2010, 2012 Stefan Frenz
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
 * StForEnh: enhanced for-loop of jdk1.5
 *
 * @author S. Frenz
 * @version 121017 added code printer support for labels
 * version 120923 added support for code printer
 * version 101015 adopted changed Expr
 * version 100922 added F_LOOPEND
 * version 100813 removed unneeded variables
 * version 100413 added source hint for condition test
 * version 100412 adopted changed ExDeArray
 * version 100411 initial version
 */

public class StForEnh extends StLoop
{
	protected StVrbl var; //declaration of
	protected Expr iter;
	private ExDeArray iterDeArray;
	private Expr iterator, hasNext, next;
	private int valOffset, iterPtrOffset, stopPtrOffset;
	private boolean reachesUpdate;
	
	protected StForEnh(StBreakable io, StringList ila, int fid, int il, int ic)
	{
		super(io, ila, fid, il, ic);
	}
	
	public void printBreakableStatement(CodePrinter prnt)
	{
		prnt.stmtForEnh(var, iter, loStmt);
	}
	
	protected int innerResolve(int flowCode, Unit unitContext, Mthd mthdContext, Context ctx)
	{
		Vrbl oldVarState = mthdContext.vars;
		int flags = getExprFromStmtFlowCode(flowCode) | Expr.RF_CHECKREAD;

		// An array needs two addresses. An iterator needs the object and its interface map.
		stopPtrOffset = -(mthdContext.varSize += (ctx.arch.relocBytes + ctx.arch.stackClearBits) & ~ctx.arch.stackClearBits);
		iterPtrOffset = -(mthdContext.varSize += (ctx.arch.relocBytes + ctx.arch.stackClearBits) & ~ctx.arch.stackClearBits);

		if ((var.resolve(0, unitContext, mthdContext, ctx) & FA_ERROR) != 0)
			return FA_ERROR; //var-decl may not change flow

		// The loop variable comes into scope in the body, after evaluating the source.
		mthdContext.vars = oldVarState;

		if (!iter.resolve(unitContext, mthdContext, flags, null, ctx))
			return FA_ERROR;

		TypeRef type = var.varList.type;
		Expr element;

		if (iter.arrDim > 0)
		{
			iterDeArray = new ArrayElement(iter, iterPtrOffset);
			TypeRef preferredElement = iter.baseType > 0 && iter.arrDim == 1 ? null : type;

			if (!iterDeArray.resolveElement(unitContext, mthdContext, flags, preferredElement, ctx))
				return FA_ERROR;

			element = iterDeArray;
		}
		else
		{
			if (!resolveIterator(unitContext, mthdContext, flags, type, ctx))
				return FA_ERROR;

			element = next;
		}

		if ((mthdContext.marker & Marks.K_EXPC) == 0 && element.typeSpecial == TypeRef.S_NOSPECIAL &&
				!element.isStructType() && !element.isFlashType())
		{
			Expr converted = Boxing.convert(element, type, unitContext, mthdContext, ctx);

			if (converted == element && type.baseType != element.baseType && type.baseType != TypeRef.T_CHAR &&
					element.getBaseTypeConvertionType(type, false) != null)
				converted = ExEnc.getConvertedResolvedExpr(element, type, unitContext, ctx);

			if (converted == null)
				return FA_ERROR;

			if (converted != element)
				element = next = converted;
		}

		if (type.compareType(element, false, ctx) != TypeRef.C_EQ &&
				(element.typeSpecial != TypeRef.S_NOSPECIAL || element.isStructType() || element.isFlashType() ||
				!Generics.assignable(type, element, ctx)))
		{
			type.printPos(ctx, "enhanced for loop requires ");
			type.printType(ctx.out);
			ctx.out.print(", found ");
			element.printType(ctx.out);
			return FA_ERROR;
		}

		if (next != null && (next = ExEnc.adapt(next, type, unitContext, ctx)) == null)
			return FA_ERROR;

		VrblStateList preState = enterLoop(mthdContext, ctx);

		// The source may be empty even if every iteration returns.
		saveLoopExit(mthdContext, ctx);

		mthdContext.vars = var.varList;
		valOffset = var.varList.relOff;
		var.varList.modifier |= Modifier.MF_ISWRITTEN;
		flowCode = resolveBody(flowCode, unitContext, mthdContext, ctx);
		mthdContext.vars = oldVarState;

		if ((flowCode & FA_ERROR) != 0)
			return FA_ERROR;

		reachesUpdate = (flowCode & FA_NEXT_IS_UNREACHABLE) == 0;
		return finishLoop(flowCode, preState, mthdContext, ctx);
	}

	private boolean resolveIterator(Unit unitContext, Mthd mthdContext, int flags, TypeRef type, Context ctx)
	{
		Unit iterable = ctx.defUnits.searchUnit("Iterable");
		TypeRef view = iterable != null && iter.baseType == TypeRef.T_QID ? Generics.view(iter, iterable, ctx) : null;

		if (view == null || !view.isIntfType() || iter.isStructType() || iter.isFlashType())
		{
			iter.printPos(ctx, "enhanced for loop requires an array or java.lang.Iterable, found ");
			iter.printType(ctx.out);
			return false;
		}

		Expr source = ExEnc.adapt(iter, view, unitContext, ctx);
		if (source == null)
			return false;

		iterator = call(new LoopValue(source, 0), "iterator");
		if (!iterator.resolve(unitContext, mthdContext, flags, null, ctx))
			return false;

		if (!iterator.isIntfType() || iterator.qid.unitDest != ctx.root.searchUnit(StringList.buildStringList("java.util.Iterator")))
		{
			iter.printPos(ctx, "Iterable.iterator() must return java.util.Iterator");
			return false;
		}

		LoopValue cursor = new LoopValue(iterator, iterPtrOffset);
		hasNext = call(cursor, "hasNext");
		next = call(cursor, "next");

		if (!hasNext.resolve(unitContext, mthdContext, flags, null, ctx))
			return false;

		if (!hasNext.isBoolType())
		{
			iter.printPos(ctx, "Iterator.hasNext() must return boolean");
			return false;
		}

		return next.resolve(unitContext, mthdContext, flags, type, ctx);
	}

	private ExDeRef call(Expr receiver, String name)
	{
		ExCall call = new ExCall(iter.fileID, iter.line, iter.col);
		call.id = name;

		ExDeRef result = new ExDeRef(iter.fileID, iter.line, iter.col);
		result.le = receiver;
		result.ri = call;
		return result;
	}

	// Conversions read the current element without evaluating the array expression again.
	private static class ArrayElement extends ExDeArray
	{
		private final int offset;

		private ArrayElement(Expr array, int offset)
		{
			super(array.fileID, array.line, array.col);

			le = array;
			this.offset = offset;
		}

		@Override
		public void genOutputVal(int reg, Context ctx)
		{
			int restore = ctx.arch.prepareFreeReg(0, 0, reg, StdTypes.T_PTR);
			int address = ctx.arch.allocReg();
			ctx.arch.genLoadVarVal(address, ctx.arch.regBase, null, offset, StdTypes.T_PTR);
			genOutputValOfElemAddr(reg, address, ctx);
			ctx.arch.deallocRestoreReg(address, reg, restore);
		}
	}

	private static class LoopValue extends Expr
	{
		private final Expr value;
		private final int offset;

		private LoopValue(Expr value, int offset)
		{
			super(value.fileID, value.line, value.col);

			this.value = value;
			this.offset = offset;
			getTypeOf(value);
		}

		@Override
		public boolean resolve(Unit unitContext, Mthd mthdContext, int resolveFlags, TypeRef preferredType, Context ctx)
		{
			return true;
		}

		@Override
		public void genOutputVal(int reg, Context ctx)
		{
			if (offset == 0)
				value.genOutputVal(reg, ctx);
			else
				ctx.arch.genLoadVarVal(reg, ctx.arch.regBase, null, offset, getRegType(ctx));
		}
	}

	private void store(Expr value, int offset, int type, Context ctx)
	{
		int restore = ctx.arch.prepareFreeReg(0, 0, 0, type);
		int reg = ctx.arch.allocReg();
		value.genOutputVal(reg, ctx);
		ctx.arch.genStoreVarVal(ctx.arch.regBase, null, offset, reg, type);
		ctx.arch.deallocRestoreReg(reg, 0, restore);
	}

	private void genIterator(Context ctx)
	{
		Instruction loopDest = ctx.arch.getUnlinkedInstruction();
		contDest = ctx.arch.getUnlinkedInstruction();
		breakDest = ctx.arch.getUnlinkedInstruction();

		int idFlow = ctx.arch.insertFlowHint(Architecture.F_BLOCKSTART, 0);
		store(iterator, iterPtrOffset, iterator.getRegType(ctx), ctx);
		ctx.arch.genJmp(contDest);

		ctx.arch.insertFlowHint(Architecture.F_LOOPSTART, idFlow);
		ctx.arch.appendInstruction(loopDest);
		store(next, valOffset, next.getRegType(ctx), ctx);
		loStmt.genOutput(ctx);

		ctx.arch.insertFlowHint(Architecture.F_CONDSTART, idFlow);
		ctx.arch.appendInstruction(contDest);
		ctx.arch.insertSourceHint(this);
		hasNext.genOutputCondJmp(loopDest, true, breakDest, ctx);

		ctx.arch.insertFlowHint(Architecture.F_LOOPEND, idFlow);
		ctx.arch.appendInstruction(breakDest);
		ctx.arch.insertFlowHint(Architecture.F_BLOCKEND, idFlow);
		contDest = breakDest = null;
	}
	
	protected void innerGenOutput(Context ctx)
	{
		if (iter.arrDim == 0)
		{
			genIterator(ctx);
			return;
		}

		Instruction loopDest = ctx.arch.getUnlinkedInstruction();
		breakDest = ctx.arch.getUnlinkedInstruction();
		contDest = reachesUpdate ? ctx.arch.getUnlinkedInstruction() : breakDest;
		int idFlow = ctx.arch.insertFlowHint(Architecture.F_BLOCKSTART, 0);

		int restore1 = ctx.arch.prepareFreeReg(0, 0, 0, StdTypes.T_PTR);
		int addr1 = ctx.arch.allocReg();
		int restore2 = ctx.arch.prepareFreeReg(addr1, 0, 0, StdTypes.T_PTR);
		int addr2 = ctx.arch.allocReg();
		iterDeArray.genOutputAddrFirstStopElem(addr1, addr2, ctx);
		ctx.arch.genStoreVarVal(ctx.arch.regBase, null, iterPtrOffset, addr1, StdTypes.T_PTR);

		if (reachesUpdate)
			ctx.arch.genStoreVarVal(ctx.arch.regBase, null, stopPtrOffset, addr2, StdTypes.T_PTR);

		int idCond = ctx.arch.genComp(addr1, addr2, StdTypes.T_PTR, Ops.C_EQ);
		ctx.arch.deallocRestoreReg(addr2, 0, restore2);
		ctx.arch.deallocRestoreReg(addr1, 0, restore1);
		ctx.arch.genCondJmp(breakDest, idCond);

		ctx.arch.insertFlowHint(Architecture.F_LOOPSTART, idFlow);
		ctx.arch.appendInstruction(loopDest);
		store(next == null ? iterDeArray : next, valOffset, var.varList.type.getRegType(ctx), ctx);
		loStmt.genOutput(ctx);

		if (reachesUpdate)
		{
			ctx.arch.insertFlowHint(Architecture.F_CONDSTART, idFlow);
			ctx.arch.appendInstruction(contDest);
			ctx.arch.insertSourceHint(this);
			restore1 = ctx.arch.prepareFreeReg(0, 0, 0, StdTypes.T_PTR);
			addr1 = ctx.arch.allocReg();
			ctx.arch.genLoadVarVal(addr1, ctx.arch.regBase, null, iterPtrOffset, StdTypes.T_PTR);
			ctx.arch.genLoadVarAddr(addr1, addr1, null, iterDeArray.getElemSize(ctx));
			ctx.arch.genStoreVarVal(ctx.arch.regBase, null, iterPtrOffset, addr1, StdTypes.T_PTR);

			restore2 = ctx.arch.prepareFreeReg(addr1, 0, 0, StdTypes.T_PTR);
			addr2 = ctx.arch.allocReg();
			ctx.arch.genLoadVarVal(addr2, ctx.arch.regBase, null, stopPtrOffset, StdTypes.T_PTR);
			idCond = ctx.arch.genComp(addr1, addr2, StdTypes.T_PTR, Ops.C_NE);
			ctx.arch.deallocRestoreReg(addr2, 0, restore2);
			ctx.arch.deallocRestoreReg(addr1, 0, restore1);
			ctx.arch.genCondJmp(loopDest, idCond);
			ctx.arch.insertFlowHint(Architecture.F_CONDEND, idFlow);
		}

		ctx.arch.insertFlowHint(Architecture.F_LOOPEND, idFlow);
		ctx.arch.appendInstruction(breakDest);
		ctx.arch.insertFlowHint(Architecture.F_BLOCKEND, idFlow);
		contDest = breakDest = null;
	}
}
