/*
 * Copyright (C) 2026 Konloch
 *
 * This file is part of the Jaxon project.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package sjc.frontend.sjava;

import sjc.compbase.*;
import sjc.frontend.ExVal;

/**
 * @author Konloch
 * @date 12/20/2026
 */
class LibraryRegionHelper
{
	private final Mthd[] methods = new Mthd[32];
	private int count;
	private Context ctx;

	// The caller proves that all reference arguments belong to the same unpublished graph.
	static boolean safe(ExCall call, Context ctx)
	{
		LibraryRegionHelper proof = new LibraryRegionHelper();
		proof.ctx = ctx;

		if (!proof.call(call))
			return false;

		// Visit each body once, including mutually recursive helpers.
		for (int i = 0; i < proof.count; i++)
		{
			StBlock block = ((JMthd) proof.methods[i]).block;

			if (block == null || block instanceof StTryCaFi || !proof.statements(block.stmts))
				return false;
		}

		for (int i = 0; i < proof.count; i++)
			((JMthd) proof.methods[i]).regionChecked = true;

		return true;
	}

	private boolean node(TypeRef type)
	{
		return node(type, ctx);
	}

	static boolean node(TypeRef type, Context ctx)
	{
		if (type == null || type.arrDim != 0 || type.baseType != StdTypes.T_QID || type.param != null ||
				type.args != null || type.qid == null || type.typeSpecial != TypeRef.S_NOSPECIAL)
			return false;

		Unit owner = type.qid.unitDest;
		return owner instanceof Clss && owner.extsID != null && owner.extsID.unitDest == ctx.langRoot &&
				owner.typeParams == null && (owner.modifier & Modifier.M_STRUCT) == 0 && (owner.marker & Marks.K_CALLBACK) == 0 &&
				!((Clss) owner).anonymous && !((Clss) owner).explicitOuter && !LibraryArena.arena(owner, ctx) &&
				(owner.outerUnit == null || (owner.modifier & Modifier.M_STAT) != 0);
	}

	private boolean call(ExCall call)
	{
		Mthd method = call.dest;

		if (call.magicType != 0 || call.forwardTarget != null || !(method instanceof JMthd) || method.redirect != null ||
				method.bridgeTarget != null || method.typeParams != null || method.isConstructor || method.linkSymbol != null ||
				method.importModule != null || method.nativeAddress != null || method.retType == null ||
				(method.modifier & (Modifier.M_STAT | Modifier.M_NAT | Modifier.M_ABSTR | Modifier.M_SYNC)) != Modifier.M_STAT ||
				(method.marker & (Marks.K_EXPORT | Marks.K_CALLBACK | Marks.K_INTR | Marks.K_NTCB)) != 0 ||
				(method.owner.marker & Marks.K_CALLBACK) != 0 ||
				method.retType.baseType != StdTypes.T_VOID && !LibraryConstructor.scalar(method.retType))
			return false;

		boolean borrowed = false;
		Param param = method.param;
		for (FilledParam arg = call.par; arg != null; arg = arg.nextParam)
		{
			if (param == null || param.varargs || param.addressTaken || param.captured || param.location != AccVar.L_PARAM)
				return false;

			if (LibraryConstructor.scalar(param.type))
			{
				if (!scalar(arg.expr))
					return false;
			}
			else
			{
				if (!node(param.type) || !reference(arg.expr))
					return false;

				borrowed = true;
			}

			param = param.nextParam;
		}

		if (param != null || !borrowed)
			return false;

		for (int i = 0; i < count; i++)
			if (methods[i] == method)
				return true;

		if (count == methods.length)
			return false;

		methods[count++] = method;
		return true;
	}

	// No reads or writes through a static field or an implicit receiver.
	private boolean variable(Expr value, int location)
	{
		if (value instanceof ExVar)
		{
			AccVar var = value.getDestVar();
			return var != null && ((ExVar) value).outerLevel == 0 && (var.location == AccVar.L_PARAM || var.location == AccVar.L_LOCAL);
		}

		if (!(value instanceof ExDeRef) || value instanceof ExStrConcat)
			return false;

		ExDeRef access = (ExDeRef) value;

		if (!(access.ri instanceof ExVar) || ((ExVar) access.ri).outerLevel != 0 || !reference(access.le))
			return false;

		AccVar field = access.ri.getDestVar();
		return field != null && field.location == location && (field.modifier & Modifier.M_VOLAT) == 0 &&
				access.le.qid != null && field.owner == access.le.qid.unitDest;
	}

	private boolean reference(Expr value)
	{
		if (value instanceof ExVal && value.isNullType())
			return true;

		return node(value) && variable(value, AccVar.L_INSTREL);
	}

	private boolean scalar(Expr value)
	{
		if (!LibraryConstructor.scalar(value))
			return false;

		if (value instanceof ExVal)
			return true;

		if (value instanceof ExCall)
			return call((ExCall) value);

		if (value instanceof ExBin && !(value instanceof ExChoose))
		{
			ExBin binary = (ExBin) value;

			if (binary.op >>> 16 == Ops.S_CMP && reference(binary.le) && reference(binary.ri))
				return true;

			return scalar(binary.le) && scalar(binary.ri);
		}

		if (value instanceof ExEnc)
			return scalar(((ExEnc) value).ex);

		if (value instanceof ExPrePst)
			return scalar(((ExPrePst) value).ex);

		if (value instanceof ExUna)
			return scalar(((ExUna) value).ex);

		return variable(value, AccVar.L_INSTSCL);
	}

	private boolean expression(Expr value)
	{
		if (value instanceof ExCall)
			return call((ExCall) value);

		if (value instanceof ExBin && !(value instanceof ExChoose))
		{
			ExBin assignment = (ExBin) value;

			if (assignment.op >>> 16 == Ops.S_ASN && node(assignment.le))
				return variable(assignment.le, AccVar.L_INSTREL) && reference(assignment.ri);
		}

		return scalar(value);
	}

	private boolean statement(Stmt stmt)
	{
		if (stmt instanceof StRetMissing)
			return true;

		if (stmt instanceof StReturn)
		{
			Expr value = ((StReturn) stmt).retVal;
			return value == null || scalar(value);
		}

		if (stmt instanceof StExpr)
			return expression(((StExpr) stmt).ex);

		if (stmt instanceof StVrbl)
		{
			StVrbl declaration = (StVrbl) stmt;
			Vrbl var = declaration.varList;
			for (int i = 0; i < declaration.varCount; i++, var = var.nextVrbl)
			{
				if (var.location != AccVar.L_LOCAL || var.addressTaken || var.captured)
					return false;

				if (LibraryConstructor.scalar(var.type))
				{
					if (var.init != null && !scalar(var.init))
						return false;
				}
				else if (!node(var.type) || !reference(var.init))
					return false;
			}

			return true;
		}

		if (stmt instanceof StIf)
		{
			StIf branch = (StIf) stmt;
			return scalar(branch.cond) && statements(branch.trStmt) && statements(branch.faStmt);
		}

		if (stmt instanceof StBlock && !(stmt instanceof StTryCaFi))
			return statements(((StBlock) stmt).stmts);

		if (stmt instanceof StFor)
		{
			StFor loop = (StFor) stmt;
			return statements(loop.init) && scalar(loop.cond) && statements(loop.lupd) && statements(loop.loStmt);
		}

		if (stmt instanceof StWhile)
		{
			StWhile loop = (StWhile) stmt;
			return scalar(loop.cond) && statements(loop.loStmt);
		}

		return false;
	}

	private boolean statements(Stmt first)
	{
		for (Stmt stmt = first; stmt != null; stmt = stmt.nextStmt)
			if (!statement(stmt))
				return false;

		return true;
	}
}
