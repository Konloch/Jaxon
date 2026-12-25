package sjc.frontend.sjava;

import sjc.compbase.Context;

/**
 * @author Konloch
 * @date 12/20/2026
 */
class LibraryFlow
{
	// The owner is dead at the join. Each path must pass its own release exactly once.
	static Stmt[] exits(StVrbl declaration, StIf last, Context ctx)
	{
		if (!(last.trStmt instanceof StBlock) || !(last.faStmt instanceof StBlock) ||
				last.trStmt instanceof StTryCaFi || last.faStmt instanceof StTryCaFi)
			return null;

		Stmt[] exits = new Stmt[2];
		exits[0] = exit(declaration, last, (StBlock) last.trStmt, ctx);

		if (exits[0] == null)
			return null;

		exits[1] = exit(declaration, last, (StBlock) last.faStmt, ctx);
		return exits[1] == null ? null : exits;
	}

	private static Stmt exit(StVrbl declaration, StIf last, StBlock arm, Context ctx)
	{
		// Rebuild the aliases reaching this arm independently of its sibling.
		LibraryLastUse scan = new LibraryLastUse(declaration);
		for (Stmt stmt = declaration.nextStmt; stmt != last; stmt = stmt.nextStmt)
		{
			if (stmt == null)
				return null;

			scan.visit(stmt, ctx);

			if (scan.unknown)
				return null;
		}

		Stmt exit = null;
		for (Stmt stmt = arm.stmts; stmt != null; stmt = stmt.nextStmt)
		{
			if (!(stmt instanceof StExpr) && !(stmt instanceof StVrbl))
				return null;

			scan.visit(stmt, ctx);

			if (scan.unknown)
				return null;

			if (scan.used)
				exit = stmt;
		}

		return exit;
	}
}
