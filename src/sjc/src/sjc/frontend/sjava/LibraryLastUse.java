package sjc.frontend.sjava;

import sjc.compbase.*;
import sjc.frontend.ExVal;

/**
 * @author Konloch
 * @date 12/20/2026
 */
class LibraryLastUse
{
	private VrblList aliases;
	private boolean shared;
	boolean used, unknown;

	protected LibraryLastUse()
	{
	}

	static boolean overwritten(StLoop loop, StBlock body, Vrbl target)
	{
		if (!(body.stmts instanceof StExpr) || !(((StExpr) body.stmts).ex instanceof ExBin))
			return false;

		ExBin store = (ExBin) ((StExpr) body.stmts).ex;

		if (store.op >>> 16 != Ops.S_ASN || !LibraryLifetime.reference(store.referenceTarget(), target))
			return false;

		LibraryLastUse scan = new LibraryLastUse();
		scan.aliases = new VrblList(target);
		scan.shared = true;
		scan.expression(store.ri);

		// An update or condition may have copied the old value into an alias
		// after the preceding iteration saved its roots.
		if (loop instanceof StFor)
		{
			StFor iteration = (StFor) loop;
			scan.expression(iteration.cond);
			scan.block(iteration.lupd);
		}
		else if (loop instanceof StWhile)
			scan.expression(((StWhile) loop).cond);
		else
			return false;

		return !scan.unknown && !scan.used;
	}

	static boolean unused(Stmt first, VrblList roots)
	{
		LibraryLastUse scan = new LibraryLastUse();
		scan.aliases = roots;
		scan.shared = true;
		scan.block(first);
		return !scan.unknown && !scan.used;
	}

	LibraryLastUse(StVrbl declaration)
	{
		aliases = new VrblList(declaration.varList);
	}

	// LibraryLifetime already proved that every alias stays in this block.
	static Stmt last(StVrbl declaration, Context ctx)
	{
		return last(declaration, ctx, false);
	}

	static Stmt last(StVrbl declaration, Context ctx, boolean shared)
	{
		LibraryLastUse scan = new LibraryLastUse(declaration);
		scan.shared = shared;

		Stmt last = declaration;
		for (Stmt stmt = declaration.nextStmt; stmt != null; stmt = stmt.nextStmt)
		{
			scan.visit(stmt, ctx);

			if (scan.unknown)
				return null;

			if (scan.used)
				last = stmt;
		}

		return last;
	}

	void visit(Stmt stmt, Context ctx)
	{
		used = false;
		statement(stmt);

		if (unknown || !used || !(stmt instanceof StVrbl) || !LibraryLifetime.local((StVrbl) stmt))
			return;

		Vrbl item = ((StVrbl) stmt).varList;
		for (VrblList alias = aliases; alias != null; alias = alias.next)
		{
			if (!LibraryLifetime.borrows(item, alias.vrbl, ctx))
				continue;

			VrblList entry = new VrblList(item);
			entry.next = aliases;
			aliases = entry;
			break;
		}
	}

	// A use anywhere in a loop or branch keeps the allocation until the statement ends.
	protected void block(Stmt first)
	{
		for (Stmt stmt = first; stmt != null; stmt = stmt.nextStmt)
			statement(stmt);
	}

	protected void statement(Stmt stmt)
	{
		if (stmt instanceof StExpr)
			expression(((StExpr) stmt).ex);
		else if (stmt instanceof StReturn)
			expression(((StReturn) stmt).retVal);
		else if (stmt instanceof StVrbl)
		{
			StVrbl declaration = (StVrbl) stmt;
			Vrbl item = declaration.varList;
			for (int i = 0; i < declaration.varCount; i++, item = item.nextVrbl)
				expression(item.init);
		}
		else if (stmt instanceof StIf)
		{
			StIf branch = (StIf) stmt;
			expression(branch.cond);
			block(branch.trStmt);
			block(branch.faStmt);
		}
		else if (stmt instanceof StSwitch)
		{
			// Fallthrough and break both keep the enclosing owner live until the switch ends.
			StSwitch selection = (StSwitch) stmt;
			expression(selection.cond);
			block(selection.stmts);
		}
		else if (stmt instanceof StFor)
		{
			StFor loop = (StFor) stmt;
			block(loop.init);
			expression(loop.cond);
			block(loop.loStmt);
			block(loop.lupd);
		}
		else if (stmt instanceof StWhile)
		{
			StWhile loop = (StWhile) stmt;
			expression(loop.cond);
			block(loop.loStmt);
		}
		else if (stmt instanceof StBlock && !(stmt instanceof StTryCaFi))
			block(((StBlock) stmt).stmts);
		else if (!(stmt instanceof StEndLoop) && !(stmt instanceof StRetMissing) && !StEmpty.empty(stmt))
			unknown = true;
	}

	protected void expression(Expr value)
	{
		if (value == null || value instanceof ExVal)
			return;

		if (value instanceof ExVar)
		{
			AccVar var = value.getDestVar();
			for (VrblList alias = aliases; alias != null; alias = alias.next)
				if (var == alias.vrbl)
					used = true;
		}
		else if (value instanceof ExCall || value instanceof ExNew && !(value instanceof ExArrayValues))
		{
			for (FilledParam arg = ((ExAbsCall) value).par; arg != null; arg = arg.nextParam)
				expression(arg.expr);
		}
		else if (value instanceof ExDeArray)
		{
			ExDeArray access = (ExDeArray) value;
			expression(access.le);
			expression(access.ind);
		}
		else if (value instanceof ExDeRef && !(value instanceof ExStrConcat))
		{
			ExDeRef access = (ExDeRef) value;

			// A confined wrapper retains its fields for the entire access. Its
			// references cannot be replaced or published by another caller.
			if (!shared && access.le instanceof ExVar && access.ri instanceof ExVar)
			{
				AccVar field = access.ri.getDestVar();

				if (field != null && field.location == AccVar.L_INSTREL && (field.modifier & Modifier.M_VOLAT) == 0)
					for (VrblList alias = aliases; alias != null; alias = alias.next)
						if (access.le.getDestVar() == alias.vrbl)
							access.ri.arenaAccess = true;
			}

			expression(access.le);
			expression(access.ri);
		}
		else if (value instanceof ExBin)
		{
			ExBin operation = (ExBin) value;
			expression(operation.le);

			if (operation instanceof ExChoose)
				expression(((ExChoose) operation).ce);

			expression(operation.ri);
		}
		else if (value instanceof ExPrePst)
			expression(((ExPrePst) value).ex);
		else if (value instanceof ExUna)
			expression(((ExUna) value).ex);
		else if (value instanceof ExEnc)
			expression(((ExEnc) value).ex);
		else
			unknown = true;
	}
}
