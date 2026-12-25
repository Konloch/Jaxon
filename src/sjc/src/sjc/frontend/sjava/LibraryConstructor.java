package sjc.frontend.sjava;

import sjc.compbase.*;
import sjc.frontend.ExVal;

/**
 * @author Konloch
 * @date 12/20/2026
 */
class LibraryConstructor
{
	private Context ctx;
	private boolean arena;

	private LibraryConstructor(Context ctx, boolean arena)
	{
		this.ctx = ctx;
		this.arena = arena;
	}

	static boolean scalar(TypeRef type)
	{
		return type != null && type.arrDim == 0 && type.baseType >= StdTypes.T_BYTE && type.baseType <= StdTypes.T_BOOL;
	}

	// Only inspect resolved bodies. A constructor may be declared after its caller.
	static boolean safe(ExNew allocation, Context ctx)
	{
		if (allocation.asArray || allocation.dest == null)
			return false;

		for (FilledParam arg = allocation.par; arg != null; arg = arg.nextParam)
			if (!scalar(arg.expr))
				return false;

		return new LibraryConstructor(ctx, false).constructor(allocation.dest);
	}

	// LibraryArena has already checked that the caller owns every reference argument.
	static boolean safeArena(ExNew allocation, Context ctx)
	{
		return allocation.dest != null && new LibraryConstructor(ctx, true).constructor(allocation.dest);
	}

	private boolean type(TypeRef value)
	{
		return scalar(value) || arena && value != null && (value.isNullType() || value.arrDim == 1 ||
				value.arrDim == 0 && value.baseType == StdTypes.T_QID && value.qid != null && !LibraryArena.arena(value.qid.unitDest, ctx));
	}

	private boolean constructor(Mthd method)
	{
		Unit owner = method.owner;

		if (!(owner instanceof Clss) || ((Clss) owner).anonymous || ((Clss) owner).explicitOuter ||
				owner.outerUnit != null && (owner.modifier & Modifier.M_STAT) == 0 ||
				(method.modifier & (Modifier.M_EXINIT | Modifier.M_NAT)) != 0)
			return false;

		if (method == owner.initDyna)
			return owner.instInitVars == null;

		if (!(method instanceof JMthd) || !method.isConstructor)
			return false;

		for (Param param = method.param; param != null; param = param.nextParam)
			if (!type(param.type) || arena && (param.captured || param.varargs))
				return false;

		StBlock block = ((JMthd) method).block;

		if (block == null || !(block.stmts instanceof StExpr) || !(((StExpr) block.stmts).ex instanceof ExCall))
			return false;

		ExCall call = (ExCall) ((StExpr) block.stmts).ex;

		if (!call.isSuperThisCall(ctx) || !arguments(call.par, arena))
			return false;

		if (call.dest != null)
		{
			if (!constructor(call.dest))
				return false;
		}
		else if (owner != ctx.langRoot)
			return false;

		// A this(...) delegate runs the initializers once in its target constructor.
		if (call.id.equals(SJava.KEY_SUPER))
		{
			for (VrblList init = owner.instInitVars; init != null; init = init.next)
			{
				if (init instanceof JUnit.InstanceBlock)
				{
					if (!statements(((JUnit.InstanceBlock) init).block.stmts))
						return false;
				}
				else if (!type(init.vrbl.type) || !expression(init.vrbl.init))
					return false;
			}
		}

		return statements(block.stmts.nextStmt);
	}

	private boolean statements(Stmt first)
	{
		for (Stmt stmt = first; stmt != null; stmt = stmt.nextStmt)
			if (!statement(stmt))
				return false;

		return true;
	}

	private boolean statement(Stmt stmt)
	{
		if (stmt instanceof StExpr)
			return expression(((StExpr) stmt).ex);

		if (stmt instanceof StVrbl)
		{
			StVrbl declaration = (StVrbl) stmt;
			Vrbl var = declaration.varList;
			for (int i = 0; i < declaration.varCount; i++, var = var.nextVrbl)
				if (!type(var.type) || arena && (var.captured || var.addressTaken) || var.init != null && !expression(var.init))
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

		if (stmt instanceof StWhile)
		{
			StWhile loop = (StWhile) stmt;
			return expression(loop.cond) && statements(loop.loStmt);
		}

		if (stmt instanceof StFor)
		{
			StFor loop = (StFor) stmt;
			return statements(loop.init) && (loop.cond == null || expression(loop.cond)) &&
					statements(loop.lupd) && statements(loop.loStmt);
		}

		if (stmt instanceof StReturn)
			return ((StReturn) stmt).retVal == null;

		return stmt instanceof StRetMissing || stmt instanceof StEmpty || stmt instanceof StEndLoop;
	}

	private boolean arguments(FilledParam first, boolean references)
	{
		for (FilledParam arg = first; arg != null; arg = arg.nextParam)
			if (!references && !scalar(arg.expr) || !expression(arg.expr))
				return false;

		return true;
	}

	// Only a checked constructor or receiver may consume an arena reference.
	// Ordinary heap lifetime analysis still requires scalar arguments and fields.
	private boolean expression(Expr value)
	{
		if (value instanceof ExCall)
		{
			ExCall call = (ExCall) value;

			if (call.dest == null || call.magicType != 0)
				return false;

			if ((call.dest.modifier & Modifier.M_STAT) != 0)
				return (scalar(call) || call.baseType == StdTypes.T_VOID) && arguments(call.par, false);

			return arena && call.outerLevel == 0 && call.forwardTarget == null && arguments(call.par, true) && LibraryArena.method(call.dest, ctx);
		}

		if (!type(value) && !(arena && value instanceof ExDeRef && value.baseType == StdTypes.T_VOID))
			return false;

		if (value instanceof ExVal)
			return scalar(value) || value.isNullType();

		if (value instanceof ExVar)
		{
			ExVar var = (ExVar) value;

			if (var.isThis)
				return arena && var.outerLevel == 0;

			if (var.dest == null || arena && var.outerLevel != 0)
				return false;

			return scalar(var.dest.type) || arena && !var.dest.captured && (var.dest.location == AccVar.L_PARAM ||
					var.dest.location == AccVar.L_LOCAL || var.dest.location == AccVar.L_INSTREL);
		}

		if (value instanceof ExDeArray)
		{
			ExDeArray access = (ExDeArray) value;
			return arena && expression(access.le) && expression(access.ind);
		}

		if (value instanceof ExDeRef && !(value instanceof ExStrConcat))
		{
			ExDeRef access = (ExDeRef) value;

			if (access.le instanceof ExVar && ((ExVar) access.le).outerLevel == 0 &&
					(((ExVar) access.le).isThis || access.le.baseType == StdTypes.T_DESC || arena && ((ExVar) access.le).id.equals(SJava.KEY_SUPER)))
				return expression(access.ri);

			return arena && expression(access.le) && expression(access.ri);
		}

		if (value instanceof ExBin)
		{
			ExBin operation = (ExBin) value;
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
