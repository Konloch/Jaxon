/* Copyright (C) 2005, 2006, 2007, 2008, 2009, 2010, 2011, 2012 Stefan Frenz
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
import sjc.backend.arm.Thumb;
import sjc.backend.riscv.RISCV;
import sjc.compbase.*;
import sjc.debug.CodePrinter;
import sjc.frontend.ExVal;
import sjc.output.SharedLibrary;

/**
 * ExBin: binary expression
 *
 * @author S. Frenz
 * @version 120924 added support for code printer
 * version 110610 allowed struct compare to null
 * version 110509 added struct check in null type assignment
 * version 110307 fixed check for invalid types
 * version 101210 adopted changed Architecture
 * version 101102 made value output of boolean operation conforming to write once semantic
 * version 101028 added implicit conversions for assign+op if not in explicitConversion mode
 * version 101027 fixed implicit shift conversion check, adopted changed assign+op, added support for assign+bitshift
 * version 101024 fixed op in call to genUnaOp
 * version 101015 adopted changed Expr
 * version 100929 made use of implicit conversion code in TypeRef
 * version 100927 fixed unsignedness of chars
 * version 100512 adopted changed Modifier/Marks
 * version 100127 adopted renaming of *ariCall into binAriCall
 * version 100126 fixed implicit conversion for char types
 * version 091112 added support for explicitTypeConversion
 * version 091026 using new genBinOpConst* in Architecture
 * version 091005 adopted changed Expr with support for preferredType in resolving
 * version 091001 adopted changed memory interface
 * version 090724 adopted changed Expr
 * version 090719 adopted changed Expr
 * version 090619 adopted changed Architecture
 * version 090401 fixed register allocation in genOutputVal for reg==0 in assign with call
 * version 090219 fixed bug in genCondJmp for C_ISIMPL
 * version 090207 added copyright notice, changed genPushNull to genPushConstVal, optimized assign
 * version 090206 optimized assign structure to make use of changed Expr and Architecture
 * version 081023 optimized genOutputVal for assignments to addresses on stack
 * version 081021 adopted changed Architecture.genComp/genCondJmp
 * version 080727 fixed checkGenAriCall for parameterized assignments
 * version 080624 added object-test for arithmetic operators
 * version 080613 adopted hasEffect->effectType, optimized handling of constants
 * version 080525 adopted changed genCondJmp signature
 * version 080520 fixed different targets for ariCalls
 * version 080518 added check for constant expression before setting of dynamicAri-request, changed ariCall-op-par to byte
 * version 080517 optimized multiple-if towards single-switch, adopted changes of Architecture.ariLongCall to ariCall
 * version 080203 fixed genOutputVal for constant double expressions
 * version 080119 adopted changed signature of Expr.canGenAddr
 * version 080118 added support for type-checking in assign
 * version 070910 adopted changes in TypeRef.compareType
 * version 070909 optimized signature of Expr.resolve
 * version 070828 fixed implicit conversion for interface assignments
 * version 070813 fixed getConstLongVal
 * version 070812 added support for constant float/double results, basic checks for float/double
 * version 070809 adopted changed for float/double
 * version 070727 replaced exSubResolve by resolve as there is nothing done anymore
 * version 070628 adopted changes for "Expr extends TypeRef"
 * version 070625 renamed TypeRef.S_* to T_* to conform with StdTypes
 * version 070531 adopted removal of Architecture.genLoadFromMem
 * version 070526 better error message
 * version 070114 reduced access level where possible
 * version 070111 adapted change in printPos and compErr
 * version 070106 removed genOutputAddr
 * version 070101 adopted change in genCall
 * version 061229 removed access to firstInstr
 * version 061203 optimized calls to printPos and compErr
 * version 061202 adopted change of genCall
 * version 061102 added checks to prohibit instanceof-call for structs
 * version 060807 added support for call on arithmetic operation
 * version 060629 added support for call instead of ptr-assign
 * version 060628 added support for static compilation
 * version 060621 implicit conversion for object->interface
 * version 060607 initial version
 */

public class ExBin extends ExCheckType
{
	private final static String INVCALLGETCONST = "invalid call to getConst*Val";
	private final static String ARINOTOBJ = "arithmetic operators are not supported for object types";
	protected Expr le, ri;
	protected int op, rank;
	protected boolean unaryUpdate;
	private Expr concat;
	private Expr remainder;
	private Expr assignTarget;
	private ExRead assigned;
	private boolean genAssignCall, genAriCall;
	private boolean zeroDivisor;
	private int stringComparison;
	private char ariCallOp;
	
	protected ExBin(int iop, int ira, int fid, int il, int ic)
	{
		super(fid, il, ic);
		op = iop;
		rank = ira;
	}
	
	Expr referenceTarget()
	{
		Expr target = le;
		while (target instanceof ExEnc && ((ExEnc) target).convertTo == null)
			target = ((ExEnc) target).ex;

		return target;
	}

	// Only stores that retain the new reference can outlive the allocating frame.
	boolean retainedStore(Expr target, Context ctx)
	{
		if (genAssignCall || assignTarget != null || target.arenaAccess)
			return false;

		if (target instanceof ExDeArray)
			return ((ExDeArray) target).retainedStore(ctx);

		if (target instanceof ExDeRef)
			target = ((ExDeRef) target).ri;

		if (!(target instanceof ExVar) || target.arenaAccess)
			return false;

		AccVar field = target.getDestVar();
		return libraryReference(field, ctx) && field.type.getRegType(ctx) == StdTypes.T_PTR;
	}

	public void printExpression(CodePrinter codePrnt)
	{
		codePrnt.exprBin(le, ri, op >>> 16, op & 0xFFFF, rank);
	}
	
	public boolean resolve(Unit unitContext, Mthd mthdContext, int resolveFlags, TypeRef preferredType, Context ctx)
	{
		int opType = op >>> 16, opPar = op & 0xFFFF;
		resolveFlags |= RF_CHECKREAD;

		if (opType == Ops.S_LOG)
		{
			Condition condition = new Condition(mthdContext, ctx);

			if (!condition.resolveLogical(this, false, unitContext, resolveFlags))
				return false;

			condition.finish(true, true);
			return true;
		}

		if (!le.resolve(unitContext, mthdContext, ((opType != Ops.S_ASN || opPar != 0) ? resolveFlags : (resolveFlags & ~RF_CHECKREAD)), null, ctx)
				|| !ri.resolve(unitContext, mthdContext, resolveFlags, opType == Ops.S_ASN ? le : null, ctx))
			return false;

		return resolveOperands(unitContext, mthdContext, resolveFlags, ctx);
	}

	boolean resolveOperands(Unit unitContext, Mthd mthdContext, int resolveFlags, Context ctx)
	{
		int cmpRes, opType = op >>> 16, opPar = op & 0xFFFF;
		boolean change;
		Expr tmpEx;
		ExBoxAssign update = null;

		if ((mthdContext.marker & Marks.K_EXPC) == 0)
		{
			if ((opType == Ops.S_ASNARI || opType == Ops.S_ASNBSH) && !(opPar == Ops.A_PLUS && ExStrConcat.isString(ri, ctx)))
			{
				if (Boxing.primitive(le, ctx) != 0)
				{
					update = new ExBoxAssign(this);

					if (!update.resolve(unitContext, mthdContext, resolveFlags, null, ctx))
						return false;

					ri = update.result(unaryUpdate, unitContext, mthdContext, ctx);

					if (ri == null)
						return false;

					opType = Ops.S_ASN;
				}
				else if (le.baseType > 0 && le.arrDim == 0)
					ri = Boxing.unbox(ri, unitContext, mthdContext, ctx);
			}

			if (opType == Ops.S_ASN)
				ri = Boxing.convert(ri, le, unitContext, mthdContext, ctx);
			else if (requiresUnboxing(opType, opPar, ctx))
			{
				le = Boxing.unbox(le, unitContext, mthdContext, ctx);
				ri = Boxing.unbox(ri, unitContext, mthdContext, ctx);
			}

			if (le == null || ri == null)
				return false;
		}

		if ((opType == Ops.S_BSH || opType == Ops.S_ASNBSH) && !resolveShift(unitContext, mthdContext, ctx))
			return false;

		//try to get resulting type
		switch (opType)
		{ //resulting type depends on operator
			case Ops.S_ASN: //le has to be var and the resulting type has to match type of le
			case Ops.S_ASNARI:
			case Ops.S_ASNBSH: //mostly the same checks have to be done
				if (!le.canGenAddr(unitContext, false, resolveFlags, ctx))
				{
					printPos(ctx, "left side not valid as destination");
					return false;
				}

				if (opType != Ops.S_ASN && le.arrDim != 0)
				{
					printPos(ctx, ARINOTOBJ);
					return false;
				}

				if (opType == Ops.S_ASNARI && opPar == Ops.A_PLUS && (ExStrConcat.isString(le, ctx) || ExStrConcat.isString(ri, ctx)))
				{
					assignTarget = new ExStrAssign(le, ri, this, ctx);

					if (!assignTarget.resolve(unitContext, mthdContext, resolveFlags, null, ctx))
						return false;

					opType = Ops.S_ASN;
				}
				else if (needsNumericAssignment(opType, opPar, mthdContext, ctx))
				{
					if (le.getBaseTypeConvertible() == 0 || ri.getBaseTypeConvertible() == 0)
					{
						noImplicitConvert(ctx);
						return false;
					}

					// Compute at the promoted width before narrowing the result back to the target.
					assignTarget = new ExNumericAssign(le);
					int type = opType == Ops.S_ASNBSH ? Ops.S_BSH : Ops.S_ARI;
					ExBin operation = new ExBin(type << 16 | opPar, rank, fileID, line, col);
					operation.le = assignTarget;
					operation.ri = ri;

					if (!operation.resolveOperands(unitContext, mthdContext, resolveFlags, ctx))
						return false;

					ri = operation.baseType == le.baseType ? operation : ExEnc.getConvertedResolvedExpr(operation, le, unitContext, ctx);

					if (ri == null)
						return false;

					((JMthd) mthdContext).needsConcatSlot = true;
					opType = Ops.S_ASN;
				}
				else if (ri.baseType == T_NULL)
				{ //assign null-type
					if (!assignNullType(ctx))
						return false;
				}
				else if (opType != Ops.S_ASNBSH)
				{
					cmpRes = le.compareType(ri, true, ctx);

					if (cmpRes == TypeRef.C_NP || cmpRes == TypeRef.C_OT)
					{
						if ((mthdContext.marker & Marks.K_EXPC) != 0 || opType == Ops.S_ASN && !ExEnc.canAssignPrimitive(ri, le, ctx))
						{
							noImplicitConvert(ctx);
							return false;
						}

						if ((ri = ExEnc.getConvertedResolvedExpr(ri, le, unitContext, ctx)) == null)
							return false;
					}
				}

				getTypeOf(le); //required for checkAriBasicsAndCall

				if (opType == Ops.S_ASN && assignTarget == null && (isObjType() || isIntfType()))
				{
					AccVar field = le.getDestVar();
					TypeRef storage = field == null ? le : field.type;

					if (storage.param != null && !ri.isNullType() && !Generics.reference(ri, true, ctx))
						return false;

					if ((mthdContext.marker & Marks.K_NUCH) == 0)
						SJava.checkUnchecked(le, ri, ctx);

					if ((ri = ExEnc.adapt(ri, storage, unitContext, ctx)) == null)
						return false;

					if ((storage.isIntfType() || isIntfType()) && ExRead.required(storage, this, null, ctx))
					{
						assigned = new ExRead(this, storage);
						if (!assigned.prepare(unitContext, ctx))
							return false;
					}
				}

				if (update != null)
					assignTarget = update;

				if (ctx.reified != null && opType == Ops.S_ASN && (isObjType() || isIntfType()))
					assignTarget = ExFieldWrite.checked(le, ri, assignTarget, ctx);

				if ((le.isObjType() || le.isIntfType()) && (ctx.assignCall || (ctx.assignHeapCall && !le.isAddrOnStack())))
				{
					if (ctx.dynaMem)
						runtimeClass = unitContext.getRefUnit(ctx.rteDynamicRuntime, true);
					genAssignCall = true;
				}
				else if (opType == Ops.S_ASNARI)
				{
					if (baseType < 0)
					{
						printPos(ctx, ARINOTOBJ);
						return false;
					}

					if (!checkAriBasicsAndCall(opPar, unitContext, mthdContext, ctx))
						return false;
				}

				effectType = EF_NORM;
				break;
			case Ops.S_CMP: //if types are equal or convertable, the result is a boolean value
				if (opPar == Ops.C_INOF)
				{ //instanceof
					if (!Generics.reifiable(ri))
					{
						if (ctx.reified != null)
							genericCheck = ctx.reified.check(ri, unitContext);

						if (genericCheck == null)
						{
							ri.printPos(ctx, "instanceof requires a reifiable type, found ");
							ri.printType(ctx.out);
							return false;
						}
					}

					if (le.isNullType())
						le = ExEnc.adapt(le, ctx.objectType, unitContext, ctx);
					else if (le.baseType != T_QID && le.arrDim == 0)
					{
						printPos(ctx, "only objects can be instanceof a class");
						return false;
					}
					else if (le.compareType(ri, true, ctx) == TypeRef.C_NP && !Generics.comparable(le, ri, ctx))
					{
						printPos(ctx, "incompatible types in instanceof");
						return false;
					}

					if (!prepareObjectConversion(le.isNullType() ? ctx.objectType : le, ri, unitContext, ctx))
						return false;

					if (genericCheck != null)
						checkMode = C_ISINST;
				}
				else
				{ //all other compares
					if (opPar != Ops.C_EQ && opPar != Ops.C_NE && (le.getBaseTypeConvertible() == 0 || ri.getBaseTypeConvertible() == 0))
					{
						printPos(ctx, "ordered comparisons require numeric operands");
						return false;
					}

					if (le.baseType == T_VOID || ri.baseType == T_VOID)
					{
						printPos(ctx, "cannot compare void");
						return false;
					}

					if (le.baseType == T_NULL)
					{
						if (ri.baseType == T_NULL)
						{ //compare constant null with constant null ?!?
							printPos(ctx, "warning: expensive constant expression");
							ctx.out.println();
							ri.baseType = le.baseType = T_NNPT;
						}
						else if (!le.isConstZero())
							le = ExEnc.adapt(le, ri, unitContext, ctx);
						else
						{
							//replace left and right side to have the "null" on the right one
							tmpEx = le;
							le = ri;
							ri = tmpEx;
						}
					}

					if (ri.baseType == T_NULL)
					{ //check null-type
						if (!assignNullType(ctx))
							return false;
					}
					else if (le.compareType(ri, true, ctx) == TypeRef.C_NP && !Generics.comparable(le, ri, ctx))
					{
						if ((mthdContext.marker & Marks.K_EXPC) != 0)
						{
							noImplicitConvert(ctx);
							return false;
						}

						if (!checkImplicitIntBaseTypeConversion(unitContext, ctx))
							return false;
					}
				}

				if ((opPar == Ops.C_EQ || opPar == Ops.C_NE) && le.baseType == T_QID)
				{
					ExStr left = ExStr.getConstant(le, ctx);
					ExStr right = ExStr.getConstant(ri, ctx);

					// Only constant strings are guaranteed to share the interned instance.
					if (left != null && right != null)
						stringComparison = left.value.equals(right.value) == (opPar == Ops.C_EQ) ? 1 : -1;
				}

				if (le.calcConstantType(ctx) != 0 && ri.calcConstantType(ctx) == 0)
				{
					change = false;
					switch (opPar)
					{ //if left side is constant and right side is not, try to change sides
						case Ops.C_GE:
							opPar = Ops.C_LE;
							change = true;
							break;
						case Ops.C_GT:
							opPar = Ops.C_LW;
							change = true;
							break;
						case Ops.C_LE:
							opPar = Ops.C_GE;
							change = true;
							break;
						case Ops.C_LW:
							opPar = Ops.C_GT;
							change = true;
							break;
						case Ops.C_EQ:
						case Ops.C_NE:
							change = true;
							break;
					}
					if (change)
					{
						tmpEx = le;
						le = ri;
						ri = tmpEx;
						op = (Ops.S_CMP << 16) | opPar;
					}
				}
				baseType = TypeRef.T_BOOL;
				break;
			case Ops.S_ARI: //types have to be equal or convertable
				if (opPar == Ops.A_PLUS && (ExStrConcat.isString(le, ctx) || ExStrConcat.isString(ri, ctx)))
				{
					concat = ExStr.concat(le, ri, fileID, line, col, ctx);

					if (concat == null)
						concat = ExStrConcat.create(le instanceof ExBin ? ((ExBin) le).concat : null, le, ri, this, ctx);
					else if (!ctx.doNotInsertConstantObjectsDuringResolve && (resolveFlags & RF_DEAD_CODE) == 0)
					{
						discardFoldedString(ri, unitContext);
						discardFoldedString(le, unitContext);
					}

					if (!concat.resolve(unitContext, mthdContext, resolveFlags, null, ctx))
						return false;

					getTypeOf(concat);
					return true;
				}

				if ((mthdContext.marker & Marks.K_EXPC) == 0 && !checkImplicitIntBaseTypeConversion(unitContext, ctx))
					return false;
				switch (le.compareType(ri, true, ctx))
				{
					case TypeRef.C_NP:
						noImplicitConvert(ctx);
						return false;
					case TypeRef.C_EQ:
					case TypeRef.C_TT:
						getTypeOf(le);
						break;
					case TypeRef.C_OT:
						getTypeOf(ri);
						break;
					default:
						noImplicitConvert(ctx);
						return false;
				}

				if (baseType < 0 || arrDim != 0)
				{
					printPos(ctx, ARINOTOBJ);
					return false;
				}

				if (!checkAriBasicsAndCall(opPar, unitContext, mthdContext, ctx))
					return false;

				if (le.calcConstantType(ctx) != 0 && ri.calcConstantType(ctx) == 0)
					switch (opPar)
					{ //if left side is constant and right side is not, try to change sides
						case Ops.A_AND:
						case Ops.A_OR:
						case Ops.A_XOR:
						case Ops.A_MUL:
						case Ops.A_PLUS:
							tmpEx = le;
							le = ri;
							ri = tmpEx;
							break;
					}
				break;
			case Ops.S_BSH:
				if ((mthdContext.marker & Marks.K_EXPC) == 0 && le.baseType != T_INT && le.baseType != T_LONG)
				{
					if ((le = ExEnc.getConvertedResolvedExpr(le, ctx.intType, unitContext, ctx)) == null)
						return false;
				}

				getTypeOf(le);
				break;
			case Ops.S_LOG: //logical operators need boolean values as operands and have boolean result
				if (!le.isBoolType() || !ri.isBoolType())
				{
					noImplicitConvert(ctx);
					return false;
				}
				baseType = T_BOOL;
				break;
			default:
				ctx.out.println("### ExBin.exSubResolve doesn't check all types");
				ctx.err = true;
				return false;
		}

		return true;
	}

	private boolean resolveShift(Unit unitContext, Mthd mthdContext, Context ctx)
	{
		if (le.arrDim != 0 || le.baseType < T_BYTE || le.baseType > T_LONG)
		{
			printPos(ctx, "left operand of shift has to be byte, short, char, int or long");
			return false;
		}

		if (ri.isIntType())
			return true;

		if ((mthdContext.marker & Marks.K_EXPC) != 0 || ri.arrDim != 0 || ri.baseType < T_BYTE || ri.baseType > T_LONG)
		{
			printPos(ctx, "right operand of shift has to be an integer");
			return false;
		}

		// Only the low five or six bits of the distance are used, even for a long.
		ri = ExEnc.getConvertedResolvedExpr(ri, ctx.intType, unitContext, ctx);
		return ri != null;
	}

	private boolean resolveRemainder(Unit unitContext, Mthd mthdContext, Context ctx)
	{
		Unit helper = ctx.rte.searchUnit("FloatingPoint");

		if (helper == null)
		{
			printPos(ctx, "floating-point remainder requires rte.FloatingPoint");
			return false;
		}

		ExVar owner = new ExVar(helper.name, fileID, line, col);
		owner.baseType = StdTypes.T_DESC;
		owner.qid = helper.getQIDTo();

		ExCall call = new ExCall(fileID, line, col);
		call.id = "remainder";
		call.par = new FilledParam(new Boxing.Operand(le), le.fileID, le.line, le.col);
		call.par.nextParam = new FilledParam(new Boxing.Operand(ri), ri.fileID, ri.line, ri.col);

		ExDeRef access = new ExDeRef(fileID, line, col);
		access.le = new Boxing.Operand(owner);
		access.ri = call;

		if (!access.resolve(unitContext, mthdContext, RF_CHECKREAD, null, ctx))
			return false;

		if (access.baseType != baseType || access.arrDim != 0 || (call.dest.modifier & Modifier.M_STAT) == 0)
		{
			printPos(ctx, "invalid rte.FloatingPoint.remainder method");
			return false;
		}

		remainder = access;
		return true;
	}

	private static void discardFoldedString(Expr expr, Unit unitContext)
	{
		while (expr instanceof ExEnc && ((ExEnc) expr).convertTo == null)
			expr = ((ExEnc) expr).ex;

		if (expr instanceof ExBin)
			expr = ((ExBin) expr).concat;

		if (expr instanceof ExStr && expr == unitContext.constObjList)
			unitContext.constObjList = unitContext.constObjList.nextConstInit;
	}

	private boolean requiresUnboxing(int opType, int opPar, Context ctx)
	{
		if (opType == Ops.S_CMP)
		{
			if (opPar == Ops.C_EQ || opPar == Ops.C_NE)
				return le.baseType > 0 && le.arrDim == 0 || ri.baseType > 0 && ri.arrDim == 0;

			return opPar != Ops.C_INOF;
		}

		if (opType == Ops.S_ARI)
			return opPar != Ops.A_PLUS || !ExStrConcat.isString(le, ctx) && !ExStrConcat.isString(ri, ctx);

		return opType == Ops.S_BSH || opType == Ops.S_LOG;
	}

	private TypeRef promotedType(Context ctx)
	{
		return ri.getBaseTypeConvertionType(le.getBaseTypeConvertionType(ctx.intType, true), true);
	}

	private boolean needsNumericAssignment(int opType, int opPar, Mthd mthdContext, Context ctx)
	{
		if (opType == Ops.S_ASNBSH)
			return (mthdContext.marker & Marks.K_EXPC) == 0 && (le.baseType == T_BYTE || le.baseType == T_SHRT || le.baseType == T_CHAR);

		if (opType != Ops.S_ASNARI)
			return false;

		if (opPar == Ops.A_MOD && (le.baseType == T_FLT || le.baseType == T_DBL || ri.baseType == T_FLT || ri.baseType == T_DBL))
			return true;

		if ((mthdContext.marker & Marks.K_EXPC) != 0)
			return false;

		TypeRef type = promotedType(ctx);
		return type != null && type.baseType != le.baseType;
	}

	private boolean checkImplicitIntBaseTypeConversion(Unit unitContext, Context ctx)
	{
		TypeRef dest = promotedType(ctx);

		if (dest != null)
		{
			if (le.baseType != dest.baseType && (le = ExEnc.getConvertedResolvedExpr(le, dest, unitContext, ctx)) == null)
				return false;

			return ri.baseType == dest.baseType || (ri = ExEnc.getConvertedResolvedExpr(ri, dest, unitContext, ctx)) != null;
		}

		if (le.isBoolType() && ri.isBoolType())
			return true;

		noImplicitConvert(ctx);
		return false;
	}
	
	private boolean checkAriBasicsAndCall(int opPar, Unit unitContext, Mthd mthdContext, Context ctx)
	{
		if (baseType == T_BOOL && opPar != Ops.A_AND && opPar != Ops.A_OR && opPar != Ops.A_XOR)
		{
			printPos(ctx, "invalid arithmetic operator for boolean");
			return false;
		}

		if (baseType != T_FLT && baseType != T_DBL && (opPar == Ops.A_DIV || opPar == Ops.A_MOD))
		{
			int constant = ri.calcConstantType(ctx);
			zeroDivisor = constant == T_INT && ri.getConstIntValue(ctx) == 0 || constant == T_LONG && ri.getConstLongValue(ctx) == 0L;

			// Even a literal division by zero throws only when the expression executes.
			if (zeroDivisor)
				return true;
		}

		switch (baseType)
		{
			case T_FLT:
			case T_DBL:
				switch (opPar)
				{
					case Ops.A_PLUS:
					case Ops.A_MINUS:
					case Ops.A_MUL:
					case Ops.A_DIV:
						break;
					case Ops.A_MOD:
						return ctx.arch instanceof RISCV || ctx.arch instanceof Thumb || calcConstantType(ctx) != 0 || resolveRemainder(unitContext, mthdContext, ctx);
					default:
						printPos(ctx, "not a valid float/double operation");
						return false;
				}
		}
		if (calcConstantType(ctx) == 0 && (ctx.arch.binAriCall[baseType] & (1 << (opPar - Ops.MSKBSE))) != 0)
		{
			if (ctx.dynaMem)
				runtimeClass = unitContext.getRefUnit(ctx.rteDynamicAri, true);
			genAriCall = true;
			ctx.arch.binAriCall[baseType] |= 0x80000000; //set sign-bit to request service
			switch (opPar)
			{
				case Ops.A_PLUS:
					ariCallOp = '+';
					break;
				case Ops.A_MINUS:
					ariCallOp = '-';
					break;
				case Ops.A_MUL:
					ariCallOp = '*';
					break;
				case Ops.A_DIV:
					ariCallOp = '/';
					break;
				case Ops.A_MOD:
					ariCallOp = '%';
					break;
				default:
					compErr(ctx, "ExBin.exSubResolve with call-request for unchecked operation");
					return false;
			}
		}
		//else: operation will be done in native code, no call
		return true;
	}
	
	private boolean assignNullType(Context ctx)
	{
		if (le.isStructType())
		{
			if (op >>> 16 != Ops.S_CMP)
			{
				printPos(ctx, "null and struct are not compatible");
				return false;
			}
			else
				ri.baseType = T_NNPT;
			return true;
		}
		switch (le.getRegType(ctx))
		{
			case StdTypes.T_PTR:
				ri.baseType = T_NNPT;
				return true;
			case StdTypes.T_DPTR:
				ri.baseType = T_NDPT;
				return true;
		}
		printPos(ctx, "unresolvable pointer for null");
		return false;
	}
	
	@Override
	public boolean isCompInitConstObject(Context ctx)
	{
		return concat instanceof ExStr;
	}

	@Override
	public ExConstInitObj getConstInitObj(Context ctx)
	{
		return concat instanceof ExStr ? (ExStr) concat : null;
	}

	public int calcConstantType(Context ctx)
	{
		int opType;
		
		if (arrDim > 0 || zeroDivisor)
			return 0;

		if (stringComparison != 0)
			return T_INT;

		opType = op >>> 16;
		if (opType != Ops.S_ARI && opType != Ops.S_BSH && opType != Ops.S_LOG && opType != Ops.S_CMP)
			return 0;
		if (le.calcConstantType(ctx) == 0 || ri.calcConstantType(ctx) == 0)
			return 0;
		switch (baseType)
		{
			case T_BYTE:
			case T_SHRT:
			case T_INT:
			case T_CHAR:
			case T_BOOL:
			case T_FLT:
				return T_INT;
			case T_LONG:
			case T_DBL:
				return T_LONG;
		}
		return 0;
	}
	
	public int getConstIntValue(Context ctx)
	{
		int l, r;
		long ll, lr;
		int opType, par;

		if (stringComparison != 0)
			return stringComparison > 0 ? 1 : 0;

		opType = op >>> 16;

		if (le.baseType != ri.baseType && (opType != Ops.S_BSH || !ri.isIntType()))
		{
			compErr(ctx, INVCALLGETCONST);
			return 0;
		}

		par = op & 0xFFFF;
		if (opType == Ops.S_CMP)
		{
			if (le.calcConstantType(ctx) == T_INT && ri.calcConstantType(ctx) == T_INT)
			{
				l = le.getConstIntValue(ctx);
				r = ri.getConstIntValue(ctx);
				if (le.baseType == StdTypes.T_FLT)
					return ctx.arch.real.compareConstFloat(l, r, par);
				switch (par)
				{
					case Ops.C_LW:
						if (l < r)
							return 1;
						else
							return 0;
					case Ops.C_LE:
						if (l <= r)
							return 1;
						else
							return 0;
					case Ops.C_EQ:
						if (l == r)
							return 1;
						else
							return 0;
					case Ops.C_GE:
						if (l >= r)
							return 1;
						else
							return 0;
					case Ops.C_GT:
						if (l > r)
							return 1;
						else
							return 0;
					case Ops.C_NE:
						if (l != r)
							return 1;
						else
							return 0;
				}
			}
			if (le.calcConstantType(ctx) == T_LONG && ri.calcConstantType(ctx) == T_LONG)
			{
				ll = le.getConstLongValue(ctx);
				lr = ri.getConstLongValue(ctx);
				if (le.baseType == StdTypes.T_DBL)
					return ctx.arch.real.compareConstDouble(ll, lr, par);
				switch (par)
				{
					case Ops.C_LW:
						if (ll < lr)
							return 1;
						else
							return 0;
					case Ops.C_LE:
						if (ll <= lr)
							return 1;
						else
							return 0;
					case Ops.C_EQ:
						if (ll == lr)
							return 1;
						else
							return 0;
					case Ops.C_GE:
						if (ll >= lr)
							return 1;
						else
							return 0;
					case Ops.C_GT:
						if (ll > lr)
							return 1;
						else
							return 0;
					case Ops.C_NE:
						if (ll != lr)
							return 1;
						else
							return 0;
				}
			}
			compErr(ctx, INVCALLGETCONST);
			return 0;
		}
		if (zeroDivisor || le.calcConstantType(ctx) != T_INT || ri.calcConstantType(ctx) != T_INT)
		{
			compErr(ctx, INVCALLGETCONST);
			return 0;
		}
		l = le.getConstIntValue(ctx);
		r = ri.getConstIntValue(ctx);
		if (baseType == T_FLT)
			return ctx.arch.real.binOpFloat(l, r, par);
		switch (opType)
		{
			case Ops.S_ARI:
				switch (par)
				{
					case Ops.A_AND:
						return l & r;
					case Ops.A_OR:
						return l | r;
					case Ops.A_XOR:
						return l ^ r;
					case Ops.A_PLUS:
						return checkBits(l + r);
					case Ops.A_MINUS:
						return checkBits(l - r);
					case Ops.A_MUL:
						return checkBits(l * r);
					case Ops.A_DIV:
						return checkBits(r == -1 ? -l : l / r);
					case Ops.A_MOD:
						return checkBits(r == -1 ? 0 : l % r);
				}
				break;
			case Ops.S_BSH:
				switch (par)
				{
					case Ops.B_SHL:
						return checkBits(l << r);
					case Ops.B_SHRL:
						return checkBits(l >>> r);
					case Ops.B_SHRA:
						return l >> r;
				}
				break;
			case Ops.S_LOG:
				switch (par)
				{
					case Ops.L_AND:
						if (l != 0 && r != 0)
							return 1;
						else
							return 0;
					case Ops.L_OR:
						if (l != 0 || r != 0)
							return 1;
						else
							return 0;
				}
				break;
		}
		compErr(ctx, INVCALLGETCONST);
		return 0;
	}
	
	private int checkBits(int v)
	{
		switch (baseType)
		{
			case T_BYTE:
				return (byte) v;
			case T_SHRT:
				return (short) v;
			case T_CHAR:
				return (char) v;
		}

		return v;
	}
	
	public long getConstLongValue(Context ctx)
	{
		long ll, lr;
		int r, opType, par;
		
		if (zeroDivisor || le.calcConstantType(ctx) != T_LONG)
		{
			compErr(ctx, INVCALLGETCONST);
			return 0l;
		}
		ll = le.getConstLongValue(ctx);
		opType = op >>> 16;
		par = op & 0xFFFF;
		if (opType == Ops.S_BSH)
		{
			if (le.baseType != T_LONG || ri.baseType != T_INT || ri.calcConstantType(ctx) != T_INT)
			{
				compErr(ctx, INVCALLGETCONST);
				return 0l;
			}
			r = ri.getConstIntValue(ctx);
			switch (par)
			{
				case Ops.B_SHL:
					return ll << r;
				case Ops.B_SHRL:
					return ll >>> r;
				case Ops.B_SHRA:
					return ll >> r;
			}
		}
		else
		{
			if (le.baseType != ri.baseType || ri.calcConstantType(ctx) != T_LONG)
			{
				compErr(ctx, INVCALLGETCONST);
				return 0l;
			}
			lr = ri.getConstLongValue(ctx);
			if (baseType == T_DBL)
				return ctx.arch.real.binOpDouble(ll, lr, par);
			if (opType == Ops.S_ARI)
			{
				switch (par)
				{
					case Ops.A_AND:
						return ll & lr;
					case Ops.A_OR:
						return ll | lr;
					case Ops.A_XOR:
						return ll ^ lr;
					case Ops.A_PLUS:
						return ll + lr;
					case Ops.A_MINUS:
						return ll - lr;
					case Ops.A_MUL:
						return ll * lr;
					case Ops.A_DIV:
						return lr == -1L ? -ll : ll / lr;
					case Ops.A_MOD:
						return lr == -1L ? 0L : ll % lr;
				}
			}
		}
		compErr(ctx, INVCALLGETCONST);
		return 0l;
	}
	
	private void noImplicitConvert(Context ctx)
	{
		if (op >>> 16 == Ops.S_ASN && (le.baseType == T_QID || le.arrDim > 0))
		{
			ri.printPos(ctx, "assignment requires ");
			le.printType(ctx.out);
			ctx.out.print(", found ");
			ri.printType(ctx.out);
			return;
		}

		printPos(ctx, "cannot implicitly convert ");
		le.printType(ctx.out);
		ctx.out.print("!=");
		ri.printType(ctx.out);
	}
	
	public void genOutputVal(int reg, Context ctx)
	{
		if (assigned != null && reg != 0)
			assigned.genOutputVal(reg, ctx);
		else
			genOutputRaw(reg, ctx);
	}

	@Override
	public void genOutputRaw(int reg, Context ctx)
	{
		genOutputRaw(reg, false, ctx);
	}

	void genOutputRaw(int reg, boolean post, Context ctx)
	{
		Instruction trueDest, falseDest, after;
		int opType = op >>> 16, opPar = op & 0xFFFF, riConstType = 0;
		int addr, reg1, reg2, restore1, restore2, restore3, restoreReg = 0;
		boolean deallocReg = false;
		
		if (concat != null)
		{
			concat.genOutputVal(reg, ctx);
			return;
		}

		if (remainder != null)
		{
			remainder.genOutputVal(reg, ctx);
			return;
		}

		if (assignTarget != null)
			opType = Ops.S_ASN;

		//check if expression is constant
		switch (calcConstantType(ctx))
		{
			case 0:
				break; //not constant
			case T_INT:
				ctx.arch.genLoadConstVal(reg, getConstIntValue(ctx), getRegType(ctx));
				return;
			case T_LONG:
				ctx.arch.genLoadConstDoubleOrLongVal(reg, getConstLongValue(ctx), getRegType(ctx) == StdTypes.T_DBL);
				return;
			default:
				compErr(ctx, "unkown constant type in ExBin.genOutputVal");
				return;
		}
		//check if right side is constant
		switch (ri.calcConstantType(ctx))
		{
			case T_INT:
				riConstType = T_INT;
				break;
			case T_LONG:
				riConstType = T_LONG;
				break;
		}

		if (riConstType == 0 && baseType == T_INT && ri instanceof ExVar && ((ExVar) ri).propagatedValue() != null &&
				(opType == Ops.S_ARI || opType == Ops.S_ASNARI || opType == Ops.S_BSH || opType == Ops.S_ASNBSH))
		{
			// A zero divisor still needs the normal runtime exception path.
			if (opPar != Ops.A_DIV && opPar != Ops.A_MOD || ri.getConstIntValue(ctx) != 0)
				riConstType = T_INT;
		}

		//evaluate
		switch (opType)
		{
			case Ops.S_ASN:
				Expr target = assignTarget == null ? le : assignTarget;

				if (!genAssignCall)
					target.genOutputAssignTo(reg, ri, ctx);
				else
				{
					int valueType = assignTarget == null ? ri.getRegType(ctx) : target.getRegType(ctx);

					if (reg == 0)
					{
						restoreReg = ctx.arch.prepareFreeReg(0, 0, 0, valueType);
						reg = ctx.arch.allocReg();
						deallocReg = true;
					}

					restore1 = ctx.arch.prepareFreeReg(reg, 0, 0, StdTypes.T_PTR);
					addr = ctx.arch.allocReg();
					target.genOutputPrepareAssignTo(addr, reg, ri, ctx);
					restore2 = ctx.arch.ensureFreeRegs(addr, 0, reg, addr);

					if (ctx.dynaMem)
						ctx.arch.genSaveUnitContext();

					if (valueType == StdTypes.T_DPTR && (assigned != null || target.getAssignType(ctx) == StdTypes.T_DPTR))
					{
						ctx.arch.genPushConstVal(1, T_BOOL); //true: interface
						ctx.arch.genPush(addr, StdTypes.T_PTR);
						ctx.arch.genPush(reg, StdTypes.T_DPTR);
					}
					else
					{
						ctx.arch.genPushConstVal(0, T_BOOL); //false: normal object
						ctx.arch.genPush(addr, StdTypes.T_PTR);
						ctx.arch.genPushConstVal(0, StdTypes.T_PTR);
						ctx.arch.genPush(reg, StdTypes.T_PTR);
					}
					if (ctx.dynaMem)
					{
						ctx.arch.genLoadUnitContext(ctx.arch.regClss, runtimeClass.relOff);
						ctx.arch.genCall(ctx.rteDRAssignMd.relOff, ctx.arch.regClss, ctx.rteDRAssignMd.parSize);
						ctx.arch.genRestUnitContext();
					}
					else
						ctx.arch.genCallConst(ctx.rteDRAssignMd, ctx.rteDRAssignMd.parSize);
					ctx.arch.deallocRestoreReg(0, reg, restore2);
					ctx.arch.deallocRestoreReg(addr, 0, restore1);
					if (deallocReg)
						ctx.arch.deallocRestoreReg(reg, 0, restoreReg);
				}
				return;
			case Ops.S_ASNARI:
				if (chkAriErr(ctx))
					return;

				restore1 = ctx.arch.prepareFreeReg(reg, 0, 0, StdTypes.T_PTR);
				addr = ctx.arch.allocReg();
				le.genOutputAddr(addr, ctx);

				// Keep the original value for postfix expressions, including signed zero.
				int previous = post ? reg : 0;

				if (previous != 0)
					ctx.arch.genLoadVarVal(previous, addr, null, 0, baseType);

				if (reg == 0 || post)
				{
					restoreReg = ctx.arch.prepareFreeReg(addr, previous, 0, baseType);
					reg = ctx.arch.allocReg();
					deallocReg = true;
				}

				restore2 = ctx.arch.prepareFreeReg(addr, 0, reg, baseType);
				reg1 = ctx.arch.allocReg();

				if (previous != 0)
					ctx.arch.genDup(reg1, previous, baseType);
				else
					ctx.arch.genLoadVarVal(reg1, addr, null, 0, baseType);

				genArithmetic(reg, reg1, opPar, riConstType, ctx);
				ctx.arch.deallocRestoreReg(reg1, reg, restore2);
				ctx.arch.genAssign(addr, reg, baseType);

				if (deallocReg)
					ctx.arch.deallocRestoreReg(reg, 0, restoreReg);

				ctx.arch.deallocRestoreReg(addr, 0, restore1);
				return;
			case Ops.S_ASNBSH:
				if (baseType < 0 || arrDim > 0)
				{
					compErr(ctx, "bitshift operations not allowed for pointers");
					return;
				}
				if (reg == 0)
				{
					restoreReg = ctx.arch.prepareFreeReg(0, 0, 0, baseType);
					reg = ctx.arch.allocReg();
					deallocReg = true;
				}
				restore1 = ctx.arch.prepareFreeReg(reg, 0, 0, StdTypes.T_PTR);
				addr = ctx.arch.allocReg();
				le.genOutputAddr(addr, ctx);
				restore2 = ctx.arch.prepareFreeReg(addr, 0, reg, baseType);
				reg1 = ctx.arch.allocReg();
				ctx.arch.genLoadVarVal(reg1, addr, null, 0, baseType);
				if (riConstType == 0)
				{
					restore3 = ctx.arch.prepareFreeReg(reg, reg1, 0, StdTypes.T_INT);
					reg2 = ctx.arch.allocReg();
					ri.genOutputVal(reg2, ctx);
					ctx.arch.genBinOp(reg, reg1, reg2, (Ops.S_BSH << 16) | opPar, baseType);
					ctx.arch.deallocRestoreReg(reg2, 0, restore3);
				}
				else
				{
					if (riConstType == T_INT)
						ctx.arch.genBinOpConstRi(reg, reg1, shiftDistance(ctx), (Ops.S_BSH << 16) | opPar, baseType);
					else
						compErr(ctx, "bitshift with constant right but not int type");
				}
				ctx.arch.deallocRestoreReg(reg1, reg, restore2);
				ctx.arch.genAssign(addr, reg, baseType);
				ctx.arch.deallocRestoreReg(addr, 0, restore1);
				if (deallocReg)
					ctx.arch.deallocRestoreReg(reg, 0, restoreReg);
				return;
			case Ops.S_CMP:
				if (opPar == Ops.C_INOF && checkMode != C_ISIMPL)
				{
					restore1 = ctx.arch.prepareFreeReg(0, 0, 0, le.getRegType(ctx));
					addr = ctx.arch.allocReg();
					le.genOutputVal(addr, ctx);
					genIsType(reg, addr, false, ctx);
					ctx.arch.deallocRestoreReg(addr, 0, restore1);
					return;
				}
				break;
			case Ops.S_ARI:
				if (chkAriErr(ctx))
					return;

				if ((baseType == T_FLT || baseType == T_DBL) && genFloatingFrame(reg, 0, ctx))
					return;

				if (baseType == T_INT && riConstType == T_INT || baseType == T_LONG && riConstType == T_LONG)
				{
					long value = baseType == T_INT ? ri.getConstIntValue(ctx) : ri.getConstLongValue(ctx);

					if (value == -1 && (opPar == Ops.A_DIV || opPar == Ops.A_MUL) && !genAriCall)
					{
						le.genOutputVal(reg, ctx);
						ctx.arch.genUnaOp(reg, reg, (Ops.S_ARI << 16) | Ops.A_MINUS, baseType);
						return;
					}

					if (value == 0 && (opPar == Ops.A_PLUS || opPar == Ops.A_MINUS || opPar == Ops.A_OR || opPar == Ops.A_XOR) ||
							value == 1 && (opPar == Ops.A_MUL || opPar == Ops.A_DIV) || value == -1 && opPar == Ops.A_AND)
					{
						le.genOutputVal(reg, ctx);
						return;
					}

					if (value == 0 && (opPar == Ops.A_MUL || opPar == Ops.A_AND) || value == -1 && opPar == Ops.A_OR ||
							(value == 1 || value == -1) && opPar == Ops.A_MOD)
					{
						// The left operand can still throw or have side effects.
						le.genOutputVal(reg, ctx);

						if (baseType == T_INT)
							ctx.arch.genLoadConstVal(reg, opPar == Ops.A_OR ? -1 : 0, T_INT);
						else
							ctx.arch.genLoadConstDoubleOrLongVal(reg, opPar == Ops.A_OR ? -1L : 0L, false);

						return;
					}
				}

				if (baseType == T_INT && (opPar == Ops.A_MINUS || opPar == Ops.A_XOR || opPar == Ops.A_AND || opPar == Ops.A_OR) &&
						sameIntExpression(le, ri, 0))
				{
					if (opPar == Ops.A_MINUS || opPar == Ops.A_XOR)
						ctx.arch.genLoadConstVal(reg, 0, T_INT);
					else
						le.genOutputVal(reg, ctx);

					return;
				}

				restore1 = ctx.arch.prepareFreeReg(0, 0, reg, baseType);
				reg1 = ctx.arch.allocReg();
				le.genOutputVal(reg1, ctx);
				genArithmetic(reg, reg1, opPar, riConstType, ctx);
				ctx.arch.deallocRestoreReg(reg1, reg, restore1);
				return;
			case Ops.S_BSH: //no type-check, already done by exSubResolve
				if (riConstType == T_INT && shiftDistance(ctx) == 0)
				{
					le.genOutputVal(reg, ctx);
					return;
				}

				restore1 = ctx.arch.prepareFreeReg(0, 0, reg, baseType);
				reg1 = ctx.arch.allocReg();
				le.genOutputVal(reg1, ctx);
				if (riConstType != T_INT)
				{
					restore2 = ctx.arch.prepareFreeReg(reg1, 0, 0, T_INT);
					reg2 = ctx.arch.allocReg();
					ri.genOutputVal(reg2, ctx);
					ctx.arch.genBinOp(reg, reg1, reg2, op, baseType);
					ctx.arch.deallocRestoreReg(reg2, 0, restore2);
				}
				else
					ctx.arch.genBinOpConstRi(reg, reg1, shiftDistance(ctx), op, baseType);
				ctx.arch.deallocRestoreReg(reg1, reg, restore1);
				return;
		}
		//if we came to this point, there is no standard-operation possible, try boolean result
		if (baseType == T_BOOL)
		{
			//normal compare with boolean result
			trueDest = ctx.arch.getUnlinkedInstruction();
			falseDest = ctx.arch.getUnlinkedInstruction();
			after = ctx.arch.getUnlinkedInstruction();
			genOutputCondJmp(falseDest, false, trueDest, ctx); //jump to falseDest if false
			ctx.arch.appendInstruction(trueDest);
			ctx.arch.genLoadConstVal(reg, 1, T_BOOL); //load "true"
			ctx.arch.genJmp(after);
			ctx.arch.appendInstruction(falseDest);
			ctx.arch.genLoadConstVal(reg, 0, T_BOOL); //load "false"
			ctx.arch.appendInstruction(after);
			return;
		}
		//if we came to this point, there is no standard-operation and no boolean result possible
		compErr(ctx, "missing code-generation for operator in ExBin.genOutputVal");
	}
	
	private boolean genFloatingFrame(int reg, int depth, Context ctx)
	{
		// Limit repeated prefix scans when the innermost expression needs the normal floating-point path.
		if (depth >= 16)
			return false;

		if (op >>> 16 != Ops.S_ARI || genAriCall || !(ri instanceof ExVar) || !((ExVar) ri).isFrameOperand(baseType))
			return false;

		// Validate each step before descending so a fallback never leaves a partial chain.
		int operation = op & 0xFFFF;

		if (operation != Ops.A_PLUS && operation != Ops.A_MINUS && operation != Ops.A_MUL && operation != Ops.A_DIV)
			return false;

		Expr left = le;
		while (left instanceof ExEnc && ((ExEnc) left).convertTo == null)
			left = ((ExEnc) left).ex;

		int right = ((ExVar) ri).dest.relOff;

		if (left instanceof ExVar && ((ExVar) left).isFrameOperand(baseType))
			return ctx.arch.genFloatingFrameOp(reg, ((ExVar) left).dest.relOff, right, operation, baseType, true, depth == 0);

		if (!(left instanceof ExBin) || left.baseType != baseType || !((ExBin) left).genFloatingFrame(reg, depth + 1, ctx))
			return false;

		return ctx.arch.genFloatingFrameOp(reg, 0, right, operation, baseType, false, depth == 0);
	}

	private int shiftDistance(Context ctx)
	{
		return ri.getConstIntValue(ctx) & (baseType == T_LONG ? 63 : 31);
	}

	private boolean sameIntExpression(Expr left, Expr right, int depth)
	{
		if (depth >= 16)
			return false;

		while (left instanceof ExEnc && ((ExEnc) left).convertTo == null)
			left = ((ExEnc) left).ex;

		while (right instanceof ExEnc && ((ExEnc) right).convertTo == null)
			right = ((ExEnc) right).ex;

		if (!left.isIntType() || !right.isIntType())
			return false;

		if (left instanceof ExVal && right instanceof ExVal)
			return ((ExVal) left).intValue == ((ExVal) right).intValue;

		if (left instanceof ExVar && right instanceof ExVar)
			return ((ExVar) left).isFrameOperand(T_INT) && ((ExVar) right).isFrameOperand(T_INT) && left.getDestVar() == right.getDestVar();

		if (!(left instanceof ExBin) || !(right instanceof ExBin))
			return false;

		ExBin a = (ExBin) left, b = (ExBin) right;
		if (a.op != b.op || a.genAriCall || b.genAriCall)
			return false;

		// Only non-throwing operations on frame variables and literals can be reused.
		int type = a.op >>> 16, operation = a.op & 0xFFFF;
		if (type != Ops.S_BSH && (type != Ops.S_ARI || operation == Ops.A_DIV || operation == Ops.A_MOD))
			return false;

		return sameIntExpression(a.le, b.le, depth + 1) && sameIntExpression(a.ri, b.ri, depth + 1);
	}

	private boolean nonNegativeInt(Expr value, Context ctx)
	{
		while (value instanceof ExEnc && ((ExEnc) value).convertTo == null)
			value = ((ExEnc) value).ex;

		if (!(value instanceof ExBin) || !value.isIntType())
			return false;

		ExBin expression = (ExBin) value;

		if (expression.op == (Ops.S_BSH << 16 | Ops.B_SHRL))
			return expression.ri.calcConstantType(ctx) == T_INT && expression.shiftDistance(ctx) != 0;

		return expression.op == (Ops.S_ARI << 16 | Ops.A_AND) &&
				(nonNegativeMask(expression.ri, ctx) || nonNegativeMask(expression.le, ctx));
	}

	private boolean nonNegativeMask(Expr value, Context ctx)
	{
		return (value.calcConstantType(ctx) == T_INT || value instanceof ExVar && ((ExVar) value).propagatedValue() != null) &&
				value.getConstIntValue(ctx) >= 0;
	}

	private void genArithmetic(int reg, int reg1, int opPar, int riConstType, Context ctx)
	{
		Mthd exception = ctx.rteArithmeticExceptionMd;

		if (zeroDivisor)
		{
			if (exception == null)
				compErr(ctx, "division by constant zero");
			else
				ctx.arch.genCallConst(exception, exception.parSize);

			return;
		}

		// Signed division rounds toward zero. Only use a shift when the sign bit is clear.
		if (baseType == T_INT && riConstType == T_INT && (opPar == Ops.A_DIV || opPar == Ops.A_MOD))
		{
			int divisor = ri.getConstIntValue(ctx);

			if (divisor > 1 && (divisor & (divisor - 1)) == 0 && nonNegativeInt(le, ctx))
			{
				if (opPar == Ops.A_MOD)
					ctx.arch.genBinOpConstRi(reg, reg1, divisor - 1, (Ops.S_ARI << 16) | Ops.A_AND, T_INT);
				else
				{
					int distance = 0;
					while (divisor > 1)
					{
						divisor >>>= 1;
						distance++;
					}

					ctx.arch.genBinOpConstRi(reg, reg1, distance, (Ops.S_BSH << 16) | Ops.B_SHRL, T_INT);
				}

				return;
			}
		}

		if (opPar == Ops.A_MUL && (baseType == T_INT && riConstType == T_INT || baseType == T_LONG && riConstType == T_LONG))
		{
			long factor = baseType == T_INT ? ri.getConstIntValue(ctx) & 0xFFFFFFFFL : ri.getConstLongValue(ctx);
			if (factor != 0 && (factor & (factor - 1)) == 0)
			{
				int distance = 0;
				while ((factor & 1) == 0)
				{
					factor >>>= 1;
					distance++;
				}

				ctx.arch.genBinOpConstRi(reg, reg1, distance, (Ops.S_BSH << 16) | Ops.B_SHL, baseType);
				return;
			}
		}

		int operation = (Ops.S_ARI << 16) | opPar;

		if (riConstType != 0 && !genAriCall)
		{
			if (riConstType == T_INT)
				ctx.arch.genBinOpConstRi(reg, reg1, ri.getConstIntValue(ctx), operation, baseType);
			else
				ctx.arch.genBinOpConstDoubleOrLongRi(reg, reg1, ri.getConstLongValue(ctx), operation, baseType == T_DBL);

			return;
		}

		ctx.arch.genSaveFloating(baseType);
		int restore = ctx.arch.prepareFreeReg(reg1, reg, 0, baseType);
		int reg2 = ctx.arch.allocReg();

		if (baseType == T_INT && op >>> 16 == Ops.S_ARI && sameIntExpression(le, ri, 0))
			ctx.arch.genDup(reg2, reg1, T_INT);
		else
			ri.genOutputVal(reg2, ctx);

		ctx.arch.genRestFloating(baseType, true);

		boolean library = ctx.imgOut instanceof SharedLibrary;
		Instruction after = null;

		if ((library || exception != null) && baseType != T_FLT && baseType != T_DBL && (opPar == Ops.A_DIV || opPar == Ops.A_MOD))
		{
			Instruction done = ctx.arch.getUnlinkedInstruction();
			int cond;

			if (baseType == T_LONG)
				cond = ctx.arch.genCompValToConstDoubleOrLongVal(reg2, 0L, false, Ops.C_NE);
			else
				cond = ctx.arch.genCompValToConstVal(reg2, 0, baseType, Ops.C_NE);

			ctx.arch.genCondJmp(done, cond);

			if (library)
			{
				// Native callers have no Java exception frame. Never execute a hardware divide by zero.
				after = ctx.arch.getUnlinkedInstruction();

				if (baseType == T_LONG)
					ctx.arch.genLoadConstDoubleOrLongVal(reg, 0L, false);
				else
					ctx.arch.genLoadConstVal(reg, 0, baseType);

				ctx.arch.genJmp(after);
			}
			else
				ctx.arch.genCallConst(exception, exception.parSize);

			ctx.arch.appendInstruction(done);
		}

		if (genAriCall)
			genOutAriCall(reg, reg1, reg2, ctx);
		else
			ctx.arch.genBinOp(reg, reg1, reg2, operation, baseType);

		if (after != null)
			ctx.arch.appendInstruction(after);

		ctx.arch.deallocRestoreReg(reg2, 0, restore);
	}

	private void genOutAriCall(int reg, int reg1, int reg2, Context ctx)
	{
		int restore;
		Mthd target = ctx.rteDABinAriCallMds[baseType];
		
		restore = ctx.arch.ensureFreeRegs(reg, 0, reg1, reg2);
		if (ctx.dynaMem)
			ctx.arch.genSaveUnitContext();
		ctx.arch.genPush(reg1, baseType);
		ctx.arch.genPush(reg2, baseType);
		ctx.arch.genPushConstVal(ariCallOp, T_BYTE);
		if (ctx.dynaMem)
		{
			ctx.arch.genLoadUnitContext(ctx.arch.regClss, runtimeClass.relOff);
			ctx.arch.genCall(target.relOff, ctx.arch.regClss, target.parSize);
			ctx.arch.genRestUnitContext();
		}
		else
			ctx.arch.genCallConst(target, target.parSize);
		ctx.arch.genMoveFromPrimary(reg, baseType);
		ctx.arch.deallocRestoreReg(0, reg, restore);
	}
	
	private boolean chkAriErr(Context ctx)
	{
		if (baseType < 0 || arrDim > 0)
		{
			compErr(ctx, "arithmetic operations not allowed for pointers");
			return true;
		}
		if (le.baseType != ri.baseType)
		{
			compErr(ctx, "implicit conversions not supported");
			return true;
		}
		return false;
	}
	
	public void genOutputCondJmp(Instruction jumpDest, boolean isTrue, Instruction elseDest, Context ctx)
	{
		int opType = op >>> 16, opPar = op & 0xFFFF, condHnd;
		int addr1, addr2, val1, val2, restore1, restore2;
		Instruction riIns;
		
		if (calcConstantType(ctx) == T_INT)
		{
			val1 = getConstIntValue(ctx);
			if ((val1 == 1 && isTrue) || (val1 == 0 && !isTrue))
				ctx.arch.genJmp(jumpDest);
			//else: don't jump
			return;
		}
		if (le.baseType < 0 || ri.baseType < 0 || le.arrDim > 0 || ri.arrDim > 0)
		{ //compare pointers or check instanceof
			//although pointers may be double sized, the compare has to look only at
			//  the first part of the pointer always
			restore1 = ctx.arch.prepareFreeReg(0, 0, 0, le.getRegType(ctx));
			addr1 = ctx.arch.allocReg();
			le.genOutputVal(addr1, ctx);
			if (opPar == Ops.C_INOF)
			{
				if (checkMode == C_ISIMPL)
				{
					restore2 = ctx.arch.prepareFreeReg(addr1, 0, 0, StdTypes.T_PTR);
					val1 = ctx.arch.allocReg();
					genIsType(val1, addr1, false, ctx);
					condHnd = ctx.arch.genCompPtrToNull(val1, isTrue ? Ops.C_NE : Ops.C_EQ); //inverted result!
				}
				else
				{
					restore2 = ctx.arch.prepareFreeReg(addr1, 0, 0, T_BOOL);
					val1 = ctx.arch.allocReg();
					genIsType(val1, addr1, false, ctx);
					condHnd = ctx.arch.genCompValToConstVal(val1, 1, T_BOOL, isTrue ? Ops.C_EQ : Ops.C_NE);
				}
				ctx.arch.deallocRestoreReg(val1, 0, restore2);
				ctx.arch.deallocRestoreReg(addr1, 0, restore1);
				ctx.arch.genCondJmp(jumpDest, condHnd);
			}
			else
			{
				if (!ri.isNullType() || !ri.isConstZero())
				{
					restore2 = ctx.arch.prepareFreeReg(addr1, 0, 0, ri.getRegType(ctx));
					addr2 = ctx.arch.allocReg();
					ri.genOutputVal(addr2, ctx);
					condHnd = ctx.arch.genComp(addr1, addr2, StdTypes.T_PTR, isTrue ? opPar : opPar ^ Ops.INVCBIT);
					ctx.arch.deallocRestoreReg(addr2, 0, restore2);
				}
				else
					condHnd = ctx.arch.genCompPtrToNull(addr1, isTrue ? opPar : opPar ^ Ops.INVCBIT);
				ctx.arch.deallocRestoreReg(addr1, 0, restore1);
				ctx.arch.genCondJmp(jumpDest, condHnd);
			}
			return;
		}
		//stdType!=0
		if (le.baseType != ri.baseType)
		{
			compErr(ctx, "ExBin.genOutputCondJmp for not identical operand-types");
			return;
		}
		switch (opType)
		{
			case Ops.S_LOG:
				if (!le.isBoolType() || !ri.isBoolType())
				{
					compErr(ctx, "ExBin.genOutputCondJmp with logical operator but not logical operands");
					return;
				}
				switch (opPar)
				{
					case Ops.L_AND:
						if (isTrue)
						{
							riIns = ctx.arch.getUnlinkedInstruction();
							le.genOutputCondJmp(elseDest, false, riIns, ctx);
							ctx.arch.appendInstruction(riIns);
							ri.genOutputCondJmp(jumpDest, true, elseDest, ctx);
						}
						else
						{
							riIns = ctx.arch.getUnlinkedInstruction();
							le.genOutputCondJmp(jumpDest, false, riIns, ctx);
							ctx.arch.appendInstruction(riIns);
							ri.genOutputCondJmp(jumpDest, false, elseDest, ctx);
						}
						break;
					case Ops.L_OR:
						if (isTrue)
						{
							riIns = ctx.arch.getUnlinkedInstruction();
							le.genOutputCondJmp(jumpDest, true, riIns, ctx);
							ctx.arch.appendInstruction(riIns);
							ri.genOutputCondJmp(jumpDest, true, elseDest, ctx);
						}
						else
						{
							riIns = ctx.arch.getUnlinkedInstruction();
							le.genOutputCondJmp(elseDest, true, riIns, ctx);
							ctx.arch.appendInstruction(riIns);
							ri.genOutputCondJmp(jumpDest, false, elseDest, ctx);
						}
						break;
					default:
						compErr(ctx, "ExBin.genOutputCondJmp with illegal operator");
						return;
				}
				return;
			case Ops.S_CMP:
				int condition = ctx.arch.comparisonCondition(le.baseType, opPar, isTrue);

				restore1 = ctx.arch.prepareFreeReg(0, 0, 0, le.baseType);
				val1 = ctx.arch.allocReg();
				le.genOutputVal(val1, ctx);
				switch (ri.calcConstantType(ctx))
				{
					case 0:
						ctx.arch.genSaveFloating(le.baseType);
						restore2 = ctx.arch.prepareFreeReg(val1, 0, 0, ri.baseType);
						val2 = ctx.arch.allocReg();
						ri.genOutputVal(val2, ctx);
						ctx.arch.genRestFloating(le.baseType, true);

						condHnd = ctx.arch.genComp(val1, val2, le.baseType, condition);
						ctx.arch.deallocRestoreReg(val2, 0, restore2);
						break;
					case T_INT:
						condHnd = ctx.arch.genCompValToConstVal(val1, ri.getConstIntValue(ctx), le.baseType, condition);
						break;
					case T_LONG:
						condHnd = ctx.arch.genCompValToConstDoubleOrLongVal(val1, ri.getConstLongValue(ctx), le.baseType == T_DBL, condition);
						break;
					default:
						compErr(ctx, "invalid ExBin-type");
						return;
				}
				ctx.arch.deallocRestoreReg(val1, 0, restore1);
				ctx.arch.genCondJmp(jumpDest, condHnd);
				return;
		}
		//nothing done until now, try default via genOutputVal
		super.genOutputCondJmp(jumpDest, isTrue, elseDest, ctx);
	}
}
