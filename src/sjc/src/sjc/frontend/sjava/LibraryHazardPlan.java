package sjc.frontend.sjava;

import sjc.compbase.*;
import sjc.frontend.ExVal;

/**
 * @author Konloch
 * @date 12/20/2026
 */
class LibraryHazardPlan
{
	private Context ctx;
	private VrblList aliases;
	private boolean used;

	static Stmt last(StVrbl declaration, Context ctx)
	{
		// Capture reads the slot address directly, bypassing the ordinary loop pin cache.
		Vrbl slot = LibrarySnapshot.slot(declaration, ctx, true);

		if (slot == null || slot.init != null && slot.init.isCompInitConstObject(ctx))
			return null;

		LibraryHazardPlan plan = new LibraryHazardPlan();
		plan.ctx = ctx;

		if (!plan.add(declaration.varList, slot))
			return null;

		Stmt last = null;
		for (Stmt stmt = declaration.nextStmt; stmt != null; stmt = stmt.nextStmt)
		{
			plan.used = false;

			if (!plan.statement(stmt))
				return null;

			if (plan.used)
				last = stmt;
		}

		return last;
	}

	private boolean add(Vrbl var, AccVar source)
	{
		if (var.location != AccVar.L_LOCAL || var.relOff == AccVar.INV_RELOFF || var.addressTaken || var.captured ||
				var.captureInvalid || var.finalWrites != 0 || (var.modifier & Modifier.M_VOLAT) != 0 ||
				!LibrarySnapshot.sameType(source.type, var.type, ctx, true))
			return false;

		VrblList entry = new VrblList(var);
		entry.next = aliases;
		aliases = entry;
		return true;
	}

	private AccVar alias(Expr value)
	{
		if (!(value instanceof ExVar))
			return null;

		AccVar var = value.getDestVar();
		for (VrblList entry = aliases; entry != null; entry = entry.next)
		{
			if (entry.vrbl == var)
			{
				used = true;
				return var;
			}
		}

		return null;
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
		if (stmt instanceof StVrbl)
		{
			StVrbl declaration = (StVrbl) stmt;
			Vrbl item = declaration.varList;
			for (int i = 0; i < declaration.varCount; i++, item = item.nextVrbl)
			{
				AccVar source = alias(item.init);

				if (source != null ? !add(item, source) : !expression(item.init))
					return false;
			}

			return true;
		}

		if (stmt instanceof StExpr)
		{
			Expr value = ((StExpr) stmt).ex;

			if (value.effectType == StExpr.EF_STOP)
				return false;

			// Only a standalone store can publish the reference without also forwarding its result.
			if (value instanceof ExBin && !(value instanceof ExChoose))
			{
				ExBin assignment = (ExBin) value;

				if (assignment.op >>> 16 == Ops.S_ASN && alias(assignment.ri) != null)
					return tracked(assignment.le, ctx) && expression(assignment.le);
			}

			return expression(value);
		}

		if (stmt instanceof StReturn)
			return expression(((StReturn) stmt).retVal);

		if (stmt instanceof StIf)
		{
			StIf branch = (StIf) stmt;
			return expression(branch.cond) && statements(branch.trStmt) && statements(branch.faStmt);
		}

		if (stmt instanceof StSwitch)
		{
			StSwitch selection = (StSwitch) stmt;
			return expression(selection.cond) && statements(selection.stmts);
		}

		if (stmt instanceof StFor)
		{
			StFor loop = (StFor) stmt;
			return statements(loop.init) && expression(loop.cond) && statements(loop.loStmt) && statements(loop.lupd);
		}

		if (stmt instanceof StWhile)
		{
			StWhile loop = (StWhile) stmt;
			return expression(loop.cond) && statements(loop.loStmt);
		}

		if (stmt instanceof StBlock && !(stmt instanceof StTryCaFi))
			return statements(((StBlock) stmt).stmts);

		if (stmt instanceof StEndLoop)
			return ((StEndLoop) stmt).labelToEnd == null;

		return stmt instanceof StRetMissing || StEmpty.empty(stmt);
	}

	static boolean tracked(Expr target, Context ctx)
	{
		if (target.arenaAccess || target.typeSpecial != TypeRef.S_NOSPECIAL || target.getRegType(ctx) != StdTypes.T_PTR)
			return false;

		if (target instanceof ExDeArray)
		{
			Expr array = ((ExDeArray) target).le;
			return !array.arenaAccess && array.typeSpecial == TypeRef.S_NOSPECIAL;
		}

		if (target instanceof ExDeRef)
			target = ((ExDeRef) target).ri;

		AccVar field = target.getDestVar();
		return target instanceof ExVar && !target.arenaAccess && field != null && field.owner != ctx.startUnit &&
				(field.location == AccVar.L_CLSSREL || field.location == AccVar.L_INSTREL);
	}

	private boolean arguments(ExAbsCall call)
	{
		for (FilledParam arg = call.par; arg != null; arg = arg.nextParam)
		{
			AccVar var = alias(arg.expr);

			if (var != null)
			{
				if (!(call instanceof ExCall) || !LibraryBorrow.safe((ExCall) call, var, ctx, null))
					return false;
			}
			else if (!expression(arg.expr))
				return false;
		}

		return true;
	}

	private boolean expression(Expr value)
	{
		if (value == null || value instanceof ExVal)
			return true;

		if (value instanceof ExVar)
			return alias(value) == null;

		if (value instanceof ExCall)
		{
			ExCall call = (ExCall) value;
			return call.magicType == 0 && call.dest != null && call.dest.throwsList == null && arguments(call);
		}

		if (value instanceof ExNew && !(value instanceof ExArrayValues))
			return arguments((ExNew) value);

		if (value instanceof ExDeArray)
		{
			ExDeArray access = (ExDeArray) value;

			if (access.arenaAccess || access.le.typeSpecial != TypeRef.S_NOSPECIAL)
				return false;

			return (alias(access.le) != null || expression(access.le)) && expression(access.ind);
		}

		if (value instanceof ExDeRef && !(value instanceof ExStrConcat))
		{
			ExDeRef access = (ExDeRef) value;
			AccVar receiver = alias(access.le);

			if (receiver == null)
				return expression(access.le) && expression(access.ri);

			if (access.ri instanceof ExCall)
			{
				ExCall call = (ExCall) access.ri;
				return LibrarySnapshotCall.safe(call, receiver, ctx) && arguments(call);
			}

			return access.ri instanceof ExVar && LibraryConstructor.scalar(access.ri);
		}

		if (value instanceof ExBin)
		{
			ExBin operation = (ExBin) value;

			if (operation instanceof ExChoose)
				return expression(operation.le) && expression(((ExChoose) operation).ce) && expression(operation.ri);

			if (operation.op >>> 16 == Ops.S_CMP)
				return (alias(operation.le) != null || expression(operation.le)) && (alias(operation.ri) != null || expression(operation.ri));

			return expression(operation.le) && expression(operation.ri);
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
