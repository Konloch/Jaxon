/* Copyright (C) 2007, 2008, 2009, 2010, 2012, 2015 Stefan Frenz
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
 * ExDeArray: array dereferenzation
 *
 * @author S. Frenz
 * @version 151019 fixed bound check for flash arrays
 * version 120925 added support for code printer
 * version 120228 cleaned up "import sjc." typo
 * version 101210 adopted changed Architecture
 * version 101101 adopted changed Architecture
 * version 101015 adopted changed Expr
 * version 100929 allowed char as base type for array index
 * version 100512 adopted changed Modifier/Marks
 * version 100504 adopted changed Expr
 * version 100428 fixed interface array special
 * version 100426 added support for interface arrays
 * version 100413 fixed support for enhanced for loops in indirScalar mode
 * version 100412 fixed support for enhanced for loops
 * version 100411 separated address and value generation to support enhanced for loops
 * version 100319 allowed unlimited indices for struct inline arrays
 * version 100312 adopted changed TypeRef and added support for flash objects
 * version 091112 added support for explicitTypeConversion
 * version 091021 adopted changed modifier declarations
 * version 091005 adopted changed Expr with support for preferredType in resolving
 * version 091001 adopted changed memory interface
 * version 090724 adopted changed Expr
 * version 090718 adopted changed Expr
 * version 090702 fixed invalid address register recycling in genOutputAddr
 * version 090619 adopted changed Architecture
 * version 090207 added copyright notice
 * version 090206 adopted changed Expr.genOutputAssignTo
 * version 081021 adopted changed Architecture.genComp/genCondJmp
 * version 080525 adopted changed genCondJmp signature
 * version 080122 optimized push-pop-sequence for type-checking in assign
 * version 080119 added support for type-checking in assign
 * version 070909 optimized signature of Expr.resolve
 * version 070727 replaced exSubResolve by resolve as there is nothing done anymore
 * version 070628 adopted changes for "Expr extends TypeRef"
 * version 070528 optimized unit import check
 * version 070526 added support for inline arrays in instances
 * version 070331 added support for additional indirect scalars in SArray
 * version 070303 added support for movable indirect scalars
 * version 070208 fixed object array offset
 * version 070114 fixed SSA-relevent register duplication, reduced access level where possible
 * version 070113 adopted change of genCheckNull to genCompPtrToNull
 * version 070111 adapted change in printPos and compErr
 * version 070106 initial version
 */

public class ExDeArray extends Expr
{
	protected Expr le, ind;
	boolean initializerElement, countedElement;
	private UnitList runtimeClass;
	private ExCheckType intfConv;
	private Param bufferLength;
	private int bufferOffset;
	
	protected ExDeArray(int fid, int il, int ic)
	{
		super(fid, il, ic);
	}
	
	public void printExpression(CodePrinter codePrnt)
	{
		codePrnt.exprDeArray(le, ind);
	}
	
	public boolean resolve(Unit unitContext, Mthd mthdContext, int resolveFlags, TypeRef preferredElemType, Context ctx)
	{
		TypeRef preferredObjType = null;
		
		if (ind == null && preferredElemType != null)
		{
			preferredObjType = new TypeRef(fileID, line, col);
			preferredObjType.getTypeOf(preferredElemType);
			preferredObjType.arrDim++;
		}

		if (le instanceof ExVar && ind != null)
			((ExVar) le).bufferAccess = true;

		if (!le.resolve(unitContext, mthdContext, resolveFlags | RF_CHECKREAD, preferredObjType, ctx))
			return false;

		if (le instanceof ExVar && ((ExVar) le).bufferLength != null)
		{
			bufferLength = ((ExVar) le).bufferLength;
			bufferOffset = ((JMthd) mthdContext).bufferOffset;
		}

		return resolveElement(unitContext, mthdContext, resolveFlags, preferredElemType, ctx);
	}

	protected boolean resolveElement(Unit unitContext, Mthd mthdContext, int resolveFlags, TypeRef preferredElemType, Context ctx)
	{
		countedElement = false;

		if (le.arrDim < 1)
		{
			printPos(ctx, "left side is not an array");
			return false;
		}

		if (ind != null)
		{ //ind==null only for internally inserted ExDeArrays
			if (!ind.resolve(unitContext, mthdContext, resolveFlags | RF_CHECKREAD, null, ctx))
			{
				ctx.out.print(" in array-deref");
				return false;
			}

			if ((mthdContext.marker & Marks.K_EXPC) == 0)
			{
				ind = Boxing.arrayIndex(ind, unitContext, mthdContext, ctx);

				if (ind == null)
					return false;
			}

			if (!ind.isIntType())
			{
				printPos(ctx, "need int-type in array-deref");
				return false;
			}
		}

		// A loop can use an array bound, but indexing requires an array type.
		if (le.param != null && le.arrDim == le.param.bound.arrDim)
		{
			if (ind != null)
			{
				le.printPos(ctx, "assign the captured value to an array variable before indexing");
				return false;
			}

			getTypeOf(le.param.bound);
		}
		else
			getTypeOf(le);
		arrDim--;

		// Enhanced loops load directly into the loop variable, including its interface map.
		TypeRef resultType = ind == null && preferredElemType != null ? preferredElemType : this;

		if (resultType.isIntfType())
		{
			intfConv = new ExCheckType(fileID, line, col);
			if (!intfConv.prepareObjectConversion(ctx.objectType, resultType, unitContext, ctx))
				return false;
		}

		if (ctx.dynaMem && (ctx.runtimeNull || ind != null && (ctx.runtimeBound || ctx.doArrayStoreCheck)))
			runtimeClass = unitContext.getRefUnit(ctx.rteDynamicRuntime, true);

		return true;
	}
	
	public boolean canGenAddr(Unit unitContext, boolean allowSpecialWriteAccess, int resolveFlags, Context ctx)
	{
		if (ctx.dynaMem && ctx.doArrayStoreCheck && runtimeClass == null)
			runtimeClass = unitContext.getRefUnit(ctx.rteDynamicRuntime, true);
		return true;
	}
	
	public void genOutputAddr(int reg, Context ctx)
	{
		genOutputAddr(0, reg, 0, 0, null, ctx);
	}
	
	protected void genOutputAddrFirstStopElem(int firstAddrReg, int stopAddrReg, Context ctx)
	{
		genOutputAddr(0, stopAddrReg, firstAddrReg, 0, null, ctx);
	}
	
	protected int getElemSize(Context ctx)
	{
		int regType;
		if (le.typeSpecial > 0)
		{ //valid struct array special
			if (baseType > 0)
				return TypeRef.getMinSize(baseType);
			else if (baseType == TypeRef.T_QID)
				return qid.unitDest.instScalarTableSize;
		}
		//normal element or invalid struct array special (will stop the compiler in genOutputAddr)
		return (regType = getRegType(ctx)) == StdTypes.T_PTR || regType == StdTypes.T_DPTR ? -ctx.arch.relocBytes : TypeRef.getMinSize(regType);
	}
	
	public int getAssignType(Context ctx)
	{
		return (baseType < 0 || arrDim > 0) ? StdTypes.T_PTR : baseType;
	}
	
	private void genOutputAddr(int lePtr, int addrReg, int elem0Reg, int newValueReg, Expr newValue, Context ctx)
	{ //if elem0Reg!=0, put addr stop-element in addrReg and addr of first element in elem0Reg
		int obj, objRestore = 0, pos, restore, index, size, lenPos = ctx.rteSArrayLength, condHnd;
		int indirBaseObj = 0, indirRestore = 0;
		Unit container = ctx.rteSArray;
		AccVar inlDecl;
		Instruction excCheckDone;
		
		if (lePtr == 0)
		{ //left side is not needed after outputAddr
			objRestore = ctx.arch.prepareFreeReg(newValueReg, 0, elem0Reg == 0 ? addrReg : 0, StdTypes.T_PTR);
			obj = ctx.arch.allocReg();
		}
		else
			obj = lePtr; //remember pointer to array for caller

		le.genOutputVal(obj, ctx);

		switch (le.typeSpecial)
		{
			case TypeRef.S_FLASHINLARR: //flash instance inline array
			case TypeRef.S_INSTINLARR: //instance inline array
				if ((inlDecl = le.getDestVar()) == null)
				{
					compErr(ctx, "could not resolve variable of inline array");
					return;
				}
				lenPos = inlDecl.relOff;
				container = inlDecl.owner;
				//no break
			case TypeRef.S_FLASHREF: //flash instance array (both normal and inline)
			case TypeRef.S_NOSPECIAL: //instance array (both normal and inline)
				size = getElemSize(ctx);
				restore = ctx.arch.prepareFreeReg(obj, newValue == null ? addrReg : newValueReg, 0, StdTypes.T_INT);
				index = ctx.arch.allocReg();

				if (elem0Reg == 0)
					ind.genOutputVal(index, ctx);

				// A simple assignment evaluates its value before either array check.
				if (newValue != null)
				{
					newValue.genOutputVal(newValueReg, ctx);
					ctx.arch.genSaveFloating(newValue.getRegType(ctx));
				}

				if (bufferLength != null)
				{
					genBufferAddress(addrReg, obj, index, ctx);
					ctx.arch.deallocRestoreReg(index, 0, restore);
					break;
				}

				// The counted loop already checked this reference when loading its length.
				if (!countedElement)
					ExDeRef.genNullCheck(obj, runtimeClass, ctx);

				if (elem0Reg == 0)
				{ //normal de-array
					if (ctx.doBoundCheck && !initializerElement && !countedElement && !indexInBounds(ctx))
					{
						excCheckDone = ctx.arch.getUnlinkedInstruction();
						if (le.typeSpecial == TypeRef.S_FLASHINLARR || le.typeSpecial == TypeRef.S_FLASHREF)
							ctx.arch.nextValInFlash();
						ctx.arch.genCheckBounds(obj, index, lenPos, excCheckDone);
						if (ctx.runtimeBound)
						{
							if (ctx.dynaMem)
							{
								ctx.arch.genSaveUnitContext();
								ctx.arch.genPush(obj, StdTypes.T_PTR);
								ctx.arch.genPush(index, StdTypes.T_INT);
								ctx.arch.genLoadUnitContext(ctx.arch.regClss, runtimeClass.relOff);
								ctx.arch.genCall(ctx.rteDRBoundExcMd.relOff, ctx.arch.regClss, ctx.rteDRBoundExcMd.parSize);
								ctx.arch.genRestUnitContext();
							}
							else
							{
								ctx.arch.genPush(obj, StdTypes.T_PTR);
								ctx.arch.genPush(index, StdTypes.T_INT);
								ctx.arch.genCallConst(ctx.rteDRBoundExcMd, ctx.rteDRBoundExcMd.parSize);
							}
						}
						else
							ctx.arch.genNativeBoundException();
						ctx.arch.appendInstruction(excCheckDone);
					}

					if (newValue != null)
					{
						ctx.arch.genRestFloating(newValue.getRegType(ctx), false);

						if (needsStoreCheck(newValue, ctx))
							genCheckArrayStore(obj, newValueReg, ctx);
					}
				}
				else
					ctx.arch.genLoadVarVal(index, obj, null, lenPos, StdTypes.T_INT); //calculate address of stop element

				if (size > 0)
				{ //scalars
					if (ctx.indirScalars)
					{ //movable indirect scalars
						indirBaseObj = obj;
						indirRestore = ctx.arch.prepareFreeReg(index, obj, addrReg, StdTypes.T_PTR);
						obj = ctx.arch.allocReg();
						ctx.arch.genLoadVarVal(obj, indirBaseObj, null, ctx.indirScalarAddrOff, StdTypes.T_PTR);
						pos = container.instIndirScalarTableSize;
					}
					else
						pos = container.instScalarTableSize; //normal scalars
				}
				else
					pos = -(container.instRelocTableEntries + 1) * ctx.arch.relocBytes; //relocs

				genElementAddress(addrReg, obj, index, pos, size, ctx);

				if (indirBaseObj != 0)
				{
					ctx.arch.deallocRestoreReg(obj, addrReg, indirRestore);
					obj = indirBaseObj;
				}

				if (elem0Reg != 0)
				{ //also get address of first element
					if (ctx.indirScalars && size > 0)
					{
						ctx.arch.genLoadVarVal(elem0Reg, obj, null, ctx.indirScalarAddrOff, StdTypes.T_PTR);
						if (pos != 0)
							ctx.arch.genLoadVarAddr(elem0Reg, elem0Reg, null, pos);
					}
					else
						ctx.arch.genLoadVarAddr(elem0Reg, obj, null, pos);
				}
				ctx.arch.deallocRestoreReg(index, 0, restore);
				break;
			default: //struct inline array with positive limited index
				if (le.typeSpecial < 0)
				{
					compErr(ctx, "ExDeArray.genOutputAddr with unknown typeSpecial");
					return;
				}
				//no break
			case TypeRef.S_STRUCTARRDONTCHECK: //struct inline array with unlimited index
			case TypeRef.S_STRUCTARRNOTSPEC: //struct inline array with unlimited index
				if (baseType > 0)
					size = TypeRef.getMinSize(baseType);
				else if (baseType == TypeRef.T_QID)
					size = qid.unitDest.instScalarTableSize;
				else
				{
					compErr(ctx, "ExDeArray.genOutputAddr with invalid struct-deref");
					return;
				}
				if (elem0Reg == 0 && ind.calcConstantType(ctx) == StdTypes.T_INT)
				{ //only relevant in normal mode
					pos = ind.getConstIntValue(ctx);
					if (le.typeSpecial > 0 && (pos < 0 || pos >= le.typeSpecial))
					{
						compErr(ctx, "constant index exceeds bounds of inlined array");
						return;
					}
					pos *= size;
					ctx.arch.genLoadVarAddr(addrReg, obj, null, pos);
				}
				else
				{
					restore = ctx.arch.prepareFreeReg(obj, addrReg, 0, StdTypes.T_INT);
					index = ctx.arch.allocReg();
					if (elem0Reg == 0)
					{ //normal de-array
						ind.genOutputVal(index, ctx);
						if (ctx.doBoundCheck && le.typeSpecial > 0)
						{ //insert check for array index
							excCheckDone = ctx.arch.getUnlinkedInstruction();
							condHnd = ctx.arch.genCompValToConstVal(index, le.typeSpecial, StdTypes.T_INT, Ops.C_BO);
							ctx.arch.genCondJmp(excCheckDone, condHnd);
							if (ctx.runtimeBound)
							{
								if (ctx.dynaMem)
								{
									ctx.arch.genSaveUnitContext();
									ctx.arch.genPush(obj, StdTypes.T_PTR);
									ctx.arch.genPush(index, StdTypes.T_INT);
									ctx.arch.genLoadUnitContext(ctx.arch.regClss, runtimeClass.relOff);
									ctx.arch.genCall(ctx.rteDRBoundExcMd.relOff, ctx.arch.regClss, ctx.rteDRBoundExcMd.parSize);
									ctx.arch.genRestUnitContext();
								}
								else
								{
									ctx.arch.genPush(obj, StdTypes.T_PTR);
									ctx.arch.genPush(index, StdTypes.T_INT);
									ctx.arch.genCallConst(ctx.rteDRBoundExcMd, ctx.rteDRBoundExcMd.parSize);
								}
							}
							else
								ctx.arch.genNativeBoundException();
							ctx.arch.appendInstruction(excCheckDone);
						}
					}
					else
					{ //first and stop element
						if (le.typeSpecial <= 0)
						{
							le.printPos(ctx, "can not generate last element of STRUCT-array with undefined length");
							ctx.out.println();
							ctx.err = true;
							//no return because clean up of register is required
						}
						ctx.arch.genLoadConstVal(index, le.typeSpecial, StdTypes.T_INT);
					}
					if (elem0Reg != 0)
						ctx.arch.genDup(elem0Reg, obj, StdTypes.T_PTR); //also get address of first element
					ctx.arch.genLoadDerefAddr(addrReg, obj, index, 0, size);
					ctx.arch.deallocRestoreReg(index, 0, restore);
				}
				break;
		}
		if (lePtr == 0)
			ctx.arch.deallocRestoreReg(obj, addrReg, objRestore);
	}
	
	private boolean indexInBounds(Context ctx)
	{
		Expr array = le;
		while (array instanceof ExEnc && ((ExEnc) array).convertTo == null)
			array = ((ExEnc) array).ex;

		if (!(array instanceof ExNew) || !((ExNew) array).asArray)
			return false;

		// Only the first dimension describes the newly allocated array itself.
		Expr length = ((ExNew) array).par.expr;
		if (length.calcConstantType(ctx) != StdTypes.T_INT)
			return false;

		Expr limit = ind;
		if (ind instanceof ExBin && ((ExBin) ind).op == (Ops.S_ARI << 16 | Ops.A_AND))
		{
			ExBin mask = (ExBin) ind;
			limit = mask.ri.calcConstantType(ctx) == StdTypes.T_INT ? mask.ri : mask.le;
		}

		if (limit.calcConstantType(ctx) != StdTypes.T_INT)
			return false;

		int value = limit.getConstIntValue(ctx);
		return value >= 0 && value < length.getConstIntValue(ctx);
	}

	private void genElementAddress(int addr, int obj, int index, int pos, int size, Context ctx)
	{
		// Keep the original index for the bounds check. ARM7 needs a byte-sized displacement magnitude.
		if (ind != null && ind.calcConstantType(ctx) == StdTypes.T_INT)
		{
			int value = ind.getConstIntValue(ctx);
			long offset = pos + (long) value * size;
			if (value >= 0 && offset >= -255 && offset <= 255)
			{
				ctx.arch.genLoadVarAddr(addr, obj, null, (int) offset);
				return;
			}
		}


		ctx.arch.genLoadDerefAddr(addr, obj, index, pos, size);
	}

	private void genBufferAddress(int addr, int obj, int index, Context ctx)
	{
		Instruction invalid = ctx.arch.getUnlinkedInstruction();
		Instruction done = ctx.arch.getUnlinkedInstruction();
		int restore = ctx.arch.prepareFreeReg(obj, index, 0, StdTypes.T_INT);
		int length = ctx.arch.allocReg();

		ctx.arch.genCondJmp(invalid, ctx.arch.genCompPtrToNull(obj, Ops.C_EQ));
		ctx.arch.genCondJmp(invalid, ctx.arch.genCompValToConstVal(index, 0, StdTypes.T_INT, Ops.C_LW));
		ctx.arch.genLoadVarVal(length, ctx.arch.regBase, null, bufferLength.relOff, StdTypes.T_INT);
		ctx.arch.genCondJmp(invalid, ctx.arch.genComp(index, length, StdTypes.T_INT, Ops.C_GE));
		ctx.arch.genLoadDerefAddr(addr, obj, index, 0, 1);
		ctx.arch.genJmp(done);

		// Never read a Jaxon array header from a caller's byte pointer.
		ctx.arch.appendInstruction(invalid);
		ctx.arch.genLoadVarAddr(addr, ctx.arch.regBase, null, bufferOffset);
		ctx.arch.genLoadConstVal(length, 0, StdTypes.T_BYTE);
		ctx.arch.genAssign(addr, length, StdTypes.T_BYTE);
		ctx.arch.appendInstruction(done);
		ctx.arch.deallocRestoreReg(length, 0, restore);
	}

	public void genOutputPrepareAssignTo(int destReg, int newValueReg, Expr newValueEx, Context ctx)
	{
		// Compound assignments need the checked element address to read the old value.
		if (le.typeSpecial == TypeRef.S_NOSPECIAL && !(newValueEx instanceof ExBoxAssign) && !(newValueEx instanceof ExStrAssign))
		{
			genOutputAddr(0, destReg, 0, newValueReg, newValueEx, ctx);
			return;
		}

		if (!needsStoreCheck(newValueEx, ctx))
		{
			super.genOutputPrepareAssignTo(destReg, newValueReg, newValueEx, ctx);
			return;
		}

		int restore = ctx.arch.prepareFreeReg(destReg, newValueReg, 0, StdTypes.T_PTR);
		int lePtr = ctx.arch.allocReg();
		genOutputAddr(lePtr, destReg, 0, 0, null, ctx);
		newValueEx.genOutputVal(newValueReg, ctx);
		genCheckArrayStore(lePtr, newValueReg, ctx);
		ctx.arch.deallocRestoreReg(lePtr, 0, restore);
	}

	private boolean needsStoreCheck(Expr value, Context ctx)
	{
		return ctx.doArrayStoreCheck && (value.isObjType() || value.isIntfType()) && !value.isConstZero();
	}

	private void genCheckArrayStore(int lePtr, int newValueReg, Context ctx)
	{
		if (ctx.reified != null && ctx.reified.arrayStore != null)
			ctx.reified.arrayStore.genGuard(newValueReg, lePtr, ctx);

		// Preserve the array, index and full assignment value, including any interface map.
		int restore = ctx.arch.ensureFreeRegs(0, 0, lePtr, newValueReg);

		if (ctx.dynaMem)
			ctx.arch.genSaveUnitContext();

		ctx.arch.genPush(lePtr, StdTypes.T_PTR);
		ctx.arch.genPush(newValueReg, StdTypes.T_PTR);

		if (ctx.dynaMem)
		{
			ctx.arch.genLoadUnitContext(ctx.arch.regClss, runtimeClass.relOff);
			ctx.arch.genCall(ctx.rteDRCheckArrayStoreMd.relOff, ctx.arch.regClss, ctx.rteDRCheckArrayStoreMd.parSize);
			ctx.arch.genRestUnitContext();
		}
		else
			ctx.arch.genCallConst(ctx.rteDRCheckArrayStoreMd, ctx.rteDRCheckArrayStoreMd.parSize);

		ctx.arch.deallocRestoreReg(0, 0, restore);
	}
	
	public void genOutputVal(int reg, Context ctx)
	{
		int restore, addr;
		
		restore = ctx.arch.prepareFreeReg(0, 0, reg, StdTypes.T_PTR);
		addr = ctx.arch.allocReg();
		genOutputAddr(addr, ctx);
		genOutputValOfElemAddr(reg, addr, ctx);
		ctx.arch.deallocRestoreReg(addr, reg, restore);
	}
	
	protected void genOutputValOfElemAddr(int reg, int addrReg, Context ctx)
	{
		if (qid != null && (qid.unitDest.modifier & Modifier.M_STRUCT) != 0)
		{ //struct de-array
			ctx.arch.genDup(reg, addrReg, StdTypes.T_PTR);
		}
		else if (intfConv != null)
		{ //interface de-array
			ctx.arch.genLoadVarVal(reg, addrReg, null, 0, StdTypes.T_PTR);
			intfConv.genIsType(reg, reg, true, ctx);
		}
		else
		{ //normal de-array
			if (le.typeSpecial == TypeRef.S_FLASHINLARR || le.typeSpecial == TypeRef.S_FLASHREF)
				ctx.arch.nextValInFlash();

			ctx.arch.genLoadVarVal(reg, addrReg, null, 0, getAssignType(ctx));
		}
	}
}
