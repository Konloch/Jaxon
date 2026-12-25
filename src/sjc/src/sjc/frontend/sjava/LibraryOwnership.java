package sjc.frontend.sjava;

import sjc.compbase.*;

/**
 * @author Konloch
 * @date 12/20/2026
 */
class LibraryOwnership
{
	Vrbl var;
	LibraryMixed source;
	int guardOffset;
	int hazardOffset;
	boolean destination;
	boolean counted;
	int poolOffset;
	LibraryOwnership transfer;
	boolean snapshot;
	Stmt last;
	boolean split;
	LibraryOwnership next;

	// Resolve storage first. Only frame-owned heap values need release instructions.
	static void analyze(JMthd method, Context ctx)
	{
		LibraryStack.reserve(method, ctx);
		LibraryWrapper.reserve(method, ctx);
		LibraryLocalGraph.reserve(method, ctx);

		if (!ctx.alternateObjNew)
			LibraryRegion.reserve(method, ctx);

		statements(method.block.stmts, method, ctx, false);

		statements(method.block.stmts, method, ctx, true);

		LibraryLocalGraph.reads(method, ctx);
		LibraryIteration.reserve(method, ctx);
	}

	private static void statements(Stmt first, JMthd method, Context ctx, boolean shares)
	{
		statements(first, method, ctx, shares, false);
	}

	private static void statements(Stmt first, JMthd method, Context ctx, boolean shares, boolean cases)
	{
		for (Stmt stmt = first; stmt != null; stmt = stmt.nextStmt)
		{
			if (stmt instanceof StVrbl)
			{
				// A case label can bypass a declaration outside an explicit block.
				if (cases)
					continue;

				StVrbl declaration = (StVrbl) stmt;

				if (shares)
				{
					LibraryShares.analyze(declaration, method, ctx);
					continue;
				}

				declaration.ownership = plan(declaration, ctx, method);

				LibraryOwnership plan = declaration.ownership;

				if (plan.var != null && plan.source != null && plan.source.dynamic)
				{
					method.varSize = (method.varSize + ctx.arch.relocBytes + ctx.arch.stackClearBits) & ~ctx.arch.stackClearBits;
					plan.guardOffset = -method.varSize;
				}
			}
			else if (stmt instanceof StBlock && !(stmt instanceof StTryCaFi))
				statements(((StBlock) stmt).stmts, method, ctx, shares);
			else if (stmt instanceof StIf)
			{
				StIf branch = (StIf) stmt;
				statements(branch.trStmt, method, ctx, shares);
				statements(branch.faStmt, method, ctx, shares);
			}
			else if (stmt instanceof StSwitch)
				statements(((StSwitch) stmt).stmts, method, ctx, shares, true);
			else if (stmt instanceof StLoop)
				statements(((StLoop) stmt).loStmt, method, ctx, shares);
		}
	}

	static LibraryOwnership plan(StVrbl declaration, Context ctx, JMthd method)
	{
		boolean branches = method != null;
		LibraryOwnership plan = new LibraryOwnership();

		if (!LibraryLifetime.local(declaration))
			return plan;

		Vrbl var = declaration.varList;

		if (!LibraryLifetime.owned(declaration, ctx))
		{
			if (var.type.getRegType(ctx) != StdTypes.T_PTR)
				return plan;

			if (branches && (var.init instanceof ExVar || var.init instanceof ExDeRef))
			{
				plan.last = LibrarySnapshot.last(declaration, ctx);

				if (plan.last != null)
				{
					plan.var = var;
					plan.snapshot = true;
					return plan;
				}

				plan.last = LibraryHazardPlan.last(declaration, ctx);

				if (plan.last != null)
				{
					method.varSize = (method.varSize + 32 + ctx.arch.stackClearBits) & ~ctx.arch.stackClearBits;
					plan.hazardOffset = -method.varSize;
					plan.var = var;
					return plan;
				}
			}

			plan.source = LibraryMixed.source(var.init, ctx);

			if (plan.source == null || !branches && plan.source.dynamic)
				return plan;
		}

		if (!LibraryLifetime.localUses(declaration.nextStmt, var, ctx, plan.source != null))
		{
			if (method == null)
				return plan;

			LibraryTransfer transfer = LibraryTransfer.analyze(declaration, method, ctx);

			if (transfer == null || transfer.target.ownership == null || transfer.target.ownership.var != null)
				return plan;

			LibraryOwnership target = transfer.target.ownership;
			method.varSize = (method.varSize + ctx.arch.relocBytes + ctx.arch.stackClearBits) & ~ctx.arch.stackClearBits;
			target.guardOffset = -method.varSize;
			target.destination = true;
			target.var = transfer.target.varList;
			plan.transfer = target;
			plan.last = transfer.last;
			plan.var = var;
			return plan;
		}

		plan.var = var;
		plan.last = LibraryLastUse.last(declaration, ctx);

		if (branches && plan.last instanceof StIf && (plan.source == null || !plan.source.dynamic))
		{
			StIf branch = (StIf) plan.last;
			Stmt[] ends = LibraryFlow.exits(declaration, branch, ctx);

			if (ends != null)
			{
				plan.exit((StBlock) branch.trStmt, ends[0]);
				plan.exit((StBlock) branch.faStmt, ends[1]);
				plan.split = true;
			}
		}

		return plan;
	}

	private void exit(StBlock block, Stmt end)
	{
		LibraryOwnership exit = new LibraryOwnership();
		exit.var = var;
		exit.source = source;
		exit.last = end;
		exit.next = block.exits;
		block.exits = exit;
	}
}
