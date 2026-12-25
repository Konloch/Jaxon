package sjc.frontend.sjava;

import sjc.compbase.*;
import sjc.frontend.ExVal;
import sjc.output.SharedLibrary;

/**
 * @author Konloch
 * @date 12/20/2026
 */
class LibrarySnapshot
{
	private Context ctx;
	private VrblList aliases;
	private boolean used;

	static boolean safe(StVrbl declaration, Context ctx)
	{
		return last(declaration, ctx) != null;
	}

	static Vrbl slot(StVrbl declaration, Context ctx, boolean hazard)
	{
		if (!(ctx.imgOut instanceof SharedLibrary) || !ctx.runtimeNull || ctx.indirScalars || ctx.arenaBody || !LibraryLifetime.local(declaration))
			return null;

		Expr source = declaration.varList.init;

		if (source instanceof ExDeRef && !(source instanceof ExStrConcat))
		{
			ExDeRef access = (ExDeRef) source;

			if (access.arenaAccess || !hazard && access.borrowOffset != 0 || access.le.baseType != StdTypes.T_DESC || !qualifier(access.le))
				return null;

			source = access.ri;
		}

		if (!(source instanceof ExVar) || !(source.getDestVar() instanceof Vrbl))
			return null;

		ExVar read = (ExVar) source;
		Vrbl slot = (Vrbl) read.dest;

		if (read.outerLevel != 0 || read.constObject || read.constType != 0 || read.arenaAccess || !hazard && read.borrowOffset != 0 || read.isThis ||
				slot.owner == null || slot.owner == ctx.startUnit || slot.location != AccVar.L_CLSSREL || slot.addressTaken ||
				(slot.modifier & (Modifier.M_STAT | Modifier.M_FIN | Modifier.M_VOLAT)) != Modifier.M_STAT ||
				!sameType(slot.type, read, ctx, hazard))
			return null;

		return slot;
	}

	static Stmt last(StVrbl declaration, Context ctx)
	{
		Vrbl slot = slot(declaration, ctx, false);

		if (slot == null)
			return null;

		LibrarySnapshot scan = new LibrarySnapshot();
		scan.ctx = ctx;

		if (!scan.add(declaration.varList, slot))
			return null;

		// A branch keeps the reader active until the entire statement has finished.
		Stmt last = null;
		for (Stmt stmt = declaration.nextStmt; stmt != null; stmt = stmt.nextStmt)
		{
			scan.used = false;

			if (!scan.statement(stmt))
				return null;

			if (scan.used)
				last = stmt;
		}

		return last;
	}

	static boolean sameType(TypeRef source, TypeRef target, Context ctx, boolean hazard)
	{
		return object(source, ctx, hazard) && object(target, ctx, hazard) && source.arrDim == target.arrDim &&
				source.baseType == target.baseType && (source.baseType != StdTypes.T_QID || source.qid.unitDest == target.qid.unitDest);
	}

	private static boolean object(TypeRef type, Context ctx, boolean hazard)
	{
		if (type == null || type.typeSpecial != TypeRef.S_NOSPECIAL || type.param != null || type.arrDim != 0 && !hazard)
			return false;

		if (type.arrDim > 0 && type.baseType >= StdTypes.T_BYTE && type.baseType <= StdTypes.T_BOOL)
			return true;

		return type.baseType == StdTypes.T_QID && type.qid != null && type.qid.unitDest instanceof Clss &&
				(type.qid.unitDest.modifier & (Modifier.M_STRUCT | Modifier.M_INDIR)) == 0 &&
				(type.qid.unitDest.marker & Marks.K_CALLBACK) == 0 && type.getRegType(ctx) == StdTypes.T_PTR;
	}

	// A class qualifier has no runtime receiver expression to evaluate.
	private static boolean qualifier(Expr value)
	{
		if (value.baseType != StdTypes.T_DESC && value.baseType != StdTypes.T_PACK)
			return false;

		if (value instanceof ExVar)
			return value.getDestVar() == null;

		if (!(value instanceof ExDeRef) || value instanceof ExStrConcat)
			return false;

		ExDeRef access = (ExDeRef) value;
		return qualifier(access.le) && qualifier(access.ri);
	}

	private boolean add(Vrbl var, AccVar source)
	{
		if (var.location != AccVar.L_LOCAL || var.relOff == AccVar.INV_RELOFF || var.addressTaken || var.captured ||
				var.captureInvalid || var.finalWrites != 0 || (var.modifier & Modifier.M_VOLAT) != 0 ||
				!sameType(source.type, var.type, ctx, false))
			return false;

		VrblList entry = new VrblList(var);
		entry.next = aliases;
		aliases = entry;
		return true;
	}

	private AccVar alias(Expr value)
	{
		if (!(value instanceof ExVar) || ((ExVar) value).outerLevel != 0 || value.arenaAccess || !object(value, ctx, false))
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
		if (stmt instanceof StExpr)
			return expression(((StExpr) stmt).ex);

		if (stmt instanceof StReturn)
			return expression(((StReturn) stmt).retVal);

		if (stmt instanceof StVrbl)
		{
			StVrbl declaration = (StVrbl) stmt;
			Vrbl var = declaration.varList;
			for (int i = 0; i < declaration.varCount; i++, var = var.nextVrbl)
			{
				AccVar source = alias(var.init);

				if (source != null)
				{
					if (!add(var, source))
						return false;
				}
				else if (!LibraryConstructor.scalar(var.type) || var.addressTaken || var.captured || !expression(var.init))
					return false;
			}

			return true;
		}

		if (stmt instanceof StIf)
		{
			StIf branch = (StIf) stmt;
			return expression(branch.cond) && statements(branch.trStmt) && statements(branch.faStmt);
		}

		if (stmt instanceof StBlock && !(stmt instanceof StTryCaFi))
			return statements(((StBlock) stmt).stmts);

		// A loop or an unknown exit could keep the reader active indefinitely.
		return stmt instanceof StRetMissing;
	}

	private boolean call(ExCall call, AccVar receiver)
	{
		if (call.dest == null || ((call.dest.modifier & Modifier.M_STAT) != 0) != (receiver == null))
			return false;

		AccVar var = receiver;
		for (FilledParam arg = call.par; arg != null; arg = arg.nextParam)
		{
			AccVar source = alias(arg.expr);

			if (source != null)
			{
				if (var != null && var != source)
					return false;

				var = source;
			}
			else if (!LibraryConstructor.scalar(arg.expr) || !expression(arg.expr))
				return false;
		}

		return LibrarySnapshotCall.safe(call, var, ctx);
	}

	private boolean expression(Expr value)
	{
		if (value == null)
			return true;

		if (value instanceof ExCall)
			return call((ExCall) value, null);

		if (value instanceof ExDeRef && !(value instanceof ExStrConcat))
		{
			ExDeRef access = (ExDeRef) value;
			AccVar receiver = alias(access.le);

			if (access.ri instanceof ExCall)
				return (receiver != null || qualifier(access.le)) && call((ExCall) access.ri, receiver);

			if (receiver == null || !(access.ri instanceof ExVar) || !LibraryConstructor.scalar(access))
				return false;

			ExVar field = (ExVar) access.ri;
			return field.outerLevel == 0 && field.dest != null && field.dest.location == AccVar.L_INSTSCL &&
					(field.dest.modifier & Modifier.M_VOLAT) == 0 && LibraryConstructor.scalar(field.dest.type) &&
					field.dest.type.typeSpecial == TypeRef.S_NOSPECIAL;
		}

		if (!LibraryConstructor.scalar(value))
			return false;

		if (value instanceof ExVal)
			return true;

		if (value instanceof ExVar)
		{
			ExVar var = (ExVar) value;
			return var.outerLevel == 0 && var.dest != null && LibraryConstructor.scalar(var.dest.type) &&
					(var.dest.location == AccVar.L_LOCAL || var.dest.location == AccVar.L_PARAM);
		}

		if (value instanceof ExBin)
		{
			ExBin operation = (ExBin) value;

			if (operation instanceof ExChoose)
				return expression(operation.le) && expression(((ExChoose) operation).ce) && expression(operation.ri);

			// Arithmetic traps bypass normal statement cleanup.
			int operator = operation.op & 0xFFFF;

			if (operator == Ops.A_DIV || operator == Ops.A_MOD)
				return false;

			if (operation.op >>> 16 == Ops.S_CMP && (operation.le instanceof ExVal && operation.le.isNullType() && alias(operation.ri) != null ||
					operation.ri instanceof ExVal && operation.ri.isNullType() && alias(operation.le) != null))
				return true;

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
