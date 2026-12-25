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
import sjc.compbase.*;
import sjc.debug.CodePrinter;
import sjc.output.SharedLibrary;

/**
 * ExDeRef: dereferenzation inside an expression
 *
 * @author S. Frenz
 * @version 120925 added support for code printer
 * version 120404 replaced RF_IN_SUPER by extra parameter, fixed code formatting
 * version 120402 added support for RF_IN_SUPER to enable special visibility checks for super-calls
 * version 120312 fixed name.this deref
 * version 110624 added support for name.this deref
 * version 101218 adopted changed Pack/Unit
 * version 101210 adopted changed Architecture
 * version 101102 fixed T_DESC mapping to T_PTR
 * version 101015 adopted changed Expr
 * version 100504 adopted changed Expr
 * version 100423 simplified security check of MAGIC access
 * version 100421 added security check of MAGIC access by asking osio
 * version 100420 added support deref of flash arrays
 * version 100401 removed MARKER-special
 * version 100311 adopted changed TypeRef
 * version 100114 reorganized constant object handling
 * version 100113 adopted changed MAGIC.resolve
 * version 091021 adopted changed modifier declarations and removed relation tracking
 * version 091009 added support for relation tracking
 * version 091005 adopted changed Expr
 * version 091001 adopted changed memory interface
 * version 090718 adopted changed Expr
 * version 090716 added check for call of abstract super method which is not allowed
 * version 090619 adopted changed Architecture
 * version 090616 adopted changed ExVar
 * version 090207 added copyright notice
 * version 090206 added specialized genOutputAssignTo
 * version 081021 adopted changed Architecture.genComp/genCondJmp
 * version 080614 adopted changed ExAccVrbl, adopted merging of T_CLSS/T_INTF in StdTypes
 * version 080613 adopted hasEffect->effectType
 * version 080525 adopted changed genCondJmp signature
 * version 080305 added object-/class-check if right side is call
 * version 080220 adopted changed signature of ExVar.varResolve
 * version 080119 adopted changed signature of Expr.canGenAddr
 * version 071227 fixed detection of invalid static access
 * version 071222 added support for deref-new (needed for inner units)
 * version 070909 optimized signature of Expr.resolve, cleaned up resolve
 * version 070829 added support for constObjects
 * version 070727 replaced exSubResolve by resolve as there is nothing done anymore
 * version 070722 fixed runtimeClass-setting for array access
 * version 070628 adopted changes for "Expr extends TypeRef"
 * version 070527 added detection of invalid dereferencation of inline arrays
 * version 070114 reduced access level where possible
 * version 070113 adopted change of genCheckNull to genCompPtrToNull
 * version 070111 adapted change in printPos and compErr
 * version 070106 cleaned up
 * version 070101 adopted change in genCall
 * version 061229 removed access to firstInstr
 * version 061222 bugfixed config for MAGIC and added MARKER-genOutputVal
 * version 061203 optimized calls to printPos and compErr
 * version 061202 adopted change of genCall, bugfix in code generation of super
 * version 061129 added checks for MAGIC.genOutputAddr
 * version 061112 removed not necessary loading of class in genOutputAddr
 * version 061027 optimized check for special names
 * version 060803 added check for ownership of static variables
 * version 060714 added null check to support runtime handler
 * version 060705 changed deref-execution order (now Java-standard)
 * version 060703 optimized register usage for static compilation
 * version 060628 added support for static compilation
 * version 060619 bugfix for register-allocation in genCondJmp
 * version 060607 initial version
 */

public class ExDeRef extends Expr
{
	private final static String ERRQID = "ExDeref with invalid le.qid";
	private final static String ERREXT = " in deref";
	
	protected Expr le, ri;
	ExNew arenaAllocation;
	private UnitList leImportedClassIndexed;
	private boolean isSuper, qualifiedSuper, noGenLeftSide, leftStatic, thisReceiver, nonNullReceiver;
	private UnitList runtimeClass; //used for exception-call if not native
	private Magic magic;
	private ExRead read;
	private Param bufferLength;
	
	protected ExDeRef(int fid, int il, int ic)
	{
		super(fid, il, ic);
		isSuper = false; //super needs a very special handling
	}
	
	public void printExpression(CodePrinter codePrnt)
	{
		if (isSuper)
			codePrnt.exprSuper(ri);
		else if (le.baseType == StdTypes.T_MAGC)
			magic.printExpression(ri, codePrnt);
		else
			codePrnt.exprDeref(le, ri, leftStatic && !hasStaticQualifier());
	}
	
	public boolean resolve(Unit unitContext, Mthd mthdContext, int resolveFlags, TypeRef preferredType, Context ctx)
	{
		ExVar asVar = null;
		ExCall asCall;
		ExNew asNew = null;
		Pack inPack = null;
		Unit inUnit = null;
		Mthd inMthd = null;
		CtxBasedConfig config;
		
		// Keep casts distinct from parentheses before resolution removes redundant conversions.
		Expr receiver = le;
		while (receiver instanceof ExEnc && ((ExEnc) receiver).convertTo == null)
			receiver = ((ExEnc) receiver).ex;

		//try to resolve left side
		if (le instanceof ExVar)
		{ //this is the left-out-identifier, only this one has full search-space
			asVar = (ExVar) le;

			if (ctx.imgOut instanceof SharedLibrary && mthdContext != null && (mthdContext.marker & Marks.K_EXPORT) != 0 && ri instanceof ExVar)
				asVar.bufferAccess = ((ExVar) ri).id.equals("length");

			if (asVar.id.equals(SJava.KEY_MAGIC))
			{
				if (!ctx.isCrossCompilation() && !ctx.osio.checkMagicAccess())
				{
					le.printPos(ctx, "MAGIC access forbidden by operating system");
					return false;
				}
				le.baseType = StdTypes.T_MAGC;
			}
			else if (asVar.id.equals(SJava.KEY_THIS))
			{
				if (!asVar.varResolveThis(unitContext, mthdContext, ctx))
				{
					ctx.out.print(" in this-deref");
					return false;
				}
			}
			else if (asVar.id.equals(SJava.KEY_SUPER))
			{
				if (!asVar.varResolveSuper(unitContext, unitContext, mthdContext, ctx))
				{
					ctx.out.print(" in super-deref");
					return false;
				}

				if (!(ri instanceof ExCall) && !(ri instanceof ExVar))
				{
					printPos(ctx, "super requires a field or method");
					return false;
				}

				isSuper = true;

				if (ctx.dynaMem)
					leImportedClassIndexed = asVar.importedClass;
			}
			else if (qualifiedSuper || ri instanceof ExVar && ((ExVar) ri).id.equals(SJava.KEY_THIS))
			{
				Unit qualifier = unitContext.searchUnitInView(new StringList(asVar.id), false);

				if (qualifier == null)
				{
					asVar.printPos(ctx, "unknown class " + asVar.id);
					return false;
				}

				asVar.qid = qualifier.getQIDTo();
				asVar.baseType = StdTypes.T_DESC;
			}
			else if (!asVar.varResolve(null, unitContext, mthdContext, unitContext, mthdContext, resolveFlags | RF_CHECKREAD, false, false, null, ctx))
				return false;

			bufferLength = asVar.bufferLength;
		}
		else
		{ //resolve normally
			if (le instanceof ExDeRef && (ri instanceof ExCall || ri instanceof ExVar))
			{
				ExDeRef qualifier = (ExDeRef) le;

				if (qualifier.ri instanceof ExVar && ((ExVar) qualifier.ri).id.equals(SJava.KEY_SUPER))
					qualifier.qualifiedSuper = isSuper = true;
			}

			if (!le.resolve(unitContext, mthdContext, resolveFlags | RF_CHECKREAD, null, ctx))
			{
				ctx.out.print(ERREXT);
				return false;
			}

			if (isSuper && ctx.dynaMem)
				leImportedClassIndexed = ((ExVar) le.getRightMostExpr()).importedClass;
		}

		nonNullReceiver = knownReceiver(receiver, unitContext, mthdContext);

		//left operand resolved, try to resolve right identifier in context of left "expression"
		if (le.arrDim > 0)
		{
			if (le.typeSpecial != TypeRef.S_FLASHREF && le.typeSpecial != TypeRef.S_NOSPECIAL)
			{ //STRUCT and inline arrays are forbidden
				printPos(ctx, "inlined arrays can not be dereferenciated");
				return false;
			}
			//normal or flash array deref
			inUnit = ctx.rteSArray;
			inMthd = ctx.rteSArray.initDyna;
		}
		else
			switch (le.baseType)
			{
				case StdTypes.T_MAGC:
					config = ctx.config;
					while (!(config instanceof Magic))
					{
						if (config == null)
						{
							compErr(ctx, "ExDeref could not find Magic object");
							return false;
						}
						config = config.nextConfig;
					}
					if ((ri = (magic = (Magic) config).resolve(ri, unitContext, mthdContext, resolveFlags, preferredType, ctx)) == null)
						return false;
					getTypeOf(ri);
					effectType = ri.effectType;
					return true;
				case StdTypes.T_DESC:
					//left side is a class or interface, we don't have an object
					if (le.qid == null || le.qid.unitDest == null)
					{
						compErr(ctx, ERRQID);
						return false;
					}
					leftStatic = true;
					inUnit = le.qid.unitDest;
					inMthd = inUnit.initStat;
					if (ctx.dynaMem)
					{
						if ((leImportedClassIndexed = unitContext.getRefUnit(inUnit, true)) == null)
						{
							ctx.out.print(" in class-deref");
							return false;
						}
					}
					break;
				case StdTypes.T_PACK:
					//left side names a package, nothing to do for left side
					if (le.qid == null || le.qid.packDest == null)
					{
						compErr(ctx, ERRQID);
						return false;
					}
					leftStatic = true;
					inPack = le.qid.packDest;
					break;
				default:
					if (le.baseType == TypeRef.T_QID)
					{ //this is an instance of an object
						if (le.qid == null || le.qid.unitDest == null)
						{
							compErr(ctx, ERRQID);
							return false;
						}
						inUnit = le.qid.unitDest;
						inMthd = inUnit.initDyna;
					}
					else
					{
						printPos(ctx, "cannot dereference left item of type ");
						le.printType(ctx.out);
						return false;
					}
			}
		
		if (ri instanceof ExCall)
		{
			if (inUnit == null)
			{
				printPos(ctx, "call needs object or unit on left side");
				return false;
			}
			asCall = (ExCall) ri;
			asCall.receiver = le;
			asCall.expectedType = preferredType;

			if (!asCall.mthdResolve(inUnit, inMthd, unitContext, mthdContext, resolveFlags, isSuper, ctx))
			{
				ctx.out.print(ERREXT);
				return false;
			}

			if (ctx.imgOut instanceof SharedLibrary && asCall.id.equals("alloc") && LibraryArena.arena(asCall.dest.owner, ctx))
			{
				if (!(le instanceof ExVar) || asCall.par == null || asCall.par.nextParam != null ||
						!(asCall.par.expr instanceof ExNew) || !((ExNew) asCall.par.expr).useArena((ExVar) le, ctx))
				{
					printPos(ctx, "Arena.alloc requires a simple new object or a one-dimensional object array");
					return false;
				}

				arenaAllocation = (ExNew) asCall.par.expr;
				asCall.getTypeOf(arenaAllocation);
			}

			if ((inUnit.marker & Marks.K_CALLBACK) != 0 && asCall.dest.owner != inUnit)
			{
				printPos(ctx, "only the declared @Callback method can be called on a function pointer");
				return false;
			}

			if (le.param != null && (asCall.dest.owner.modifier & Modifier.M_INDIR) != 0 && asCall.dest.owner != le.qid.unitDest)
			{
				TypeRef type = Generics.view(le, asCall.dest.owner, ctx);
				if (type == null)
					return false;

				le = ExEnc.adapt(le, type, unitContext, ctx);

				if (le == null)
					return false;
			}

			if ((asCall.dest.modifier & Modifier.M_STAT) != 0)
			{
				if (ctx.dynaMem && (!leftStatic || inUnit != asCall.dest.owner))
				{
					if ((leImportedClassIndexed = unitContext.getRefUnit(asCall.dest.owner, true)) == null)
					{
						ctx.out.print(" in class-deref");
						return false;
					}
				}

				leftStatic = true;
			}

			if (isSuper && !leftStatic && le instanceof ExDeRef)
			{
				asVar = (ExVar) le.getRightMostExpr();
				asCall.outerLevel = asVar.outerLevel;
				asCall.outerAccessStart = asVar.outerAccessStart;
			}

			if (isSuper && (asCall.dest.modifier & Modifier.M_ABSTR) != 0)
			{
				printPos(ctx, "can not call abstract method of super class");
				return false;
			}
		}
		else if (ri instanceof ExVar)
		{
			asVar = (ExVar) ri;
			if (qualifiedSuper || asVar.id.equals(SJava.KEY_THIS))
			{ //special case for (inner) class referencing (outer) instance
				if (le.baseType != StdTypes.T_DESC)
				{
					printPos(ctx, asVar.id + " in deref must have unit name on the left");
					return false;
				}

				if ((mthdContext.modifier & Modifier.M_STAT) != 0)
				{
					printPos(ctx, "can not access " + asVar.id + " in static method");
					return false;
				}

				if (!qualifiedSuper && inUnit == unitContext && !JMthd.checkInstance(mthdContext, asVar, ctx))
					return false;

				//search referenced outer class
				asVar.outerLevel = 0;
				asVar.outerAccessStart = unitContext;
				Unit search = unitContext;
				while (search != null && search != inUnit)
				{
					if ((search.modifier & Modifier.M_STAT) != 0)
					{
						printPos(ctx, "static inner class must not reference outer instance");
						return false;
					}
					asVar.outerLevel++;
					search = search.outerUnit;
				}

				if (search == null)
				{
					printPos(ctx, "invalid class for " + asVar.id);
					return false;
				}

				if (qualifiedSuper)
				{
					if (!asVar.varResolveSuper(inUnit, unitContext, mthdContext, ctx))
						return false;
				}
				else
					asVar.getTypeOf(Generics.self(inUnit, ctx));

				asVar.isThis = true;
			}
			else
			{ //there is a name to resolve
				if (le.param != null && le.arrDim == 0 && le.param.nextInterface(inUnit) != null)
				{
					Unit owner = le.param.unit == null ? unitContext : le.param.unit;
					asVar.dest = null;

					for (Unit bound = inUnit; bound != null; bound = le.param.nextInterface(bound))
					{
						if (!searchBound(bound, owner, asVar, ctx))
							return false;
					}

					if (asVar.dest != null && (asVar.dest.owner.modifier & Modifier.M_INDIR) != 0)
					{
						inUnit = asVar.dest.owner;
						inMthd = inUnit.initDyna;
					}
				}

				if (!asVar.varResolve(inPack, inUnit, inMthd, unitContext, mthdContext, resolveFlags, true, isSuper, preferredType, ctx))
				{
					ctx.out.print(ERREXT);
					return false;
				}

				thisReceiver = receiver instanceof ExVar && ((ExVar) receiver).isThis;
				asVar.borrow(receiver, mthdContext, resolveFlags, ctx);

				if (inPack != null)
					leftStatic = noGenLeftSide = true;
				else if (asVar.dest != null && (asVar.dest.modifier & Modifier.M_STAT) != 0)
				{
					leftStatic = true;
					noGenLeftSide = asVar.ensureClassContext || hasStaticQualifier();
				}

				if (isSuper && (leftStatic || le instanceof ExVar))
					noGenLeftSide = true;

				// Only the current instance shares the constructor's blank final assignment state.
				if (thisReceiver && !asVar.checkRead(resolveFlags, ctx))
				{
					ctx.out.print(ERREXT);
					return false;
				}
			}
			//check special case for flash array
			if (inUnit == ctx.rteSArray && le.typeSpecial == TypeRef.S_FLASHREF)
			{
				asVar.typeSpecial = TypeRef.S_FLASHREF;
			}
		}
		else if (ri instanceof ExNew)
		{
			if (le.baseType != T_QID || le.arrDim != 0)
			{
				printPos(ctx, "new in deref needs instance on left side");
				return false;
			}

			asNew = (ExNew) ri;

			if (!asNew.resolve(le, unitContext, mthdContext, resolveFlags, preferredType, ctx))
			{
				ctx.out.print(ERREXT);
				return false;
			}
		}
		else
		{
			compErr(ctx, "unknown ExDeref.ri element type");
			return false;
		}
		if (ctx.runtimeNull && ctx.dynaMem)
			runtimeClass = unitContext.getRefUnit(ctx.rteDynamicRuntime, true);

		getTypeOf(ri);
		effectType = ri.effectType;

		TypeRef storage = null;
		if (ri instanceof ExCall)
			storage = ((ExCall) ri).dest.retType;
		else if (ri instanceof ExVar && !leftStatic && asVar.dest != null && (param != null || args != null || enclosing != null))
		{
			storage = asVar.dest.type;
			getTypeOf(Generics.member(le, asVar.dest.owner, storage, ctx));

			if ((resolveFlags & RF_CHECKREAD) == 0 && asVar.dest.owner.typeParams != null && (mthdContext.marker & Marks.K_NUCH) == 0)
			{
				TypeRef owner = Generics.view(le, asVar.dest.owner, ctx);
				if (owner != null && owner.args == null)
				{
					asVar.printPos(ctx, "warning: unchecked write to raw ");
					owner.printType(ctx.out);
					ctx.out.print('.');
					ctx.out.print(asVar.id);
					ctx.out.print(" as ");
					printType(ctx.out);
					ctx.out.println();
				}
			}
		}

		if ((resolveFlags & RF_CHECKREAD) != 0 && ExRead.required(storage, this, preferredType, ctx))
		{
			read = new ExRead(this, storage);
			return read.prepare(unitContext, ctx);
		}

		return true;
	}
	
	static boolean searchBound(Unit unit, Unit owner, ExVar field, Context ctx)
	{
		for (Vrbl var = unit.vars; var != null; var = var.nextVrbl)
		{
			if (!var.name.equals(field.id))
				continue;

			if ((var.modifier & Modifier.M_PRIV) != 0 || (var.modifier & Modifier.M_PACP) != 0 && unit.pack.packDest != owner.pack.packDest)
				return true;

			if (field.dest != null && field.dest != var)
			{
				field.printPos(ctx, "ambiguous field ");
				ctx.out.print(field.id);
				return false;
			}

			field.dest = var;
			return true;
		}

		if (unit.extsID != null && !searchBound(unit.extsID.unitDest, owner, field, ctx))
			return false;

		for (QualIDList list = unit.extsImplIDList; list != null; list = list.nextQualID)
		{
			if (!searchBound(list.qid.unitDest, owner, field, ctx))
				return false;
		}

		return true;
	}

	private boolean hasStaticQualifier()
	{
		return leftStatic && !isSuper && (le.baseType == T_QID || le.arrDim != 0);
	}

	public int calcConstantType(Context ctx)
	{
		return isSuper || hasStaticQualifier() ? 0 : ri.calcConstantType(ctx);
	}
	
	public int getConstIntValue(Context ctx)
	{
		return ri.getConstIntValue(ctx);
	}
	
	public long getConstLongValue(Context ctx)
	{
		return ri.getConstLongValue(ctx);
	}
	
	public boolean isCompInitConstObject(Context ctx)
	{
		return (le.baseType == StdTypes.T_DESC || le.baseType == StdTypes.T_MAGC) && ri.isCompInitConstObject(ctx);
	}
	
	public ExConstInitObj getConstInitObj(Context ctx)
	{
		return isCompInitConstObject(ctx) ? ri.getConstInitObj(ctx) : null;
	}
	
	public Expr getRightMostExpr()
	{
		return ri.getRightMostExpr();
	}
	
	public Expr getLeftOfRightMostExpr()
	{
		return le.getRightMostExpr();
	}
	
	public AccVar getDestVar()
	{
		return ri.getDestVar();
	}
	
	// Evaluate an expression qualifying a static member before any arguments or assigned value.
	private void genStaticQualifier(int reg, Context ctx)
	{
		if (!hasStaticQualifier())
			return;

		int restore = ctx.arch.prepareFreeReg(reg, 0, 0, le.getRegType(ctx));
		int qualifier = ctx.arch.allocReg();
		le.genOutputVal(qualifier, ctx);
		ctx.arch.deallocRestoreReg(qualifier, 0, restore);
	}

	private boolean knownReceiver(Expr receiver, Unit unitContext, Mthd mthdContext)
	{
		if (mthdContext == null || (mthdContext.marker & (Marks.K_NOPT | Marks.K_INTR | Marks.K_NTCB | Marks.K_EXPORT)) != 0)
			return false;

		if (receiver instanceof ExStr)
			return true;

		// Constructors can supply their own instance through MAGIC.useAsThis.
		return receiver instanceof ExVar && ((ExVar) receiver).isThis && !receiver.isStructType() &&
				!mthdContext.isConstructor && mthdContext != unitContext.initDyna;
	}

	private void genReceiverNullCheck(int reg, Context ctx)
	{
		// A MAGIC.useAsThis constructor can call helpers before setting the instance register.
		if (!nonNullReceiver || ctx.explicitInstanceInit)
			genNullCheck(reg, runtimeClass, ctx);
	}

	static void genNullCheck(int reg, UnitList runtimeClass, Context ctx)
	{
		if (!ctx.runtimeNull)
			return;

		Instruction done = ctx.arch.getUnlinkedInstruction();
		int cond = ctx.arch.genCompPtrToNull(reg, Ops.C_NE);
		ctx.arch.genCondJmp(done, cond);

		// Shared libraries have no Java exception runtime. Trap before accessing a null receiver.
		if (ctx.imgOut instanceof SharedLibrary)
			ctx.arch.genNativeBoundException();
		else if (ctx.dynaMem)
		{
			ctx.arch.genSaveUnitContext();
			ctx.arch.genLoadUnitContext(ctx.arch.regClss, runtimeClass.relOff);
			ctx.arch.genCall(ctx.rteDRNullExcMd.relOff, ctx.arch.regClss, ctx.rteDRNullExcMd.parSize);
			ctx.arch.genRestUnitContext();
		}
		else
			ctx.arch.genCallConst(ctx.rteDRNullExcMd, ctx.rteDRNullExcMd.parSize);

		ctx.arch.appendInstruction(done);
	}

	public void genOutputAddr(int reg, Context ctx)
	{
		ExVar asVar;
		int extReg, restore2;

		genStaticQualifier(reg, ctx);

		if (le.baseType == StdTypes.T_MAGC)
		{ //left side is "MAGIC", this is an error
			compErr(ctx, "ExDeref.genOutputAddr not valid for MAGIC");
		}
		else if (noGenLeftSide)
			ri.genOutputAddr(reg, ctx);
		else if (calcConstantType(ctx) != 0)
			compErr(ctx, "ExDeref.genOutputAddr not valid for constant value");
		else if (ri instanceof ExCall)
			compErr(ctx, "ExDeref.genOutputAddr not valid for call");
		else if (ri instanceof ExVar)
		{
			asVar = (ExVar) ri;
			if (le.baseType == StdTypes.T_DESC)
			{ //left side just a reference to a unit
				asVar.useResu = true;
				if (ctx.dynaMem)
				{
					restore2 = ctx.arch.prepareFreeReg(0, 0, reg, le.getRegType(ctx));
					extReg = ctx.arch.allocReg();
					ctx.arch.genLoadUnitContext(extReg, leImportedClassIndexed.relOff);
					asVar.genOutputAddr(reg, extReg, ctx);
					ctx.arch.deallocRestoreReg(extReg, reg, restore2);
				}
				else
					asVar.genOutputAddr(reg, ctx);
			}
			else
			{ //left side is something that returns an object
				asVar.useResu = true;
				restore2 = ctx.arch.prepareFreeReg(0, 0, reg, le.getRegType(ctx));
				extReg = ctx.arch.allocReg();
				le.genOutputVal(extReg, ctx);
				genFieldNullCheck(extReg, ctx);
				asVar.genOutputAddr(reg, extReg, ctx);
				ctx.arch.deallocRestoreReg(extReg, reg, restore2);
			}
		}
		else
			compErr(ctx, "ExDeref.genOutputAddr with invalid type of ri");
	}
	
	public boolean canGenAddr(Unit unitContext, boolean allowSpecialWriteAccess, int resolveFlags, Context ctx)
	{
		if (bufferLength != null)
		{
			printPos(ctx, "Borrowed buffer length is read-only");
			return false;
		}

		AccVar field = ri.getDestVar();

		if (!allowSpecialWriteAccess && le.arrDim > 0 && field != null && field.name.equals("length"))
		{
			printPos(ctx, "Array length is read-only");
			ctx.out.println();
			return false;
		}

		if (!allowSpecialWriteAccess && field != null && (field.modifier & Modifier.M_FIN) != 0 &&
				(!thisReceiver || leftStatic || field.owner != unitContext))
			return false;

		return ri.canGenAddr(unitContext, allowSpecialWriteAccess, resolveFlags, ctx);
	}
	
	public void genOutputVal(int reg, Context ctx)
	{
		if (read != null && reg != 0)
			read.genOutputVal(reg, ctx);
		else
			genOutputRaw(reg, ctx);
	}

	@Override
	public void genOutputRaw(int reg, Context ctx)
	{
		if (arenaAllocation != null)
		{
			arenaAllocation.genOutputVal(reg, ctx);
			return;
		}

		if (bufferLength == null && ctx.imgOut instanceof SharedLibrary && le.arrDim > 0 &&
				ri instanceof ExVar && ((ExVar) ri).id.equals("length"))
		{
			int restore = ctx.arch.prepareFreeReg(reg, 0, 0, StdTypes.T_PTR);
			int pointer = ctx.arch.allocReg();
			le.genOutputVal(pointer, ctx);
			ExDeArray.genArrayLength(reg, pointer, ctx);
			ctx.arch.deallocRestoreReg(pointer, 0, restore);
			return;
		}

		if (bufferLength != null)
		{
			Instruction empty = ctx.arch.getUnlinkedInstruction();
			Instruction done = ctx.arch.getUnlinkedInstruction();
			int restore = ctx.arch.prepareFreeReg(reg, 0, 0, StdTypes.T_PTR);
			int pointer = ctx.arch.allocReg();
			le.genOutputVal(pointer, ctx);
			ctx.arch.genCondJmp(empty, ctx.arch.genCompPtrToNull(pointer, Ops.C_EQ));

			ctx.arch.genLoadVarVal(reg, ctx.arch.regBase, null, bufferLength.relOff, StdTypes.T_INT);
			ctx.arch.genCondJmp(done, ctx.arch.genCompValToConstVal(reg, 0, StdTypes.T_INT, Ops.C_GE));

			ctx.arch.appendInstruction(empty);
			ctx.arch.genLoadConstVal(reg, 0, StdTypes.T_INT);
			ctx.arch.appendInstruction(done);
			ctx.arch.deallocRestoreReg(pointer, 0, restore);
			return;
		}

		ExCall asCall;
		ExVar asVar;
		ExNew asNew;
		int leRegType, extReg, restore, restore2, type;

		genStaticQualifier(reg, ctx);

		if (le.baseType == StdTypes.T_MAGC)
			magic.genOutput(reg, ri, ctx); //left side is "MAGIC", special handling
		else if (noGenLeftSide || ri.calcConstantType(ctx) != 0)
			ri.genOutputVal(reg, ctx);
		else
		{
			if (ri instanceof ExCall)
			{
				asCall = (ExCall) ri;

				if ((asCall.dest.owner.marker & Marks.K_CALLBACK) != 0)
				{
					restore = ctx.arch.ensureFreeRegs(reg, 0, 0, 0);
					restore2 = ctx.arch.prepareFreeReg(0, 0, reg, StdTypes.T_PTR);
					extReg = ctx.arch.allocReg();
					le.genOutputVal(extReg, ctx);
					ctx.arch.genPush(extReg, StdTypes.T_PTR);
					ctx.arch.deallocRestoreReg(extReg, 0, restore2);

					asCall.genOutputPar(ctx);
					type = reg == 0 ? 0 : asCall.dest.retRegType;
					ctx.arch.genCallCallback(asCall.dest, type);

					if (type != 0)
						ctx.arch.genMoveFromPrimary(reg, type);

					ctx.arch.deallocRestoreReg(0, reg, restore);
					return;
				}

				if (reg != 0 && !leftStatic && !isSuper && !ctx.indirScalars && le.getRegType(ctx) == StdTypes.T_PTR &&
						asCall.par == null && asCall.forwardTarget == null && asCall.dest instanceof JMthd && !asCall.dest.inGenOutput)
				{
					AccVar field = ((JMthd) asCall.dest).inlineField(ctx);
					if (field != null && ctx.arch.mayInline())
					{
						restore2 = ctx.arch.prepareFreeReg(0, 0, reg, StdTypes.T_PTR);
						extReg = ctx.arch.allocReg();
						le.genOutputVal(extReg, ctx);
						genReceiverNullCheck(extReg, ctx);
						ctx.arch.genLoadVarVal(reg, extReg, null, field.relOff, field.type.baseType);
						ctx.arch.deallocRestoreReg(extReg, reg, restore2);
						return;
					}
				}

				restore = ctx.arch.ensureFreeRegs(reg, 0, 0, 0);
				if (isSuper)
				{
					if (asCall.outerLevel > 0)
						ctx.arch.genSaveInstContext();

					if (ctx.dynaMem)
					{
						restore2 = ctx.arch.prepareFreeReg(0, 0, reg, StdTypes.T_PTR);
						extReg = ctx.arch.allocReg();
						asCall.genOutputPar(ctx);
						ctx.arch.genLoadUnitContext(extReg, leImportedClassIndexed.relOff);

						if (asCall.outerLevel > 0)
							asCall.loadOuterInstance(ctx);

						ctx.arch.genCall(asCall.dest.relOff, extReg, asCall.dest.parSize);
						ctx.arch.deallocRestoreReg(extReg, reg, restore2);
					}
					else
					{
						asCall.genOutputPar(ctx);

						if (asCall.outerLevel > 0)
							asCall.loadOuterInstance(ctx);

						Mthd target = ctx.arenaBody && !leftStatic ? ((JMthd) asCall.dest).arenaCopy(ctx) : asCall.dest;
						ctx.arch.genCallConst(target, target.parSize);
					}

					if (asCall.outerLevel > 0)
						ctx.arch.genRestInstContext();

					if (reg != 0)
					{
						if ((type = asCall.dest.retRegType) != 0)
							ctx.arch.genMoveFromPrimary(reg, type);
					}
				}
				else
				{
					if (leftStatic)
					{
						if (ctx.dynaMem)
						{
							ctx.arch.genSaveUnitContext();
							asCall.genOutputPar(ctx);
							ctx.arch.genLoadUnitContext(ctx.arch.regClss, leImportedClassIndexed.relOff);
						}
						else
							asCall.genOutputPar(ctx);
						//no else: call is statically bound and everything inside is statically resolved, no class context needed
						asCall.genOutputCall(reg, 0, ctx);
						if (ctx.dynaMem)
							ctx.arch.genRestUnitContext();
					}
					else
					{ //left side is something that returns an object
						restore2 = ctx.arch.prepareFreeReg(0, 0, reg, le.getRegType(ctx));
						extReg = ctx.arch.allocReg();
						ctx.arch.genSaveInstContext();
						le.genOutputVal(extReg, ctx);
						asCall.genOutputPar(ctx);
						genReceiverNullCheck(extReg, ctx);
						ctx.arch.genLoadInstContext(extReg);
						asCall.genOutputCall(reg, extReg, ctx);
						ctx.arch.genRestInstContext();
						ctx.arch.deallocRestoreReg(extReg, reg, restore2);
					}
				}
				ctx.arch.deallocRestoreReg(0, reg, restore);
			}
			else if (ri instanceof ExVar)
			{
				asVar = (ExVar) ri;

				if (reg != 0 && sharedField(asVar, ctx))
				{
					genSharedRead(le, asVar.dest, reg, ctx);
					return;
				}

				if (le.baseType == StdTypes.T_DESC && !ctx.dynaMem)
				{
					//variable access is statically bound, no class context needed
					asVar.genOutputVal(reg, 0, ctx);
				}
				else
				{
					//variable access is dynamically bound, access via class context or result
					if (le.baseType == StdTypes.T_DESC)
						leRegType = StdTypes.T_PTR;
					else
						leRegType = le.getRegType(ctx);
					restore2 = ctx.arch.prepareFreeReg(0, 0, reg, leRegType);
					extReg = ctx.arch.allocReg();
					if (le.baseType == StdTypes.T_DESC)
					{ //left side is a reference to a unit
						ctx.arch.genLoadUnitContext(extReg, leImportedClassIndexed.relOff);
						asVar.useResu = true;
					}
					else
					{ //left side is something that returns an object
						le.genOutputVal(extReg, ctx);
						asVar.useResu = true;
						genFieldNullCheck(extReg, ctx);
					}
					asVar.genOutputVal(reg, extReg, ctx);
					ctx.arch.deallocRestoreReg(extReg, reg, restore2);
				}
			}
			else if (ri instanceof ExNew)
			{
				asNew = (ExNew) ri;
				restore2 = ctx.arch.prepareFreeReg(reg, 0, 0, StdTypes.T_PTR);
				extReg = ctx.arch.allocReg();
				le.genOutputVal(extReg, ctx);
				genReceiverNullCheck(extReg, ctx);
				asNew.genOutputVal(reg, extReg, ctx);
				ctx.arch.deallocRestoreReg(extReg, reg, restore2);
			}
			else
			{
				compErr(ctx, "ExDeref.genOutputVal with invalid type of ri");
			}
		}
	}
	
	// A primitive field read can finish before the receiver needs a persistent pin.
	private boolean sharedField(ExVar member, Context ctx)
	{
		if (!(ctx.imgOut instanceof SharedLibrary) || !ctx.runtimeNull || ctx.indirScalars || ctx.arenaBody ||
				leftStatic || isSuper || le.borrowOffset != 0 || le.arenaAccess ||
				le.baseType != T_QID || le.arrDim != 0 || le.param != null || le.typeSpecial != TypeRef.S_NOSPECIAL ||
				le.qid == null || le.qid.unitDest == null || le.isStructType() || le.getRegType(ctx) != StdTypes.T_PTR ||
				(le.qid.unitDest.marker & Marks.K_CALLBACK) != 0)
			return false;

		Expr source = le;

		if (source instanceof ExDeRef)
		{
			ExDeRef access = (ExDeRef) source;

			if (!access.leftStatic || access.isSuper || access.le.baseType != StdTypes.T_DESC)
				return false;

			source = access.ri;
		}

		if (!(source instanceof ExVar) || source.borrowOffset != 0)
			return false;

		ExVar receiver = (ExVar) source;
		AccVar slot = receiver.dest;
		AccVar field = member.dest;

		return receiver.outerLevel == 0 && !receiver.constObject && slot instanceof Vrbl && !((Vrbl) slot).addressTaken &&
				libraryReference(slot, ctx) && slot.type.param == null && slot.type.typeSpecial == TypeRef.S_NOSPECIAL &&
				slot.location == AccVar.L_CLSSREL && (slot.modifier & (Modifier.M_FIN | Modifier.M_VOLAT)) == 0 &&
				field != null && field.location == AccVar.L_INSTSCL && LibraryConstructor.scalar(field.type) && field.type.typeSpecial == TypeRef.S_NOSPECIAL &&
				(field.modifier & Modifier.M_VOLAT) == 0 && member.outerLevel == 0;
	}

	private static void genBeginRead(Expr slot, int pointer, Context ctx)
	{
		Mthd begin = ((SharedLibrary) ctx.imgOut).arrayHelper("beginRead");
		slot.genOutputAddr(pointer, ctx);
		ctx.arch.genPush(pointer, StdTypes.T_PTR);
		ctx.arch.genCallConst(begin, begin.parSize);
		ctx.arch.genMoveFromPrimary(pointer, StdTypes.T_PTR);

		// A failed dereference must leave the reader count balanced before the trap.
		Instruction valid = ctx.arch.getUnlinkedInstruction();
		ctx.arch.genCondJmp(valid, ctx.arch.genCompPtrToNull(pointer, Ops.C_NE));
		genEndRead(slot, pointer, ctx);
		ctx.arch.genNativeBoundException();
		ctx.arch.appendInstruction(valid);
	}

	private static void genEndRead(Expr slot, int pointer, Context ctx)
	{
		Mthd end = ((SharedLibrary) ctx.imgOut).arrayHelper("endRead");
		ctx.arch.genLoadVarAddr(pointer, 0, slot.getDestVar(), 0);
		ctx.arch.genPush(pointer, StdTypes.T_PTR);
		ctx.arch.genCallConst(end, end.parSize);
	}

	static void genSharedRead(Expr slot, AccVar field, int reg, Context ctx)
	{
		int type = field.type.baseType;
		int restore = ctx.arch.ensureFreeRegs(reg, 0, 0, 0);
		int pointerRestore = ctx.arch.prepareFreeReg(0, 0, reg, StdTypes.T_PTR);
		int pointer = ctx.arch.allocReg();
		genBeginRead(slot, pointer, ctx);
		ctx.arch.genLoadVarVal(reg, pointer, null, field.relOff, type);

		// Keep the x87 register allocated while the value is on the machine stack.
		if ((type == StdTypes.T_FLT || type == StdTypes.T_DBL) && ctx.arch instanceof sjc.backend.x86.X86Base)
		{
			ctx.arch.genSaveFloating(type);
			genEndRead(slot, pointer, ctx);
			ctx.arch.genRestFloating(type, false);
		}
		else
		{
			ctx.arch.genPush(reg, type);
			genEndRead(slot, pointer, ctx);
			ctx.arch.genPop(reg, type);
		}

		ctx.arch.deallocRestoreReg(pointer, reg, pointerRestore);
		ctx.arch.deallocRestoreReg(0, reg, restore);
	}

	private void genFieldNullCheck(int reg, Context ctx)
	{
		// Native struct pointers are borrowed from C and have no Java exception runtime.
		if (ctx.imgOut instanceof SharedLibrary && le.isStructType())
			return;

		genReceiverNullCheck(reg, ctx);
	}

	private boolean checkFieldReceiver(Context ctx)
	{
		return ctx.runtimeNull && !leftStatic && !isSuper && le.baseType == T_QID && !le.isStructType() && ri instanceof ExVar;
	}

	@Override
	public void genOutputPrepareAssignTo(int destReg, int newValueReg, Expr newValue, Context ctx)
	{
		if (!checkFieldReceiver(ctx) || newValue instanceof ExBoxAssign || newValue instanceof ExStrAssign)
		{
			super.genOutputPrepareAssignTo(destReg, newValueReg, newValue, ctx);
			return;
		}

		// A simple field store evaluates the right side before checking the saved receiver.
		le.genOutputVal(destReg, ctx);
		newValue.genOutputVal(newValueReg, ctx);

		if (!nonNullReceiver || ctx.explicitInstanceInit)
		{
			int type = newValue.getRegType(ctx);
			ctx.arch.genSaveFloating(type);
			genNullCheck(destReg, runtimeClass, ctx);
			ctx.arch.genRestFloating(type, false);
		}

		ExVar field = (ExVar) ri;
		field.useResu = true;
		field.genOutputAddr(destReg, destReg, ctx);
	}

	public void genOutputAssignTo(int newValueReg, Expr newValue, Context ctx)
	{
		ExVar asVar;
		int leRegType, extReg, restore2;

		genStaticQualifier(newValueReg, ctx);

		if (checkFieldReceiver(ctx))
		{
			// A generic field uses its declared storage width even when read as an interface.
			int type = ri.getDestVar().type.getRegType(ctx);
			super.genOutputAssignTo(newValueReg, newValue, type, type, ctx);
		}
		else if (le.baseType == StdTypes.T_MAGC)
			super.genOutputAssignTo(newValueReg, newValue, ctx);
		else if (noGenLeftSide || ri.calcConstantType(ctx) != 0)
			ri.genOutputAssignTo(newValueReg, newValue, ctx);
		else if (ri instanceof ExVar)
		{
			asVar = (ExVar) ri;
			if (le.baseType == StdTypes.T_DESC && !ctx.dynaMem)
			{
				//variable access is statically bound, no class context needed
				asVar.genOutputAssignTo(0, newValueReg, newValue, ctx);
			}
			else
			{
				if (le.baseType == StdTypes.T_DESC)
					leRegType = StdTypes.T_PTR;
				else
					leRegType = le.getRegType(ctx);
				//variable access is dynamically bound, access via class context or result
				restore2 = ctx.arch.prepareFreeReg(newValueReg, 0, 0, leRegType);
				extReg = ctx.arch.allocReg();
				if (le.baseType == StdTypes.T_DESC)
				{ //left side is a reference to a unit
					ctx.arch.genLoadUnitContext(extReg, leImportedClassIndexed.relOff);
					asVar.useResu = true;
				}
				else
				{ //left side is something that returns an object
					le.genOutputVal(extReg, ctx);
					asVar.useResu = true;
					genFieldNullCheck(extReg, ctx);
				}
				asVar.genOutputAssignTo(extReg, newValueReg, newValue, ctx);
				ctx.arch.deallocRestoreReg(extReg, 0, restore2);
			}
		}
		else
			super.genOutputAssignTo(newValueReg, newValue, ctx);
	}
}
