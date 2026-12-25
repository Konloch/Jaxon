package sjc.frontend.sjava;

import sjc.compbase.*;
import sjc.frontend.ExVal;
import sjc.output.SharedLibrary;

/**
 * @author Konloch
 * @date 12/20/2026
 */
class LibrarySnapshotCall
{
	// The caller checks scalar arguments and identifies the receiver or borrowed local.
	static boolean safe(ExCall call, AccVar var, Context ctx)
	{
		Mthd method = call.dest;

		if (!(method instanceof JMthd) || call.magicType != 0 || call.outerLevel != 0 || call.forwardTarget != null ||
				method.redirect != null || method.bridgeTarget != null || method.typeParams != null || method.isConstructor ||
				method.linkSymbol != null || method.importModule != null || method.nativeAddress != null ||
				(method.modifier & (Modifier.M_NAT | Modifier.M_ABSTR | Modifier.M_SYNC)) != 0 ||
				(method.modifier & Modifier.M_STAT) != 0 && method.owner.initGuard != null ||
				(method.marker & (Marks.K_EXPORT | Marks.K_CALLBACK | Marks.K_INTR | Marks.K_NTCB)) != 0 ||
				(method.owner.marker & Marks.K_CALLBACK) != 0 || !(method.owner instanceof Clss) ||
				!LibraryConstructor.scalar(call) && call.baseType != StdTypes.T_VOID)
			return false;

		if ((method.modifier & Modifier.M_STAT) == 0)
		{
			if (var == null || var.type.arrDim != 0 || var.type.baseType != StdTypes.T_QID || var.type.qid == null)
				return false;

			// Only inspect a single body when no concrete receiver can select another one.
			if ((method.modifier & (Modifier.M_PRIV | Modifier.M_FIN)) == 0 && (method.owner.modifier & Modifier.M_FIN) == 0)
				for (UnitList entry = ((SharedLibrary) ctx.imgOut).units; entry != null; entry = entry.next)
					if (var.type.qid.unitDest.isParent(entry.unit, ctx) && LibraryDispatch.override(entry.unit, method, ctx) != null)
						return false;
		}

		Param param = method.param;
		for (FilledParam arg = call.par; arg != null; arg = arg.nextParam)
		{
			if (param == null || param.varargs || param.captured || param.location != AccVar.L_PARAM)
				return false;

			if (!LibraryConstructor.scalar(param.type) && (var == null || !LibraryLifetime.reference(arg.expr, var) ||
					param.type.arrDim != 0 || param.type.baseType != StdTypes.T_QID))
				return false;

			param = param.nextParam;
		}

		StBlock block = ((JMthd) method).block;
		return param == null && block != null && !(block instanceof StTryCaFi) && statements(block.stmts);
	}

	private static boolean statements(Stmt first)
	{
		for (Stmt stmt = first; stmt != null; stmt = stmt.nextStmt)
			if (!statement(stmt))
				return false;

		return true;
	}

	private static boolean statement(Stmt stmt)
	{
		if (stmt instanceof StExpr)
			return expression(((StExpr) stmt).ex);

		if (stmt instanceof StReturn)
			return expression(((StReturn) stmt).retVal);

		if (stmt instanceof StVrbl)
		{
			StVrbl declaration = (StVrbl) stmt;
			Vrbl var = declaration.varList;
			for (int i = 0; i < declaration.varCount; i++, var = var.nextVrbl)
				if (!LibraryConstructor.scalar(var.type) || var.addressTaken || var.captured || !expression(var.init))
					return false;

			return true;
		}

		if (stmt instanceof StBlock && !(stmt instanceof StTryCaFi))
			return statements(((StBlock) stmt).stmts);

		if (stmt instanceof StIf)
		{
			StIf branch = (StIf) stmt;
			return expression(branch.cond) && statements(branch.trStmt) && statements(branch.faStmt);
		}

		return stmt instanceof StRetMissing || stmt instanceof StEmpty;
	}

	private static boolean receiver(Expr value)
	{
		if (!(value instanceof ExVar) || value.arrDim != 0 || value.baseType != StdTypes.T_QID)
			return false;

		ExVar var = (ExVar) value;
		return var.outerLevel == 0 && (var.isThis || var.dest != null && var.dest.location == AccVar.L_PARAM);
	}

	private static boolean expression(Expr value)
	{
		if (value == null)
			return true;

		if (!LibraryConstructor.scalar(value))
			return false;

		if (value instanceof ExVal)
			return true;

		if (value instanceof ExVar)
		{
			ExVar var = (ExVar) value;
			return var.outerLevel == 0 && var.dest != null && (var.dest.modifier & Modifier.M_VOLAT) == 0 && LibraryConstructor.scalar(var.dest.type) &&
					(var.dest.location == AccVar.L_LOCAL || var.dest.location == AccVar.L_PARAM || var.dest.location == AccVar.L_INSTSCL);
		}

		if (value instanceof ExDeRef && !(value instanceof ExStrConcat))
		{
			ExDeRef access = (ExDeRef) value;
			return receiver(access.le) && access.ri instanceof ExVar && expression(access.ri);
		}

		if (value instanceof ExBin)
		{
			ExBin operation = (ExBin) value;
			int operator = operation.op & 0xFFFF;

			if (operator == Ops.A_DIV || operator == Ops.A_MOD)
				return false;

			if (operation.op >>> 16 == Ops.S_CMP && (receiver(operation.le) && operation.ri instanceof ExVal && operation.ri.isNullType() ||
					receiver(operation.ri) && operation.le instanceof ExVal && operation.le.isNullType()))
				return true;

			return expression(operation.le) && expression(operation.ri) &&
					(!(operation instanceof ExChoose) || expression(((ExChoose) operation).ce));
		}

		if (value instanceof ExPrePst)
			return expression(((ExPrePst) value).ex);

		if (value instanceof ExUna)
			return expression(((ExUna) value).ex);

		if (value instanceof ExEnc)
			return expression(((ExEnc) value).ex);

		return false;
	}
}
