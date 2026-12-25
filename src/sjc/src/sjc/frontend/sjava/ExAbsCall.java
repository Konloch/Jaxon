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

import sjc.compbase.*;

/**
 * ExAbsCall: abstract expression with basic resolving for all types of calls
 *
 * @author S. Frenz
 * @version 120404 added extra parameter to beautify super visibility condition check, changed error message
 * version 120402 added special visibility condition for super-call
 * version 110219 added support for native calls in embedded mode
 * version 101231 adopted changed Unit
 * version 101210 adopted changed Architecture
 * version 101202 fixed offset calculation in call of native methods
 * version 101128 added check for native callback methods
 * version 101015 adopted changed Expr
 * version 100929 added support for implicit base type conversions
 * version 100902 fixed overloaded-check in searchCalledMethod
 * version 100512 adopted changed Modifier/Marks
 * version 100505 optimized searchCalledMethod, adopted changed Mthd
 * version 100421 added check for interrupt methods
 * version 100319 adopted changed Mthd
 * version 091026 adopted changed minimumAccessLevel return value
 * version 091021 adopted changed minimumAccessLevel checks and modifier declarations
 * version 091005 adopted changed Expr
 * version 091001 adopted changed memory interface
 * version 090916 stopped method searching before switching to outer unit if a matching method was found
 * version 090724 adopted changed Expr
 * version 090718 adopted changed Expr
 * version 090619 adopted change in Architecture
 * version 090218 made use of centralized access level check
 * version 090207 added copyright notice
 * version 080712 fixed implicit conversion of interface parameters
 * version 080607 clarified error output
 * version 080629 added check to support noInlineMthdObj-option
 * version 080614 adopted changed Unit.searchVariable
 * version 080610 added throwable reporting
 * version 080106 added support for constructors of anonymous inner classes
 * version 080105 adopted changed signature of Unit.isParent
 * version 071227 cleaned up checkImplicitConverts, added support for inner units
 * version 071001 added support for native method calls
 * version 070909 optimized signature of Expr.resolve
 * version 070812 added support for float and double
 * version 070731 adopted renaming of id to name
 * version 070727 adopted change of Mthd.id from PureID to String
 * version 070628 adopted changes for "Expr extends TypeRef"
 * version 070527 made genOutputSinglePar static and optimized parameter access
 * version 070521 setting M_NDDESC of overloaded methods
 * version 070506 better error message
 * version 070114 fixed access control for methods, reduced access level where possible
 * version 070111 adapted change in printPos and compErr
 * version 070101 adopted change in genCall
 * version 061231 added check to avoid recursive inlining
 * version 061225 support for inline code instead of call
 * version 061211 setting flag for called methods
 * version 061203 optimized calls to printPos and compErr
 * version 061111 minor changes
 * version 061030 changed detection of indirectCall
 * version 060721 added optimization for pushed constants
 * version 060628 added support for static compilation
 * version 060621 implicit conversion for object->interface
 * version 060607 initial version
 */

public abstract class ExAbsCall extends Expr
{
	private static final String UNCLEARREGS = "ExAbsCall.genOutputPar has not enough free regs (reduce complexity)";
	
	protected FilledParam par;
	protected Mthd dest;
	protected Mthd forwardTarget;
	protected TypeRef receiver, expectedType, resultType;
	protected TypeRef[] typeArgs;
	private Reified.Invocation invocation;
	protected int outerLevel; //used for access of outer units
	protected Unit outerAccessStart; //used for access of outer units
	protected boolean implContextSwitch;
	private boolean callViaIntf;
	private boolean expanded;
	
	protected ExAbsCall(int fid, int il, int ic)
	{
		super(fid, il, ic);
	}
	
	protected boolean resolveInMthd(String name, boolean asConstr, Unit inUnit, Mthd inMthd, Unit unitContext, Mthd mthdContext, int resolveFlags, boolean partOfSuper, Context ctx)
	{
		FilledParam pa;
		Mthd omthd;
		int accessLevel;
		
		//test for specials
		if (SJava.isSpecialName(name))
		{
			printPos(ctx, "invalid use of reserved name \"");
			ctx.out.print(name);
			ctx.out.print("\" in call");
			return false;
		}

		if (typeArgs != null)
		{
			for (int i = 0; i < typeArgs.length; i++)
			{
				if (!typeArgs[i].resolveType(unitContext, mthdContext, ctx) || !Generics.reference(typeArgs[i], true, ctx))
					return false;
			}
		}

		boolean allowExtension = partOfSuper || inUnit == unitContext || !asConstr && unitContext.isParent(inUnit, ctx);

		if (asConstr && inUnit.explConstr && inUnit instanceof Clss && ((Clss) inUnit).anonymous && name.equals(inUnit.name))
		{
			if (inUnit.extsID == null || inUnit.extsID.unitDest == null)
			{
				printPos(ctx, "invalid constructor call inside anonymous class");
				return false;
			}

			if (inUnit.extsID.unitDest.explConstr)
			{
				inUnit = inUnit.extsID.unitDest;
				name = inUnit.name;
			}
		}

		int count = 0;
		for (pa = par; pa != null; pa = pa.nextParam)
			count++;

		int index = 0;
		for (pa = par; pa != null; pa = pa.nextParam)
		{
			TypeRef target = null;

			if (forwardTarget == null && (pa.expr instanceof ExAbsCall || pa.expr instanceof ExDeRef))
				target = argumentType(inUnit, asConstr, name, count, index, unitContext, allowExtension, ctx);

			if (!pa.expr.resolve(unitContext, mthdContext, resolveFlags | RF_CHECKREAD, target, ctx))
				return false;

			index++;
		}

		//check if implicit constructor
		if (asConstr && !inUnit.explConstr)
		{
			if (par != null)
			{
				printPos(ctx, "implicit constructor must not have parameters");
				return false;
			}
			if ((inUnit.modifier & Modifier.M_INDIR) != 0)
			{
				printPos(ctx, "can not make instance of interface");
				return false;
			}
			callViaIntf = false;
			dest = inUnit.initDyna;

			if (receiver != null && receiver.args != null && receiver.args.length == 0)
			{
				TypeInference inference = new TypeInference(inUnit.typeParams);
				receiver.args = inference.infer(this, dest, receiver, true, true, ctx);

				if (receiver.args == null)
					return false;
			}
		}
		//search matching method/constructor
		else
		{
			if (forwardTarget != null)
			{
				dest = forwardTarget;
				resultType = Generics.erase(dest.retType);
			}
			else
			{
				dest = searchCalledMethod(inUnit, asConstr, mthdContext.marker, name, count, unitContext, allowExtension, ctx);

				if (dest == null)
					return false;
			}

			callViaIntf = (dest.owner.modifier & Modifier.M_INDIR) != 0;

			if (expanded && !packArguments(unitContext, mthdContext, resolveFlags, ctx))
				return false;

			if (!checkImplicitConverts(unitContext, mthdContext, ctx))
				return false;
		}
		//check modifiers
		if (((inMthd.modifier & Modifier.M_STAT) != 0) && (dest.modifier & Modifier.M_STAT) == 0)
		{
			printPos(ctx, "can not call dynamic method in static context");
			return false;
		}
		if ((dest.marker & (Marks.K_INTR | Marks.K_NTCB)) != 0)
		{
			printPos(ctx, "can not call interrupt method ");
			dest.printNamePar(ctx.out);
			ctx.out.print(" directly");
			return false;
		}

		if ((accessLevel = methodAccess(unitContext, dest, dest, allowExtension, ctx)) == Modifier.M_ERROR)
			return false;

		if (ctx.imgOut instanceof sjc.output.SharedLibrary && !LibraryArena.call(this, mthdContext, ctx))
			return false;

		dest.modifier |= accessLevel | Modifier.MA_ACCSSD;

		if ((resolveFlags & RF_DEAD_CODE) == 0)
			mthdContext.addCall(dest);

		// An abstract target needs a dispatch slot even when no subclass is linked.
		omthd = (dest.modifier & Modifier.M_ABSTR) != 0 ? dest : dest.ovldMthd;
		while (omthd != null)
		{
			omthd.modifier |= Modifier.M_NDDESC;
			omthd = omthd.ovldMthd;
		}

		for (QualIDList curThrows = dest.throwsList; curThrows != null; curThrows = curThrows.nextQualID)
			if (!mthdContext.handlesThrowable(this, curThrows.qid.unitDest, ctx))
				return false;

		return true;
	}

	private Unit methodParent(Unit unit, Context ctx)
	{
		if (receiver != null && receiver.param != null && (unit != ctx.langRoot || receiver.qid.unitDest == ctx.langRoot) &&
				(unit.extsID == null || unit.extsID.unitDest == ctx.langRoot))
		{
			Unit next = receiver.param.nextInterface(unit);
			if (next != null)
				return next;

			if (receiver.qid.unitDest == ctx.langRoot)
				return null;
		}

		if (unit.extsID != null)
			return unit.extsID.unitDest;

		if ((unit.modifier & Modifier.M_INDIR) != 0 && receiver != null && receiver.baseType == T_QID)
			return ctx.langRoot;

		return null;
	}

	private boolean candidate(Unit unit, Mthd method, boolean asConstr, String name, Context ctx)
	{
		if (method.bridgeTarget != null || method.isConstructor != asConstr || !name.equals(method.name))
			return false;

		if (method.owner != unit && (method.modifier & Modifier.M_PRIV) != 0)
			return false;

		if ((method.modifier & Modifier.M_PACP) != 0)
		{
			for (Unit current = unit; current != method.owner; current = methodParent(current, ctx))
			{
				if (current == null || current.pack.packDest != method.owner.pack.packDest)
					return false;
			}
		}

		// An interface can redeclare an Object method or overload it with a different signature.
		if (method.owner == ctx.langRoot && (unit.modifier & Modifier.M_INDIR) != 0)
			return (method.modifier & (Modifier.M_PUB | Modifier.M_STAT)) == Modifier.M_PUB && unit.searchMethod(method, ctx) == null;

		return true;
	}

	private int methodAccess(Unit caller, Token token, Mthd method, boolean allowExtension, Context ctx)
	{
		return caller.minimumAccessLevel(token, method.name, method.owner, method.modifier, allowExtension || (method.modifier & Modifier.M_STAT) != 0, ctx);
	}

	private TypeRef argumentType(Unit inUnit, boolean asConstr, String name, int count, int index, Unit caller, boolean allowExtension, Context ctx)
	{
		Mthd match = null, variable = null;
		boolean ambiguous = false;

		for (Unit unit = inUnit; unit != null; unit = methodParent(unit, ctx))
		{
			for (Mthd method = unit.mthds; method != null; method = method.nextMthd)
			{
				if (!candidate(inUnit, method, asConstr, name, ctx) ||
						methodAccess(caller, null, method, allowExtension, ctx) == Modifier.M_ERROR)
					continue;

				if (method.parCnt != count)
				{
					if (CallSignature.variableArity(method, count) && !Generics.genericSignature(method))
					{
						if (variable == null)
							variable = method;
						else if (!method.isOverloadedBy(variable))
							ambiguous = true;
					}

					continue;
				}

				if (match != null && !method.isOverloadedBy(match))
					return null;

				if (match == null)
					match = method;
			}

			if (asConstr)
				break;
		}

		if (match == null && !ambiguous)
			match = variable;

		if (match == null || match.typeParams != null && (typeArgs == null || typeArgs.length != match.typeParams.length))
			return null;

		Param param = match.param;
		for (int i = 0; i < index && !param.varargs; i++)
			param = param.nextParam;

		TypeRef type = param.type;
		Unit owner = match.sourceOwner();

		if ((owner.typeParams != null || Generics.genericOwner(owner)) && (match.modifier & Modifier.M_STAT) == 0)
		{
			if (receiver != null && receiver.args != null && receiver.args.length == 0)
				return null;

			type = Generics.member(receiver == null ? Generics.self(inUnit, ctx) : receiver, owner, type, ctx);
		}

		if (match.typeParams != null)
			type = Generics.substitute(type, match.typeParams, typeArgs, ctx);

		if (param.varargs && match.parCnt != count)
		{
			type = type.copy();
			type.arrDim--;
		}

		return type;
	}

	private Mthd searchCalledMethod(Unit inUnit, boolean asConstr, int marker, String mthdName, int count, Unit caller, boolean allowExtension, Context ctx)
	{
		boolean allowBaseTypeConv = (marker & Marks.K_EXPC) == 0;
		boolean foundName = false;
		boolean staticContext = false;
		CallSignature best = null, rejected = null;
		Mthd hidden = null;
		Unit curClass = inUnit, lastInner = inUnit;
		int curLevel = 0;
		
		if (asConstr && (inUnit.modifier & Modifier.M_INDIR) != 0)
		{
			printPos(ctx, "indirect unit does not have a constructor");
			return null;
		}

		do
		{
			for (Mthd method = curClass.mthds; method != null; method = method.nextMthd)
			{
				if (!candidate(lastInner, method, asConstr, mthdName, ctx))
					continue;

				foundName = true;

				if (method.parCnt != count && !CallSignature.variableArity(method, count))
					continue;

				if (methodAccess(caller, null, method, allowExtension, ctx) == Modifier.M_ERROR)
				{
					hidden = method;
					continue;
				}

				CallSignature candidate = new CallSignature(method, lastInner, curLevel);

				if (method.parCnt == count && candidate.check(this, allowBaseTypeConv, false, ctx))
				{
					best = candidate.select(best, ctx);
					continue;
				}

				if (rejected == null || candidate.generic && !rejected.generic)
					rejected = candidate;

				if ((best == null || best.expanded) && CallSignature.variableArity(method, count))
				{
					candidate = new CallSignature(method, lastInner, curLevel);

					if (candidate.expand(this, count, allowBaseTypeConv, ctx))
						best = candidate.select(best, ctx);
				}
			}

			if (asConstr)
				break;

			Unit parent = methodParent(curClass, ctx);

			if (parent != null)
				curClass = parent;
			else if (lastInner.outerUnit != null && !foundName && receiver == null)
			{
				if ((lastInner.modifier & Modifier.M_STAT) != 0)
					staticContext = true;

				lastInner = curClass = lastInner.outerUnit;
				curLevel++;
			}
			else
				break; //terminate search: no other class to search in
		} while (curClass != null);

		if (best != null && best.next == null)
		{
			if (staticContext && (best.method.modifier & Modifier.M_STAT) == 0)
			{
				printPos(ctx, "can not call dynamic method in static context");
				return null;
			}

			if ((outerLevel = best.level) > 0)
				outerAccessStart = inUnit;

			if (best.diamond != null)
				receiver.args = best.diamond;

			resultType = best.result;
			expanded = best.expanded;

			if (ctx.reified != null && best.method.typeParams != null)
				invocation = ctx.reified.invoke(this, caller, best.method, best.arguments);

			if ((marker & Marks.K_NUCH) == 0)
				best.warn(this, ctx);

			return best.method;
		}

		if (best == null && rejected != null && rejected.generic)
		{
			rejected.check(this, allowBaseTypeConv, true, ctx);
			return null;
		}

		if (best == null && rejected == null && hidden != null)
		{
			methodAccess(caller, this, hidden, allowExtension, ctx);
			return null;
		}

		if (best == null && asConstr && par == null && inUnit.explStdConstr && inUnit.extsID != null)
		{
			//there is an explicit standard constructor, but we did not find it => search parent
			return searchCalledMethod(inUnit.extsID.unitDest, true, marker, inUnit.extsID.unitDest.name, 0, caller, allowExtension, ctx);
		}

		printPos(ctx, null);
		if (asConstr)
			ctx.out.print(": constructor ");
		else
			ctx.out.print(": method ");
		ctx.out.print(mthdName);
		ctx.out.print("(");
		if (par != null)
			par.printTypes(ctx.out);

		if (best == null)
		{
			ctx.out.print(") not found");
			if (asConstr)
				ctx.out.print(" (has parent an explicit constructor?)");
		}
		else
			ctx.out.print(") is ambiguous, use explicit type arguments or a typed local");
		return null;
	}
	
	protected void genOutputPar(Context ctx)
	{ //called from genOutputVal and ExDeref
		FilledParam pa;
		int off, reg, type;
		
		if (invocation != null && dest.typeArgSize != 0)
			invocation.genArgument(ctx);

		pa = par;
		if ((dest.owner.marker & Marks.K_CALLBACK) != 0 ||
				(dest.modifier & Modifier.M_NAT) != 0 && !(ctx.imgOut instanceof sjc.backend.wasm.WasmModule))
		{ //special case: C-style parameter order
			ctx.arch.genReserveNativeStack(dest.parSize); //allocate space for parameters
			off = 0; //start at stack pointer offset +0
			while (pa != null)
			{
				type = pa.expr.getRegType(ctx);
				if (ctx.arch.prepareFreeReg(0, 0, 0, type) != 0)
				{
					pa.printPos(ctx, UNCLEARREGS);
					ctx.out.println();
					ctx.err = true;
					return;
				}
				reg = ctx.arch.allocReg();
				pa.expr.genOutputVal(reg, ctx);
				ctx.arch.genStoreNativeParameter(off, reg, type);
				ctx.arch.deallocRestoreReg(reg, 0, 0);
				pa = pa.nextParam;
				switch (type)
				{ //increase stack offset for next parameter
					case StdTypes.T_DPTR:
						off += ctx.arch.relocBytes * 2;
						break;
					case StdTypes.T_PTR:
						off += ctx.arch.relocBytes;
						break;
					default:
						off += getMinSize(type);
				}
				off = (off + ctx.arch.stackClearBits) & ~ctx.arch.stackClearBits;
			}
		}
		else
			while (pa != null)
			{ //normal case: generate and push parameters
				genOutputSinglePar(pa.expr, ctx); //generate current parameter
				pa = pa.nextParam;
			}
	}
	
	protected static void genOutputSinglePar(Expr paEx, Context ctx)
	{ //called from genOutputPar and ExNew
		int type, reg;
		
		type = paEx.getRegType(ctx);
		if (type == 0)
		{
			paEx.compErr(ctx, "parameter can not have result void");
			return;
		}
		switch (paEx.calcConstantType(ctx))
		{
			case T_INT:
				ctx.arch.genPushConstVal(paEx.getConstIntValue(ctx), type);
				break;
			case T_LONG:
				switch (type)
				{
					case T_LONG:
						ctx.arch.genPushConstDoubleOrLongVal(paEx.getConstLongValue(ctx), false);
						break;
					case T_DBL:
						ctx.arch.genPushConstDoubleOrLongVal(paEx.getConstLongValue(ctx), true);
						break;
					default:
						paEx.compErr(ctx, "unknown long constant type");
						return;
				}
				break;
			default:
				if (ctx.arch.prepareFreeReg(0, 0, 0, type) != 0)
				{
					paEx.printPos(ctx, UNCLEARREGS);
					ctx.out.println();
					ctx.err = true;
					return;
				}
				reg = ctx.arch.allocReg();
				paEx.genOutputVal(reg, ctx);
				ctx.arch.genPush(reg, type);
				ctx.arch.deallocRestoreReg(reg, 0, 0);
		}
	}
	
	private boolean inheritedByFinalClass()
	{
		if (receiver == null || receiver.baseType != T_QID || receiver.arrDim != 0 || receiver.param != null ||
				receiver.qid == null || (dest.modifier & Modifier.M_ABSTR) != 0)
			return false;

		Unit unit = receiver.qid.unitDest;
		if (unit == null || (unit.modifier & (Modifier.M_FIN | Modifier.M_INDIR)) != Modifier.M_FIN)
			return false;

		// A sibling may override the method. Keep dispatch if an intervening class declares a possible override or bridge.
		while (unit != dest.owner)
		{
			for (Mthd method = unit.mthds; method != null; method = method.nextMthd)
				if (dest.name.equals(method.name))
					return false;

			if (unit.extsID == null || unit.extsID.unitDest == null)
				return false;

			unit = unit.extsID.unitDest;
		}

		return true;
	}

	protected void genOutputCall(int reg, int obj, Context ctx)
	{ //called from ExDeref and ExCall.genOutputVal (latter not for intf)
		int type;
		boolean forceInline;
		
		// Synthesized calls such as floating-point remainder can bypass the region proof.
		if (this instanceof ExCall && (dest.modifier & Modifier.M_STAT) != 0 && (((ExCall) this).regionCall || ctx.regionBody) &&
				dest instanceof JMthd && ((JMthd) dest).regionChecked)
			ctx.arch.genCallConst(((JMthd) dest).regionCopy(ctx), dest.parSize);
		else if ((arenaAccess || ctx.arenaBody) && (dest.modifier & Modifier.M_STAT) == 0)
		{
			if (LibraryArena.virtual(dest))
				LibraryDispatch.call(dest, true, ctx);
			else
				ctx.arch.genCallConst(((JMthd) dest).arenaCopy(ctx), dest.parSize);
		}
		else if (dest.linkSymbol != null)
		{
			if (ctx.imgOut instanceof sjc.output.ARM64Object)
				((sjc.backend.arm.ARM64) ctx.arch).genLinkCall(dest);
			else if (ctx.imgOut instanceof sjc.output.PPCObject)
				((sjc.backend.ppc.PPC) ctx.arch).genLinkCall(dest);
			else if (ctx.imgOut instanceof sjc.output.MIPSObject)
				((sjc.backend.mips.MIPS) ctx.arch).genLinkCall(dest);
			else if (ctx.imgOut instanceof sjc.output.AMD64Object)
			{
				int address = ((sjc.output.AMD64Object) ctx.imgOut).external(dest.linkSymbol);
				ctx.arch.genCallNative(null, address, false, dest.parSize, reg == 0 ? 0 : getRegType(ctx));
			}
			else if (ctx.imgOut instanceof sjc.output.XboxImage)
			{
				int address = ((sjc.output.XboxImage) ctx.imgOut).external(dest.linkSymbol);
				ctx.arch.genCallNative(null, address, false, dest.parSize, reg == 0 ? 0 : getRegType(ctx));
			}
			else
				((sjc.backend.arm.ARM7) ctx.arch).genLinkCall(dest);
		}
		else if (dest.importModule != null)
			ctx.arch.genCallImport(dest, reg == 0 ? 0 : getRegType(ctx));
		else if ((dest.modifier & Modifier.M_NAT) != 0 && !(ctx.imgOut instanceof sjc.backend.wasm.WasmModule))
		{ //call native method
			ctx.arch.genCallNative(!ctx.embedded ? dest.nativeAddress.owner.outputLocation : ctx.ramLoc,
					dest.nativeAddress.relOff, ctx.dynaMem, dest.parSize, reg == 0 ? 0 : getRegType(ctx));
		}
		else if (!callViaIntf)
		{ //normal call via object or class
			if (!implContextSwitch)
			{
				if (outerLevel > 0)
					loadOuterInstance(ctx); //caller must have saved instance context already
			}
			else if (ctx.dynaMem)
			{
				ctx.arch.genLoadUnitContext(ctx.arch.regClss, dest.relOff + ctx.arch.relocBytes);
			}
			forceInline = (dest.marker & Marks.K_FINL) != 0 && (forwardTarget == null || (dest.modifier & Modifier.M_OVERLD) == 0);

			if (forceInline && !ctx.arenaBody && ctx.arch.mayInline() && !dest.inGenOutput)
			{
				dest.genInlineOutput(ctx);
			}
			else
			{
				if (forceInline && ctx.noInlineMthdObj)
				{
					printPos(ctx, "non-inline call of inline-marked method ");
					dest.printNamePar(ctx.out);
					ctx.out.println(" required (remove mark or change compilation mode)");
					ctx.err = true;
					return;
				}

				if (!ctx.dynaMem && (dest.modifier & Modifier.M_ABSTR) == 0 &&
						((dest.modifier & (Modifier.M_STAT | Modifier.M_FIN | Modifier.M_PRIV)) != 0 ||
						(dest.modifier & Modifier.M_OVERLD) == 0 || inheritedByFinalClass()))
					ctx.arch.genCallConst(dest, dest.parSize);
				else if (ctx.imgOut instanceof sjc.output.SharedLibrary)
					LibraryDispatch.call(dest, false, ctx);
				else
					ctx.arch.genCall(dest.relOff, ctx.arch.regClss, dest.parSize);
			}
		}
		else if (ctx.imgOut instanceof sjc.output.SharedLibrary)
			LibraryDispatch.call(dest, false, ctx);
		else
		{ //call via interface-object (only from ExDeRef)
			ctx.arch.genCallIndexed(obj, ctx.rteSIntfMap.instScalarTableSize + dest.relOff * 4, dest.parSize);
		}
		//move result to desired register
		if (reg != 0 && (type = dest.retRegType) != 0)
			ctx.arch.genMoveFromPrimary(reg, type);
		//else: no desired register existing => void method or result not interesting
	}
	
	protected void loadOuterInstance(Context ctx)
	{
		int level = 0, reg;
		Vrbl outer;
		Unit currentUnit = outerAccessStart;
		
		do
		{
			if (ctx.arch.prepareFreeReg(0, 0, 0, StdTypes.T_PTR) != 0)
			{
				printPos(ctx, UNCLEARREGS);
				ctx.out.println();
				ctx.err = true;
				return;
			}
			if (currentUnit == null || (outer = currentUnit.searchVariable(Unit.OUTERVARNAME, ctx)) == null)
			{
				compErr(ctx, "could not find outer variable");
				return;
			}
			reg = ctx.arch.allocReg();
			ctx.arch.genLoadVarVal(reg, ctx.arch.regInst, null, outer.relOff, StdTypes.T_PTR);
			ctx.arch.genLoadInstContext(reg);
			ctx.arch.deallocRestoreReg(reg, 0, 0);
			currentUnit = currentUnit.outerUnit;
		} while (++level < outerLevel);
	}
	
	private boolean packArguments(Unit unitContext, Mthd mthdContext, int resolveFlags, Context ctx)
	{
		FilledParam last = null, values = par;
		Param param = dest.param;
		while (!param.varargs)
		{
			last = values;
			values = values.nextParam;
			param = param.nextParam;
		}

		for (FilledParam item = values; item != null; item = item.nextParam)
			item.expr = new Boxing.Operand(item.expr);

		ExArrayInit init = new ExArrayInit(fileID, line, col);
		init.par = values;
		ExArrayValues array = new ExArrayValues(init, param.type.copy());

		if (!array.resolve(unitContext, mthdContext, resolveFlags, null, ctx))
			return false;

		FilledParam argument = new FilledParam(array, fileID, line, col);

		if (last == null)
			par = argument;
		else
			last.nextParam = argument;

		return true;
	}

	private boolean checkImplicitConverts(Unit unitContext, Mthd mthdContext, Context ctx)
	{ //dest and par are valid at this time
		FilledParam fp = par;
		Param dp = dest.param;
		
		while (fp != null)
		{
			if (dp == null)
			{
				compErr(ctx, "number of filledParam > number of declaredParam");
				return false;
			}

			TypeRef type = Generics.erase(dp.type);
			fp.expr = Boxing.convert(fp.expr, type, unitContext, mthdContext, ctx);

			if (fp.expr == null)
				return false;

			if (dp.type.baseType != TypeRef.T_QID && dp.type.arrDim == 0)
			{ //this is the case which we dont support
				if (dp.type.baseType != fp.expr.baseType)
				{ //if we come to this point, implicit base type conversion was enabled
					if ((fp.expr = ExEnc.getConvertedResolvedExpr(fp.expr, dp.type, unitContext, ctx)) == null)
						return false;
				}
			}
			else
			{
				fp.expr = ExEnc.adapt(fp.expr, type, unitContext, ctx);

				if (fp.expr == null)
					return false;
			}

			fp = fp.nextParam;
			dp = dp.nextParam;
		}
		return true;
	}
}
