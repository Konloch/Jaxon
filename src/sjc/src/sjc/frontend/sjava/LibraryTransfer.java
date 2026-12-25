package sjc.frontend.sjava;

import sjc.compbase.*;
import sjc.frontend.ExVal;

/**
 * @author Konloch
 * @date 12/20/2026
 */
class LibraryTransfer
{
	StVrbl target;
	Stmt last;
	private Vrbl owner, saved;
	private boolean enclosed;

	// The destination can outlive a loop iteration. Check its entire scope before
	// allowing a later iteration to release the previously saved allocation.
	static LibraryTransfer analyze(StVrbl declaration, JMthd method, Context ctx)
	{
		LibraryTransfer transfer = new LibraryTransfer();
		transfer.owner = declaration.varList;

		if (!transfer.uses(declaration.nextStmt, transfer.owner, ctx) || transfer.saved == null)
			return null;

		transfer.target = transfer.find(method.block.stmts);

		if (transfer.target == null || !transfer.uses(transfer.target.nextStmt, transfer.saved, ctx) || !transfer.enclosed)
			return null;

		transfer.last = LibraryLastUse.last(declaration, ctx);
		return transfer;
	}

	private StVrbl find(Stmt first)
	{
		for (Stmt stmt = first; stmt != null; stmt = stmt.nextStmt)
		{
			StVrbl declaration = null;

			if (stmt instanceof StVrbl && ((StVrbl) stmt).varList == saved)
				return LibraryLifetime.local((StVrbl) stmt) ? (StVrbl) stmt : null;

			if (stmt instanceof StBlock && !(stmt instanceof StTryCaFi))
				declaration = find(((StBlock) stmt).stmts);
			else if (stmt instanceof StLoop)
				declaration = find(((StLoop) stmt).loStmt);
			else if (stmt instanceof StIf)
			{
				StIf branch = (StIf) stmt;
				declaration = find(branch.trStmt);

				if (declaration == null)
					declaration = find(branch.faStmt);
			}

			if (declaration != null)
				return declaration;
		}

		return null;
	}

	private boolean assignment(Expr value, Context ctx)
	{
		if (!(value instanceof ExBin) || value instanceof ExChoose)
			return false;

		ExBin operation = (ExBin) value;

		if (operation.op >>> 16 != Ops.S_ASN || !(operation.le instanceof ExVar) || !(operation.le.getDestVar() instanceof Vrbl) ||
				!LibraryLifetime.reference(operation.ri, owner))
			return false;

		Vrbl var = (Vrbl) operation.le.getDestVar();

		if (saved != null)
			return var == saved;

		if (var.location != AccVar.L_LOCAL || !(var.init instanceof ExVal) || !var.init.isNullType() || var.type.getRegType(ctx) != StdTypes.T_PTR)
			return false;

		saved = var;
		return true;
	}

	static boolean callback(Expr value, Vrbl var, Context ctx)
	{
		if (!(value instanceof ExDeRef) || value instanceof ExStrConcat)
			return false;

		ExDeRef access = (ExDeRef) value;

		if (!(access.ri instanceof ExCall) || !LibraryLifetime.safe(access.le, var, ctx, null))
			return false;

		ExCall call = (ExCall) access.ri;

		if (call.dest == null || (call.dest.owner.marker & Marks.K_CALLBACK) == 0 || !LibraryConstructor.scalar(call))
			return false;

		for (FilledParam arg = call.par; arg != null; arg = arg.nextParam)
			if (!LibraryConstructor.scalar(arg.expr) || !LibraryLifetime.safe(arg.expr, var, ctx, null))
				return false;

		return true;
	}

	private boolean uses(Stmt first, Vrbl var, Context ctx)
	{
		for (Stmt stmt = first; stmt != null; stmt = stmt.nextStmt)
		{
			if (stmt instanceof StExpr && assignment(((StExpr) stmt).ex, ctx))
				continue;

			if (stmt instanceof StReturn && callback(((StReturn) stmt).retVal, var, ctx))
				continue;

			if (stmt instanceof StVrbl && ((StVrbl) stmt).varList == owner)
			{
				enclosed = true;

				if (LibraryLifetime.localObject(owner, owner.init, ctx))
				{
					for (FilledParam arg = ((ExNew) owner.init).par; arg != null; arg = arg.nextParam)
						if (!LibraryLifetime.safe(arg.expr, var, ctx, null))
							return false;

					continue;
				}
			}

			if (stmt instanceof StIf)
			{
				StIf branch = (StIf) stmt;

				if (!LibraryLifetime.safe(branch.cond, var, ctx, null) || !uses(branch.trStmt, var, ctx) || !uses(branch.faStmt, var, ctx))
					return false;
			}
			else if (stmt instanceof StBlock && !(stmt instanceof StTryCaFi))
			{
				if (!uses(((StBlock) stmt).stmts, var, ctx))
					return false;
			}
			else if (stmt instanceof StSwitch)
			{
				StSwitch selection = (StSwitch) stmt;

				if (!LibraryLifetime.safe(selection.cond, var, ctx, null) || !uses(selection.stmts, var, ctx))
					return false;
			}
			else if (stmt instanceof StFor)
			{
				StFor loop = (StFor) stmt;

				if (!LibraryLifetime.safe(loop.init, var, ctx) || !LibraryLifetime.safe(loop.cond, var, ctx, null) ||
						!LibraryLifetime.safe(loop.lupd, var, ctx) || !uses(loop.loStmt, var, ctx))
					return false;
			}
			else if (stmt instanceof StWhile)
			{
				StWhile loop = (StWhile) stmt;

				if (!LibraryLifetime.safe(loop.cond, var, ctx, null) || !uses(loop.loStmt, var, ctx))
					return false;
			}
			else if (!LibraryLifetime.safeStatement(stmt, var, ctx, false))
				return false;
		}

		return true;
	}
}
