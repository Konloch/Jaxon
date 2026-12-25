package sjc.frontend.sjava;

import sjc.compbase.*;
import sjc.frontend.ExVal;
import sjc.output.SharedLibrary;

/**
 * @author Konloch
 * @date 12/20/2026
 */
class LibraryLifetime
{
	private Vrbl var;
	private Stmt last;
	private LibraryMixed source;
	private int guardOffset;
	private int hazardOffset;
	private LibraryOwnership transfer;
	private boolean snapshot;
	private boolean counted;
	private int poolOffset;
	private int scopeOffset;
	private StBlock frame;
	private boolean split;
	private LibraryLifetime next;
	private boolean cleared;

	private static boolean fresh(Expr value)
	{
		if (!(value instanceof ExNew) || value instanceof ExArrayValues)
			return false;

		ExNew array = (ExNew) value;
		return array.asArray && array.obj.arrDim == 1 && array.obj.baseType > 0 && !array.canBeDoneAtCompileTime && array.stackOffset == 0;
	}

	static boolean reference(Expr value, AccVar var)
	{
		return value instanceof ExVar && value.getDestVar() == var;
	}

	static boolean local(StVrbl declaration)
	{
		Vrbl var = declaration.varList;
		return declaration.varCount == 1 && !var.addressTaken && !var.captured && var.location == AccVar.L_LOCAL &&
				var.relOff != AccVar.INV_RELOFF;
	}

	private static boolean localArray(StVrbl declaration)
	{
		Vrbl var = declaration.varList;
		return local(declaration) && var.type.arrDim == 1 && var.type.baseType > 0;
	}

	static boolean candidate(StVrbl declaration)
	{
		Vrbl var = declaration.varList;
		return localArray(declaration) && fresh(var.init) && var.type.baseType == ((ExNew) var.init).obj.baseType;
	}

	// A constructor that only copies parameters into its own fields cannot publish this or its arguments.
	private static boolean copies(Mthd method, Context ctx)
	{
		if (!(method instanceof JMthd) || !method.isConstructor || method.owner.instInitVars != null ||
				(method.modifier & (Modifier.M_EXINIT | Modifier.M_NAT)) != 0)
			return false;

		StBlock block = ((JMthd) method).block;

		if (block == null || !(block.stmts instanceof StExpr) || !(((StExpr) block.stmts).ex instanceof ExCall))
			return false;

		ExCall call = (ExCall) ((StExpr) block.stmts).ex;

		if (!call.id.equals(SJava.KEY_SUPER) || call.par != null || call.dest == null || call.dest.owner != ctx.langRoot)
			return false;

		for (Stmt stmt = block.stmts.nextStmt; stmt != null; stmt = stmt.nextStmt)
		{
			if (stmt instanceof StRetMissing || stmt instanceof StEmpty)
				continue;

			if (!(stmt instanceof StExpr) || !(((StExpr) stmt).ex instanceof ExBin))
				return false;

			ExBin assignment = (ExBin) ((StExpr) stmt).ex;

			if (assignment.op >>> 16 != Ops.S_ASN || !(assignment.ri instanceof ExVar) || !(assignment.ri.getDestVar() instanceof Param))
				return false;

			Expr field = assignment.le;

			if (field instanceof ExDeRef)
			{
				ExDeRef access = (ExDeRef) field;

				if (!(access.le instanceof ExVar) || !((ExVar) access.le).isThis || ((ExVar) access.le).outerLevel != 0)
					return false;

				field = access.ri;
			}

			if (!(field instanceof ExVar) || ((ExVar) field).outerLevel != 0 || field.getDestVar() == null ||
					(field.getDestVar().location != AccVar.L_INSTREL && field.getDestVar().location != AccVar.L_INSTSCL))
				return false;
		}

		return true;
	}

	static boolean localObject(Vrbl var, Expr value, Context ctx)
	{
		if (var.type.arrDim != 0 || var.type.baseType != StdTypes.T_QID || var.type.qid == null || !(value instanceof ExNew))
			return false;

		ExNew allocation = (ExNew) value;

		if (allocation.asArray || allocation.regionRoot != null || allocation.stackOffset != 0 || allocation.canBeDoneAtCompileTime || allocation.dest == null ||
				(allocation.dest.modifier & Modifier.M_EXINIT) != 0)
			return false;

		Unit owner = allocation.dest.owner;

		if (!(owner instanceof Clss) || ((Clss) owner).anonymous || owner != var.type.qid.unitDest ||
				owner.extsID == null || owner.extsID.unitDest != ctx.langRoot || owner.outerUnit != null && (owner.modifier & Modifier.M_STAT) == 0)
			return false;

		// Only release early if initialization cannot expose this to another caller.
		return allocation.dest == owner.initDyna && owner.instInitVars == null || LibraryConstructor.safe(allocation, ctx) || copies(allocation.dest, ctx);
	}

	private static boolean factory(Vrbl var, Expr value, Context ctx)
	{
		return var.type.arrDim == 0 && var.type.baseType == StdTypes.T_QID && !var.type.isIntfType() && LibraryFactory.fresh(value, ctx);
	}

	static boolean owned(StVrbl declaration, Context ctx)
	{
		Vrbl var = declaration.varList;

		if (candidate(declaration) || local(declaration) && (localObject(var, var.init, ctx) || factory(var, var.init, ctx)))
			return true;

		return localArray(declaration) && var.init instanceof ExCall && var.init.baseType == var.type.baseType && temporary(var.init, ctx);
	}

	// A factory must return the original allocation on every path.
	static boolean temporary(Expr value, Context ctx)
	{
		if (!(value instanceof ExCall))
			return fresh(value);

		ExCall call = (ExCall) value;

		if (call.magicType != 0 || call.forwardTarget != null || !(call.dest instanceof JMthd) || call.dest.redirect != null ||
				call.dest.bridgeTarget != null || call.dest.linkSymbol != null || call.dest.importModule != null || call.dest.nativeAddress != null ||
				(call.dest.modifier & (Modifier.M_STAT | Modifier.M_NAT | Modifier.M_ABSTR)) != Modifier.M_STAT)
			return false;

		StBlock block = ((JMthd) call.dest).block;

		if (block == null)
			return false;

		Stmt stmt = block.stmts;
		Vrbl var = null;

		if (stmt instanceof StVrbl && candidate((StVrbl) stmt))
		{
			var = ((StVrbl) stmt).varList;
			stmt = stmt.nextStmt;

			while (stmt != null && !(stmt instanceof StReturn))
			{
				if (!safeStatement(stmt, var, ctx, true))
					return false;

				stmt = stmt.nextStmt;
			}
		}

		if (!(stmt instanceof StReturn) || stmt.nextStmt != null && (!(stmt.nextStmt instanceof StRetMissing) || stmt.nextStmt.nextStmt != null))
			return false;

		Expr result = ((StReturn) stmt).retVal;
		return var == null ? fresh(result) : reference(result, var);
	}

	static boolean safe(Stmt first, Vrbl var, Context ctx)
	{
		return safeBlock(first, var, ctx, false, null);
	}

	static boolean safeBlock(Stmt first, AccVar var, Context ctx, boolean factory, LibraryBorrow proof)
	{
		for (Stmt stmt = first; stmt != null; stmt = stmt.nextStmt)
			if (!safeStatement(stmt, var, ctx, factory, proof))
				return false;

		return true;
	}

	static boolean safeStatement(Stmt stmt, Vrbl var, Context ctx, boolean factory)
	{
		return safeStatement(stmt, var, ctx, factory, null);
	}

	private static boolean safeStatement(Stmt stmt, AccVar var, Context ctx, boolean factory, LibraryBorrow proof)
	{
		if (stmt instanceof StExpr)
			return safe(((StExpr) stmt).ex, var, ctx, proof);

		if (stmt instanceof StReturn)
		{
			Expr result = ((StReturn) stmt).retVal;
			return !factory && (result == null || result.baseType != StdTypes.T_FLT && result.baseType != StdTypes.T_DBL && safe(result, var, ctx, proof));
		}

		if (stmt instanceof StEndLoop)
			return ((StEndLoop) stmt).labelToEnd == null;

		if (stmt instanceof StVrbl)
		{
			StVrbl declaration = (StVrbl) stmt;
			Vrbl item = declaration.varList;
			for (int i = 0; i < declaration.varCount; i++, item = item.nextVrbl)
				if (!safe(item.init, var, ctx, proof))
					return false;

			return true;
		}

		if (stmt instanceof StIf)
		{
			StIf branch = (StIf) stmt;
			return safe(branch.cond, var, ctx, proof) && safeBlock(branch.trStmt, var, ctx, factory, proof) &&
					safeBlock(branch.faStmt, var, ctx, factory, proof);
		}

		if (stmt instanceof StSwitch)
		{
			StSwitch selection = (StSwitch) stmt;
			return safe(selection.cond, var, ctx, proof) && safeBlock(selection.stmts, var, ctx, factory, proof);
		}

		if (stmt instanceof StFor)
		{
			StFor loop = (StFor) stmt;
			return safeBlock(loop.init, var, ctx, factory, proof) && safe(loop.cond, var, ctx, proof) &&
					safeBlock(loop.lupd, var, ctx, factory, proof) && safeBlock(loop.loStmt, var, ctx, factory, proof);
		}

		if (stmt instanceof StWhile)
		{
			StWhile loop = (StWhile) stmt;
			return safe(loop.cond, var, ctx, proof) && safeBlock(loop.loStmt, var, ctx, factory, proof);
		}

		if (stmt instanceof StBlock && !(stmt instanceof StTryCaFi))
			return safeBlock(((StBlock) stmt).stmts, var, ctx, factory, proof);

		return stmt instanceof StRetMissing || StEmpty.empty(stmt);
	}

	private static boolean fieldOf(Expr value, AccVar var)
	{
		if (!(value instanceof ExDeRef) || value instanceof ExStrConcat)
			return false;

		ExDeRef access = (ExDeRef) value;
		return reference(access.le, var) && access.ri instanceof ExVar && access.ri.getDestVar() != null &&
				access.ri.getDestVar().location == AccVar.L_INSTREL;
	}

	private static boolean safe(Expr value, Vrbl var, Context ctx)
	{
		return safe(value, var, ctx, null);
	}

	static boolean safe(Expr value, AccVar var, Context ctx, LibraryBorrow proof)
	{
		if (value == null || value instanceof ExVal)
			return true;

		if (value instanceof ExVar)
			return !reference(value, var);

		if (value instanceof ExCall)
			return LibraryBorrow.safe((ExCall) value, var, ctx, proof);

		if (value instanceof ExDeArray)
		{
			ExDeArray access = (ExDeArray) value;
			return (reference(access.le, var) || LibraryConstructor.scalar(access) && fieldOf(access.le, var) ||
					safe(access.le, var, ctx, proof)) && safe(access.ind, var, ctx, proof);
		}

		if (value instanceof ExDeRef && !(value instanceof ExStrConcat))
		{
			ExDeRef access = (ExDeRef) value;

			if (fieldOf(access.le, var) && access.ri instanceof ExVar && LibraryConstructor.scalar(access.ri))
				return true;

			if (reference(access.le, var) && access.ri instanceof ExVar)
			{
				AccVar field = access.ri.getDestVar();

				if (var.type.arrDim == 0)
					return field != null && field.location == AccVar.L_INSTSCL && field.type.arrDim == 0 && field.type.baseType > 0;

				return field != null && field.owner == ctx.rteSArray && field.name.equals("length");
			}

			return safe(access.le, var, ctx, proof) && safe(access.ri, var, ctx, proof);
		}

		if (value instanceof ExBin)
		{
			ExBin operation = (ExBin) value;

			if (operation instanceof ExChoose)
				return safe(operation.le, var, ctx, proof) && safe(((ExChoose) operation).ce, var, ctx, proof) &&
						safe(operation.ri, var, ctx, proof);

			if (operation.op >>> 16 == Ops.S_CMP && (reference(operation.le, var) && operation.ri instanceof ExVal && operation.ri.isNullType() ||
					reference(operation.ri, var) && operation.le instanceof ExVal && operation.le.isNullType()))
				return true;

			return safe(operation.le, var, ctx, proof) && safe(operation.ri, var, ctx, proof);
		}

		if (value instanceof ExPrePst)
			return safe(((ExPrePst) value).ex, var, ctx, proof);

		if (value instanceof ExUna)
			return safe(((ExUna) value).ex, var, ctx, proof);

		if (value instanceof ExEnc)
			return safe(((ExEnc) value).ex, var, ctx, proof);

		if (fresh(value))
			return safe(((ExNew) value).par.expr, var, ctx, proof);

		return false;
	}

	private static Expr replacement(Stmt stmt, Vrbl var, Context ctx)
	{
		if (!(stmt instanceof StExpr) || !(((StExpr) stmt).ex instanceof ExBin))
			return null;

		ExBin operation = (ExBin) ((StExpr) stmt).ex;

		if (operation instanceof ExChoose || operation.op >>> 16 != Ops.S_ASN || !reference(operation.le, var))
			return null;

		Expr value = operation.ri;

		if (localObject(var, value, ctx))
		{
			for (FilledParam arg = ((ExNew) value).par; arg != null; arg = arg.nextParam)
				if (!safe(arg.expr, var, ctx))
					return null;

			return value;
		}

		return value instanceof ExVal && value.isNullType() || (temporary(value, ctx) || factory(var, value, ctx)) && safe(value, var, ctx) ? value : null;
	}

	static boolean borrows(Vrbl item, Vrbl var, Context ctx)
	{
		if (reference(item.init, var))
			return true;

		if (!localObject(item, item.init, ctx))
			return false;

		ExNew allocation = (ExNew) item.init;

		if (!copies(allocation.dest, ctx))
			return false;

		boolean found = false;
		for (FilledParam arg = allocation.par; arg != null; arg = arg.nextParam)
		{
			if (!(arg.expr instanceof ExVar) && !(arg.expr instanceof ExVal))
				return false;

			if (reference(arg.expr, var))
				found = true;
		}

		return found;
	}

	static boolean localUses(Stmt first, Vrbl var, Context ctx, boolean mixed)
	{
		LibraryLifetime aliases = null;
		for (Stmt stmt = first; stmt != null; stmt = stmt.nextStmt)
		{
			if (!mixed && aliases == null && replacement(stmt, var, ctx) != null)
				continue;

			// All aliases must stay in this block. Replacing the owner would invalidate them.
			if (stmt instanceof StVrbl && local((StVrbl) stmt))
			{
				Vrbl item = ((StVrbl) stmt).varList;
				boolean borrowed = borrows(item, var, ctx);
				for (LibraryLifetime alias = aliases; alias != null && !borrowed; alias = alias.next)
					borrowed = borrows(item, alias.var, ctx);

				if (borrowed)
				{
					LibraryLifetime alias = new LibraryLifetime();
					alias.var = item;
					alias.next = aliases;
					aliases = alias;
					continue;
				}
			}

			if (!safeStatement(stmt, var, ctx, false))
				return false;

			for (LibraryLifetime alias = aliases; alias != null; alias = alias.next)
				if (!safeStatement(stmt, alias.var, ctx, false))
					return false;
		}

		return true;
	}

	static LibraryLifetime frame(StBlock block, LibraryLifetime owners, Context ctx)
	{
		LibraryLifetime owner = new LibraryLifetime();
		owner.frame = block;
		owner.next = owners;

		if (!block.repeat)
			LibraryIteration.call(block.carried == null ? "enter" : "enterLoop", block.frameOffset, ctx);

		return owner;
	}

	static LibraryLifetime scope(int offset, Stmt end, LibraryLifetime owners, Context ctx)
	{
		LibraryLifetime owner = new LibraryLifetime();
		owner.scopeOffset = offset;
		owner.last = end;
		owner.next = owners;
		owner.capture("mark", offset, ctx);
		return owner;
	}

	static LibraryLifetime pool(int offset, Context ctx)
	{
		LibraryLifetime owner = new LibraryLifetime();
		owner.poolOffset = offset;
		LibraryTransferOutput.clear(offset, ctx);
		return owner;
	}

	static LibraryLifetime output(Stmt stmt, LibraryLifetime owners, Context ctx)
	{
		if (stmt instanceof StVrbl)
		{
			StVrbl declaration = (StVrbl) stmt;
			LibraryOwnership plan = declaration.ownership;

			if (plan == null)
				plan = LibraryOwnership.plan(declaration, ctx, null);

			if (plan != null && plan.var != null)
			{
				LibraryLifetime owner = new LibraryLifetime();
				owner.var = plan.var;
				owner.source = plan.source;
				owner.guardOffset = plan.guardOffset;
				owner.hazardOffset = plan.hazardOffset;
				owner.transfer = plan.transfer;
				owner.snapshot = plan.snapshot;
				owner.counted = plan.counted;
				owner.poolOffset = plan.poolOffset;
				owner.last = plan.last;
				owner.split = plan.split;
				owner.next = owners;
				owners = owner;

				if (owner.counted)
				{
					LibraryTransferOutput.clear(owner.var.relOff, ctx);

					Expr value = owner.var.init;

					if (value != null && !value.isNullType())
						LibraryShares.assign(owner.var, value, owner.source == null && !(value instanceof ExVar), owner.source != null, owner.poolOffset, ctx);

					return owners;
				}

				if (owner.hazardOffset != 0)
				{
					LibraryHazard.capture(owner.var, owner.hazardOffset, ctx);
					return owners;
				}

				if (owner.snapshot)
				{
					owner.capture("snapshot", owner.var.relOff, ctx);
					return owners;
				}

				if (plan.destination)
					LibraryTransferOutput.clear(owner.guardOffset, ctx);
				else if (owner.guardOffset != 0)
				{
					owner.capture("mark", owner.guardOffset, ctx);
					stmt.genOutput(ctx);
					owner.capture("freshSince", owner.guardOffset, ctx);
					return owners;
				}
			}
		}
		else if (stmt instanceof StExpr)
		{
			for (LibraryLifetime owner = owners; owner != null; owner = owner.next)
			{
				if (owner.var == null || owner.counted || owner.hazardOffset != 0 || owner.guardOffset != 0 || owner.transfer != null)
					continue;

				Expr value = replacement(stmt, owner.var, ctx);

				if (value != null)
				{
					owner.release(stmt, ctx);
					owner.cleared = value.isNullType();
					return owners;
				}
			}
		}

		stmt.genOutput(ctx);
		return owners;
	}

	private void capture(String name, int offset, Context ctx)
	{
		Mthd method = ((SharedLibrary) ctx.imgOut).arrayHelper(name);
		int restore = ctx.arch.ensureFreeRegs(0, 0, 0, 0);
		int saved = ctx.arch.prepareFreeReg(0, 0, 0, StdTypes.T_PTR);
		int reg = ctx.arch.allocReg();

		if (snapshot)
		{
			var.init.genOutputAddr(reg, ctx);
			ctx.arch.genPush(reg, StdTypes.T_PTR);
		}
		else if (name.equals("freshSince"))
		{
			ctx.arch.genLoadVarVal(reg, ctx.arch.regBase, null, offset, StdTypes.T_PTR);
			ctx.arch.genPush(reg, StdTypes.T_PTR);
			ctx.arch.genLoadVarVal(reg, ctx.arch.regBase, null, var.relOff, StdTypes.T_PTR);
			ctx.arch.genPush(reg, StdTypes.T_PTR);
		}

		ctx.arch.genCallConst(method, method.parSize);
		ctx.arch.genMoveFromPrimary(reg, StdTypes.T_PTR);
		ctx.arch.genStoreVarVal(ctx.arch.regBase, null, offset, reg, StdTypes.T_PTR);
		ctx.arch.deallocRestoreReg(reg, 0, saved);
		ctx.arch.deallocRestoreReg(0, 0, restore);
	}

	static void finish(Stmt stmt, LibraryLifetime owners, Context ctx)
	{
		if (stmt instanceof StReturn || stmt instanceof StEndLoop)
			return;

		for (LibraryLifetime owner = owners; owner != null; owner = owner.next)
		{
			if (owner.last != stmt)
				continue;

			if (!owner.split)
				owner.release(null, ctx);

			owner.cleared = true;
		}
	}

	static void exit(LibraryOwnership plan, Context ctx)
	{
		LibraryLifetime owner = new LibraryLifetime();
		owner.var = plan.var;
		owner.source = plan.source;
		owner.release(null, ctx);
	}

	static void close(LibraryLifetime owners, Context ctx)
	{
		for (LibraryLifetime owner = owners; owner != null; owner = owner.next)
			owner.release(null, ctx);
	}

	private void release(Stmt assignment, Context ctx)
	{
		if (cleared)
		{
			if (assignment != null)
				assignment.genOutput(ctx);

			return;
		}

		if (frame != null)
		{
			if (frame.repeat)
				LibraryIteration.advance(frame.frameOffset, ctx);
			else
				LibraryIteration.call(frame.carried == null ? "leave" : "leaveLoop", frame.frameOffset, ctx);

			return;
		}

		if (scopeOffset != 0)
		{
			LibraryShares.close("releaseSince", scopeOffset, ctx);
			return;
		}

		if (var == null && poolOffset != 0)
		{
			LibraryShares.close("closePool", poolOffset, ctx);
			return;
		}

		if (counted)
		{
			LibraryShares.assign(var, null, false, false, poolOffset, ctx);
			return;
		}

		if (hazardOffset != 0)
		{
			LibraryHazard.release(hazardOffset, ctx);
			return;
		}

		int restore = ctx.arch.ensureFreeRegs(0, 0, 0, 0);
		int saved = ctx.arch.prepareFreeReg(0, 0, 0, StdTypes.T_PTR);
		int reg = ctx.arch.allocReg();
		int offset = guardOffset != 0 ? guardOffset : var.relOff;
		ctx.arch.genLoadVarVal(reg, ctx.arch.regBase, null, offset, StdTypes.T_PTR);

		if (transfer != null || source != null && !source.dynamic)
		{
			if (transfer == null)
				LibraryMixed.drop(reg, source, ctx);
			else if (source != null && !source.dynamic)
				LibraryMixed.drop(reg, source, transfer.var, transfer.guardOffset, ctx);
			else
				LibraryTransferOutput.release(reg, transfer.var, transfer.guardOffset, ctx);

			ctx.arch.deallocRestoreReg(reg, 0, saved);
			ctx.arch.deallocRestoreReg(0, 0, restore);
			return;
		}

		ctx.arch.genPush(reg, StdTypes.T_PTR);

		if (snapshot)
		{
			ctx.arch.genLoadVarAddr(reg, 0, var.init.getDestVar(), 0);
			ctx.arch.genPush(reg, StdTypes.T_PTR);
		}

		ctx.arch.deallocRestoreReg(reg, 0, saved);

		// The right hand side may still read the old value.
		if (assignment != null)
			assignment.genOutput(ctx);

		if (snapshot)
		{
			Mthd method = ((SharedLibrary) ctx.imgOut).arrayHelper("endSnapshot");
			ctx.arch.genCallConst(method, method.parSize);
		}
		else
			drop(ctx);

		ctx.arch.deallocRestoreReg(0, 0, restore);
	}

	static void drop(Context ctx)
	{
		Mthd method = ((SharedLibrary) ctx.imgOut).arrayHelper("drop");
		ctx.arch.genCallConst(method, method.parSize);
	}
}
