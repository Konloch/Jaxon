package sjc.frontend.sjava;

import sjc.compbase.*;
import sjc.frontend.ExVal;

/**
 * @author Konloch
 * @date 12/20/2026
 */
class LibraryFactory
{
	private static class Origin
	{
		Param param;
		Origin next;
	}

	private Origin origins;
	private boolean allocated;
	private int remaining = 64;
	boolean external;

	private static JMthd method(Expr value)
	{
		if (!(value instanceof ExCall))
			return null;

		ExCall call = (ExCall) value;

		if (call.magicType != 0 || call.forwardTarget != null || !(call.dest instanceof JMthd) || call.dest.redirect != null ||
				(call.dest.modifier & (Modifier.M_STAT | Modifier.M_NAT | Modifier.M_ABSTR)) != Modifier.M_STAT)
			return null;

		JMthd method = (JMthd) call.dest;

		if (method.block == null || method.block instanceof StTryCaFi || method.bridgeTarget != null || method.typeParams != null ||
				method.linkSymbol != null || method.importModule != null || method.nativeAddress != null)
			return null;

		return method;
	}

	static boolean fresh(Expr value, Context ctx)
	{
		JMthd method = method(value);

		if (method == null || value.arrDim != 0 || value.baseType != StdTypes.T_QID || value.isIntfType())
			return false;

		for (Param param = method.param; param != null; param = param.nextParam)
			if (param.captured || !LibraryConstructor.scalar(param.type))
				return false;

		return returns(method.block.stmts, ctx);
	}

	boolean returns(Param param)
	{
		for (Origin origin = origins; origin != null; origin = origin.next)
			if (origin.param == param)
				return true;

		return false;
	}

	// Only a mixture of new and pre-existing results needs a release guard.
	static LibraryFactory summary(Expr value, Context ctx)
	{
		LibraryFactory result = new LibraryFactory();

		if (!result.inspect(value, ctx, 0) || !result.allocated || result.origins == null && !result.external)
			return null;

		return result;
	}

	private static boolean reference(TypeRef type)
	{
		if (type.param != null)
			return false;

		if (type.arrDim != 0)
			return type.arrDim == 1 && type.baseType >= StdTypes.T_BYTE && type.baseType <= StdTypes.T_BOOL;

		return type.baseType == StdTypes.T_QID && type.qid != null && !type.isIntfType() && !type.isStructType();
	}

	private boolean inspect(Expr value, Context ctx, int depth)
	{
		JMthd method = method(value);

		if (method == null || depth >= 16 || remaining == 0 || method.isConstructor || (method.modifier & Modifier.M_SYNC) != 0 ||
				(method.marker & (Marks.K_EXPORT | Marks.K_CALLBACK | Marks.K_INTR | Marks.K_NTCB)) != 0 ||
				(method.owner.marker & Marks.K_CALLBACK) != 0 || !reference(value))
			return false;

		remaining--;
		FilledParam arg = ((ExCall) value).par;
		for (Param param = method.param; param != null; param = param.nextParam)
		{
			if (arg == null || param.captured || param.captureInvalid || param.addressTaken || param.varargs || param.location != AccVar.L_PARAM ||
					!LibraryConstructor.scalar(param.type) && !reference(param.type) || !simple(arg.expr))
				return false;

			arg = arg.nextParam;
		}

		if (arg != null || !paths(method.block.stmts, ctx, depth))
			return false;

		arg = ((ExCall) value).par;
		for (Param param = method.param; param != null; param = param.nextParam, arg = arg.nextParam)
			if (returns(param) && (!(arg.expr instanceof ExVar) || arg.expr.getDestVar().location == AccVar.L_CLSSREL))
				external = true;

		return true;
	}

	private static boolean simple(Expr value)
	{
		if (value instanceof ExVal)
			return LibraryConstructor.scalar(value) || value.isNullType();

		if (value instanceof ExVar)
		{
			AccVar var = value.getDestVar();
			return var != null && (var.location == AccVar.L_LOCAL || var.location == AccVar.L_PARAM ||
					var.location == AccVar.L_CLSSREL || var.location == AccVar.L_CLSSSCL);
		}

		if (value instanceof ExDeRef && !(value instanceof ExStrConcat))
		{
			ExDeRef access = (ExDeRef) value;
			return access.ri instanceof ExVar && (access.le.baseType == StdTypes.T_DESC || simple(access.le));
		}

		if (value instanceof ExChoose)
		{
			ExChoose branch = (ExChoose) value;
			return simple(branch.le) && simple(branch.ce) && simple(branch.ri);
		}

		if (value instanceof ExBin)
		{
			ExBin operation = (ExBin) value;
			int type = operation.op >>> 16;
			return (type == Ops.S_CMP || type == Ops.S_LOG || type == Ops.S_ARI || type == Ops.S_BSH) &&
					simple(operation.le) && simple(operation.ri);
		}

		return false;
	}

	private boolean paths(Stmt stmt, Context ctx, int depth)
	{
		if (stmt instanceof StBlock && !(stmt instanceof StTryCaFi))
			return paths(((StBlock) stmt).stmts, ctx, depth);

		if (stmt instanceof StReturn)
			return result(((StReturn) stmt).retVal, ctx, depth);

		if (!(stmt instanceof StIf))
			return false;

		StIf branch = (StIf) stmt;
		return simple(branch.cond) && paths(branch.trStmt, ctx, depth) &&
				paths(branch.faStmt == null ? stmt.nextStmt : branch.faStmt, ctx, depth);
	}

	private boolean result(Expr value, Context ctx, int depth)
	{
		if (value instanceof ExChoose)
		{
			ExChoose branch = (ExChoose) value;
			return simple(branch.le) && result(branch.ce, ctx, depth) && result(branch.ri, ctx, depth);
		}

		if (value instanceof ExCall)
		{
			ExCall call = (ExCall) value;
			LibraryFactory child = new LibraryFactory();
			child.remaining = remaining;

			if (!child.inspect(call, ctx, depth + 1))
				return false;

			remaining = child.remaining;
			allocated |= child.allocated;
			external |= child.external;

			// Map the callee's returned parameters back to the caller's arguments.
			FilledParam arg = call.par;
			for (Param param = call.dest.param; param != null; param = param.nextParam, arg = arg.nextParam)
				if (child.returns(param) && !result(arg.expr, ctx, depth))
					return false;

			return true;
		}

		if (value instanceof ExVar && value.getDestVar() instanceof Param)
		{
			Param param = (Param) value.getDestVar();

			if (!returns(param))
			{
				Origin origin = new Origin();
				origin.param = param;
				origin.next = origins;
				origins = origin;
			}

			return true;
		}

		if (simple(value) && (value instanceof ExDeRef || value instanceof ExVar || value.isNullType()))
		{
			external = true;
			return true;
		}

		if (!(value instanceof ExNew) || value instanceof ExArrayValues)
			return false;

		ExNew object = (ExNew) value;
		for (FilledParam arg = object.par; arg != null; arg = arg.nextParam)
			if (!simple(arg.expr))
				return false;

		if (object.asArray)
		{
			if (object.canBeDoneAtCompileTime || object.stackOffset != 0 || object.regionRoot != null ||
					object.obj.arrDim != 1 || !reference(object.obj))
				return false;
		}
		else if (!allocation(value, ctx))
			return false;

		allocated = true;
		return true;
	}

	private static boolean allocation(Expr value, Context ctx)
	{
		if (!(value instanceof ExNew))
			return false;

		ExNew object = (ExNew) value;

		if (object.asArray || object.stackOffset != 0 || object.regionRoot != null || object.canBeDoneAtCompileTime || object.dest == null)
			return false;

		Unit owner = object.dest.owner;
		return owner.instRelocTableEntries == ctx.langRoot.instRelocTableEntries && LibraryConstructor.safe(object, ctx);
	}

	// A branch may return early only if every other path also produces a fresh object.
	private static boolean returns(Stmt stmt, Context ctx)
	{
		while (stmt instanceof StIf)
		{
			StIf branch = (StIf) stmt;

			if (!returns(branch.trStmt, ctx))
				return false;

			if (branch.faStmt != null)
				return returns(branch.faStmt, ctx);

			stmt = stmt.nextStmt;
		}

		if (stmt instanceof StBlock && !(stmt instanceof StTryCaFi))
			return returns(((StBlock) stmt).stmts, ctx);

		Vrbl var = null;

		if (stmt instanceof StVrbl)
		{
			StVrbl declaration = (StVrbl) stmt;
			var = declaration.varList;

			if (declaration.varCount != 1 || var.addressTaken || var.captured || var.location != AccVar.L_LOCAL ||
					var.relOff == AccVar.INV_RELOFF || !allocation(var.init, ctx))
				return false;

			stmt = stmt.nextStmt;
			while (stmt != null && !(stmt instanceof StReturn))
			{
				if (!LibraryLifetime.safeStatement(stmt, var, ctx, true))
					return false;

				stmt = stmt.nextStmt;
			}
		}

		if (!(stmt instanceof StReturn))
			return false;

		Expr result = ((StReturn) stmt).retVal;
		return var == null ? allocation(result, ctx) : result instanceof ExVar && result.getDestVar() == var;
	}
}
