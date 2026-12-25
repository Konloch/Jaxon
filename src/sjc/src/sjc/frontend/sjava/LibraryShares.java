package sjc.frontend.sjava;

import sjc.backend.Instruction;
import sjc.compbase.*;
import sjc.frontend.ExVal;
import sjc.output.SharedLibrary;

/**
 * @author Konloch
 * @date 12/20/2026
 */
class LibraryShares
{
	private static class Local
	{
		StVrbl declaration;
		Local next;
		boolean counted;
	}

	private static class Store
	{
		StExpr statement;
		Vrbl target;
		boolean fresh;
		boolean mixed;
		Store next;
	}

	private Local first, last;
	private Store stores;
	private Context ctx;
	private JMthd method;
	private boolean allocation;
	private boolean confined = true;
	private boolean factoryResult;
	private Unit stackType;
	private boolean stack = true;

	// Commit a connected set only when every store and every use is accounted for.
	static void analyze(StVrbl declaration, JMthd method, Context ctx)
	{
		if (!LibraryLifetime.local(declaration) || !available(declaration.ownership))
			return;

		Vrbl var = declaration.varList;

		if (var.type.getRegType(ctx) != StdTypes.T_PTR || !empty(var.init) && declaration.ownership.source == null &&
				!LibraryLifetime.owned(declaration, ctx))
			return;

		LibraryShares group = new LibraryShares();
		group.ctx = ctx;
		group.method = method;

		if (!group.add(var))
			return;

		for (Local local = group.first; local != null; local = local.next)
			if (!group.uses(local.declaration.nextStmt, local.declaration.varList))
				return;

		if (!group.allocation || group.stores == null && !group.factoryResult)
			return;

		for (Local local = group.first; local != null; local = local.next)
			if (local.declaration.varList.type.arrDim != var.type.arrDim)
				group.confined = false;

		if (group.factoryResult && (!group.confined || ctx.alternateObjNew))
			return;

		int pool = group.confined && !ctx.alternateObjNew ? group.stack() : 0;

		if (pool == 0 && group.confined && !ctx.alternateObjNew)
		{
			if (method.block.poolOffset == 0)
			{
				method.varSize = (method.varSize + ctx.arch.relocBytes + ctx.arch.stackClearBits) & ~ctx.arch.stackClearBits;
				method.block.poolOffset = -method.varSize;
			}

			pool = method.block.poolOffset;
		}

		for (Local local = group.first; local != null; local = local.next)
		{
			LibraryOwnership plan = local.declaration.ownership;
			plan.var = local.declaration.varList;
			plan.counted = local.counted || pool != 0;
			plan.poolOffset = pool;
			plan.last = LibraryLastUse.last(local.declaration, ctx, true);

			if (pool != 0)
				group.prepare(plan.var.init, pool);

			if (!plan.counted && plan.source != null && plan.source.dynamic)
			{
				method.varSize = (method.varSize + ctx.arch.relocBytes + ctx.arch.stackClearBits) & ~ctx.arch.stackClearBits;
				plan.guardOffset = -method.varSize;
			}
		}

		for (Store store = group.stores; store != null; store = store.next)
		{
			store.statement.sharedLocal = store.target;
			store.statement.sharedFresh = store.fresh;
			store.statement.sharedMixed = store.mixed;
			store.statement.poolOffset = pool;

			if (pool != 0)
				group.prepare(((ExBin) store.statement.ex).ri, pool);
		}
	}

	// Each live object needs at least one slot. Reserve one extra object
	// because Java evaluates the right side before replacing the old owner.
	private int stack()
	{
		if (!stack || stackType == null || stackType.instScalarTableSize > LibraryStack.LIMIT)
			return 0;

		int stride = 16 + (stackType.instScalarTableSize == 0 ? 8 : (stackType.instScalarTableSize + 7) & -8);
		int size = ((method.varSize + 7) & -8) + stride;
		for (Local local = first; local != null; local = local.next)
		{
			size += stride;

			if (size > LibraryStack.LIMIT)
				return 0;
		}

		method.varSize = size;
		return size;
	}

	private boolean inline(ExCall call)
	{
		if (call.dest == method || call.outerLevel != 0 || ((JMthd) call.dest).varSize != 0)
			return false;

		for (Param param = call.dest.param; param != null; param = param.nextParam)
			if (param.type.getRegType(ctx) != StdTypes.T_PTR && param.type.getRegType(ctx) != StdTypes.T_INT)
				return false;

		return true;
	}

	private void prepare(Expr value, int offset)
	{
		if (!(value instanceof ExCall))
		{
			pool(value, offset);
			return;
		}

		ExCall call = (ExCall) value;

		if (call.poolArguments != 0 || LibraryFactory.summary(call, ctx) == null || !inline(call))
			return;

		int size = 0;
		for (Param param = call.dest.param; param != null; param = param.nextParam)
			size += 8;

		method.varSize = (method.varSize + size + ctx.arch.stackClearBits) & ~ctx.arch.stackClearBits;
		call.poolArguments = -method.varSize;
	}

	private static void pool(Expr value, int offset)
	{
		if (value instanceof ExNew)
			((ExNew) value).poolOffset = offset;
		else if (value instanceof ExChoose)
		{
			ExChoose choice = (ExChoose) value;
			pool(choice.ce, offset);
			pool(choice.ri, offset);
		}
	}

	// Evaluate arguments once, in Java order. A pure return expression can
	// allocate directly from its caller's pool without changing the helper ABI.
	private static void result(ExCall call, int reg, int offset, Context ctx)
	{
		int slot = call.poolArguments;
		FilledParam arg = call.par;
		for (Param param = call.dest.param; param != null; param = param.nextParam, arg = arg.nextParam)
		{
			arg.expr.genOutputVal(reg, ctx);
			ctx.arch.genStoreVarVal(ctx.arch.regBase, null, slot, reg, param.type.getRegType(ctx));
			slot += 8;
		}

		result(call.dest.param, call.poolArguments, ((JMthd) call.dest).block.stmts, reg, offset, ctx);
	}

	private static void result(Param param, int slot, Stmt stmt, int reg, int offset, Context ctx)
	{
		if (param != null)
		{
			int previous = param.relOff;
			param.relOff = slot;
			result(param.nextParam, slot + 8, stmt, reg, offset, ctx);
			param.relOff = previous;
			return;
		}

		if (stmt instanceof StBlock)
		{
			result(null, slot, ((StBlock) stmt).stmts, reg, offset, ctx);
			return;
		}

		if (stmt instanceof StReturn)
		{
			Expr value = ((StReturn) stmt).retVal;
			pool(value, offset);
			value.genOutputVal(reg, ctx);
			pool(value, 0);
			return;
		}

		StIf branch = (StIf) stmt;
		Instruction yes = ctx.arch.getUnlinkedInstruction();
		Instruction no = ctx.arch.getUnlinkedInstruction();
		Instruction end = ctx.arch.getUnlinkedInstruction();
		branch.cond.genOutputCondJmp(no, false, yes, ctx);
		ctx.arch.appendInstruction(yes);
		result(null, slot, branch.trStmt, reg, offset, ctx);
		ctx.arch.genJmp(end);
		ctx.arch.appendInstruction(no);
		result(null, slot, branch.faStmt == null ? stmt.nextStmt : branch.faStmt, reg, offset, ctx);
		ctx.arch.appendInstruction(end);
	}

	private void inspect(Vrbl target, Stmt stmt)
	{
		if (stmt instanceof StBlock)
			inspect(target, ((StBlock) stmt).stmts);
		else if (stmt instanceof StReturn)
			inspect(target, ((StReturn) stmt).retVal);
		else
		{
			StIf branch = (StIf) stmt;
			inspect(target, branch.trStmt);
			inspect(target, branch.faStmt == null ? stmt.nextStmt : branch.faStmt);
		}
	}

	private void inspect(Vrbl target, Expr value)
	{
		if (value instanceof ExChoose)
		{
			ExChoose choice = (ExChoose) value;
			inspect(target, choice.ce);
			inspect(target, choice.ri);
		}
		else if (value instanceof ExNew)
			allocation(target, value);
		else if (!(value instanceof ExVar))
			confined = false;
	}

	private boolean factory(Vrbl target, ExCall call, LibraryFactory summary)
	{
		if (summary.external || !inline(call))
			confined = false;
		else
			inspect(target, ((JMthd) call.dest).block.stmts);

		FilledParam arg = call.par;
		for (Param param = call.dest.param; param != null; param = param.nextParam, arg = arg.nextParam)
			if (summary.returns(param) && (!(arg.expr.getDestVar() instanceof Vrbl) || !add((Vrbl) arg.expr.getDestVar())))
				return false;

		allocation = true;
		return true;
	}

	private void allocation(Vrbl target, Expr value)
	{
		allocation = true;

		if (!(value instanceof ExNew))
		{
			confined = false;
			return;
		}

		ExNew object = (ExNew) value;

		if (object.asArray || !object.canStackObject(ctx) || stackType != null && stackType != object.dest.owner)
			stack = false;
		else
			stackType = object.dest.owner;

		if (object.arena != null || object.regionRoot != null || object.stackOffset != 0 || object.arrDim != target.type.arrDim ||
				(object.asArray ? object.obj.arrDim != 1 || object.obj.baseType <= 0 : object.dest.owner.instRelocTableEntries != 1))
			confined = false;
	}

	private static boolean empty(Expr value)
	{
		return value == null || value instanceof ExVal && value.isNullType();
	}

	static StVrbl find(Stmt first, Vrbl var)
	{
		for (Stmt stmt = first; stmt != null; stmt = stmt.nextStmt)
		{
			if (stmt instanceof StVrbl)
			{
				StVrbl declaration = (StVrbl) stmt;
				Vrbl item = declaration.varList;
				for (int i = 0; i < declaration.varCount; i++, item = item.nextVrbl)
					if (item == var)
						return declaration;
			}

			StVrbl result = null;

			if (stmt instanceof StBlock && !(stmt instanceof StTryCaFi))
				result = find(((StBlock) stmt).stmts, var);
			else if (stmt instanceof StLoop)
			{
				if (stmt instanceof StFor)
					result = find(((StFor) stmt).init, var);

				if (result == null)
					result = find(((StLoop) stmt).loStmt, var);
			}
			else if (stmt instanceof StIf)
			{
				StIf branch = (StIf) stmt;
				result = find(branch.trStmt, var);

				if (result == null)
					result = find(branch.faStmt, var);
			}

			if (result != null)
				return result;
		}

		return null;
	}

	// A plain mixed return can share its inputs' storage plan. A transfer
	// or a branch exit has already committed cleanup in another statement.
	private static boolean available(LibraryOwnership plan)
	{
		return plan != null && (plan.var == null || plan.source != null && !plan.counted && !plan.split &&
				plan.transfer == null && !plan.destination && plan.guardOffset == 0 && plan.poolOffset == 0);
	}

	private boolean add(Vrbl var)
	{
		for (Local local = first; local != null; local = local.next)
			if (local.declaration.varList == var)
				return true;

		if (var.location != AccVar.L_LOCAL || var.type.typeSpecial != TypeRef.S_NOSPECIAL ||
				var.type.getRegType(ctx) != StdTypes.T_PTR || var.type.isStructType() || (var.modifier & Modifier.M_VOLAT) != 0)
			return false;

		StVrbl declaration = find(method.block.stmts, var);

		if (declaration == null || !available(declaration.ownership) || !LibraryLifetime.local(declaration))
			return false;

		Local local = new Local();
		local.declaration = declaration;

		if (empty(var.init))
			local.counted = true;
		else if (var.init instanceof ExVar && var.init.getDestVar() instanceof Vrbl && !var.init.arenaAccess)
		{
			if (!add((Vrbl) var.init.getDestVar()))
				return false;

			local.counted = true;
		}
		else if (declaration.ownership.source != null)
		{
			LibraryFactory summary = LibraryFactory.summary(var.init, ctx);

			if (summary == null || !factory(var, (ExCall) var.init, summary))
				return false;

			if (declaration.ownership.var != null)
				factoryResult = true;
		}
		else if (LibraryLifetime.owned(declaration, ctx))
			allocation(var, var.init);
		else
			return false;

		if (last == null)
			first = local;
		else
			last.next = local;

		last = local;
		return true;
	}

	private boolean store(StExpr statement, ExBin operation, Vrbl var)
	{
		if (!(operation.le instanceof ExVar) || !(operation.le.getDestVar() instanceof Vrbl) || operation.le.arenaAccess)
			return false;

		Vrbl target = (Vrbl) operation.le.getDestVar();

		if (!add(target))
			return false;

		for (Local local = first; local != null; local = local.next)
			if (local.declaration.varList == target)
				local.counted = true;

		Store store = new Store();
		store.statement = statement;
		store.target = target;

		if (!origin(operation.ri, store, var))
			return false;

		store.next = stores;
		stores = store;
		return true;
	}

	private boolean origin(Expr value, Store store, Vrbl var)
	{
		if (empty(value))
			return true;

		if (value instanceof ExVar && value.getDestVar() instanceof Vrbl && !value.arenaAccess)
			return add((Vrbl) value.getDestVar());

		if (value instanceof ExChoose)
		{
			ExChoose choice = (ExChoose) value;

			if (!safe(choice.le, var) || !origin(choice.ce, store, var) || !origin(choice.ri, store, var))
				return false;

			// Only the selected expression runs. Its result may be a pre-existing owner.
			store.mixed |= store.fresh;
			store.fresh = false;
			return true;
		}

		LibraryFactory summary = LibraryFactory.summary(value, ctx);

		if (summary != null)
		{
			if (((ExBin) store.statement.ex).ri != value)
				confined = false;

			if (!factory(store.target, (ExCall) value, summary))
				return false;

			store.mixed = true;
		}
		else if (safe(value, var) && (LibraryLifetime.localObject(store.target, value, ctx) ||
				LibraryLifetime.temporary(value, ctx) || LibraryFactory.fresh(value, ctx)))
		{
			allocation(store.target, value);
			store.fresh = true;
		}
		else
			return false;

		allocation = true;
		return true;
	}

	private boolean safe(Expr value, Vrbl var)
	{
		if (value instanceof ExEnc)
			return safe(((ExEnc) value).ex, var);

		if (value instanceof ExBin && !(value instanceof ExChoose))
		{
			ExBin binary = (ExBin) value;
			int type = binary.op >>> 16;

			if (type == Ops.S_CMP)
				return (LibraryLifetime.reference(binary.le, var) || safe(binary.le, var)) &&
						(LibraryLifetime.reference(binary.ri, var) || safe(binary.ri, var));

			if (type == Ops.S_LOG)
				return safe(binary.le, var) && safe(binary.ri, var);
		}

		if (value instanceof ExNew && !(value instanceof ExArrayValues))
		{
			ExNew object = (ExNew) value;

			if (!object.asArray && object.dest != null && object.dest.owner != null &&
					(object.dest.owner.outerUnit == null || (object.dest.owner.modifier & Modifier.M_STAT) != 0))
			{
				for (FilledParam arg = object.par; arg != null; arg = arg.nextParam)
					if (!LibraryLifetime.safe(arg.expr, var, ctx, null))
						return false;

				return true;
			}
		}

		return LibraryLifetime.safe(value, var, ctx, null);
	}

	private boolean uses(Stmt first, Vrbl var)
	{
		for (Stmt stmt = first; stmt != null; stmt = stmt.nextStmt)
		{
			if (stmt instanceof StExpr)
			{
				StExpr statement = (StExpr) stmt;
				Expr value = statement.ex;

				if (value instanceof ExBin && !(value instanceof ExChoose))
				{
					ExBin binary = (ExBin) value;

					if (binary.op >>> 16 == Ops.S_ASN && LibraryLifetime.reference(binary.ri, var) &&
							LibraryHazardPlan.tracked(binary.le, ctx) && safe(binary.le, var))
					{
						confined = false;
						continue;
					}

					if (binary.op >>> 16 == Ops.S_ASN && (LibraryLifetime.reference(binary.le, var) ||
							LibraryLifetime.reference(binary.ri, var) || (binary.ri instanceof ExCall || binary.ri instanceof ExChoose) &&
							!safe(binary.ri, var)))
					{
						if (!store(statement, binary, var))
							return false;

						continue;
					}
				}

				if (!safe(value, var))
					return false;
			}
			else if (stmt instanceof StVrbl)
			{
				StVrbl declaration = (StVrbl) stmt;
				Vrbl item = declaration.varList;
				for (int i = 0; i < declaration.varCount; i++, item = item.nextVrbl)
				{
					if (LibraryLifetime.reference(item.init, var))
					{
						if (!add(item))
							return false;
					}
					else if (!safe(item.init, var) && (LibraryFactory.summary(item.init, ctx) == null || !add(item)))
						return false;
				}
			}
			else if (stmt instanceof StIf)
			{
				StIf branch = (StIf) stmt;

				if (!safe(branch.cond, var) || !uses(branch.trStmt, var) || !uses(branch.faStmt, var))
					return false;
			}
			else if (stmt instanceof StBlock && !(stmt instanceof StTryCaFi))
			{
				if (!uses(((StBlock) stmt).stmts, var))
					return false;
			}
			else if (stmt instanceof StSwitch)
			{
				StSwitch selection = (StSwitch) stmt;

				if (!safe(selection.cond, var) || !uses(selection.stmts, var))
					return false;
			}
			else if (stmt instanceof StFor)
			{
				StFor loop = (StFor) stmt;

				if (!uses(loop.init, var) || !safe(loop.cond, var) || !uses(loop.loStmt, var) || !uses(loop.lupd, var))
					return false;
			}
			else if (stmt instanceof StWhile)
			{
				StWhile loop = (StWhile) stmt;

				if (!safe(loop.cond, var) || !uses(loop.loStmt, var))
					return false;
			}
			else if (stmt instanceof StReturn)
			{
				Expr result = ((StReturn) stmt).retVal;

				if (!safe(result, var) && !LibraryTransfer.callback(result, var, ctx))
					return false;
			}
			else if (!LibraryLifetime.safeStatement(stmt, var, ctx, false))
				return false;
		}

		return true;
	}

	static void close(String name, int offset, Context ctx)
	{
		Mthd method = ((SharedLibrary) ctx.imgOut).arrayHelper(name);
		int restore = ctx.arch.ensureFreeRegs(0, 0, 0, 0);
		int saved = ctx.arch.prepareFreeReg(0, 0, 0, StdTypes.T_PTR);
		int reg = ctx.arch.allocReg();
		ctx.arch.genLoadVarVal(reg, ctx.arch.regBase, null, offset, StdTypes.T_PTR);
		ctx.arch.genPush(reg, StdTypes.T_PTR);
		ctx.arch.genCallConst(method, method.parSize);
		ctx.arch.deallocRestoreReg(reg, 0, saved);
		ctx.arch.deallocRestoreReg(0, 0, restore);
	}

	// Confined aliases borrow the frame's allocation. Published references need
	// an independent retain before the allocation can leave its frame.
	static void assign(Vrbl var, Expr value, boolean fresh, boolean mixed, int pool, Context ctx)
	{
		if (LibraryLifetime.reference(value, var))
			return;

		SharedLibrary library = (SharedLibrary) ctx.imgOut;
		Mthd method = library.arrayHelper(pool > 0 ? "shareStack" : pool < 0 ? "shareLocal" : mixed ? "assignMixed" : "assign");
		int restore = ctx.arch.ensureFreeRegs(0, 0, 0, 0);
		int saved = ctx.arch.prepareFreeReg(0, 0, 0, StdTypes.T_PTR);
		int reg = ctx.arch.allocReg();
		ctx.arch.genLoadVarAddr(reg, ctx.arch.regBase, null, var.relOff);
		ctx.arch.genPush(reg, StdTypes.T_PTR);

		if (pool < 0)
		{
			ctx.arch.genLoadVarAddr(reg, ctx.arch.regBase, null, pool);
			ctx.arch.genPush(reg, StdTypes.T_PTR);
			ctx.arch.genPushConstVal(var.type.arrDim == 0 ? 1 : 0, StdTypes.T_INT);
		}
		else if (pool == 0 && mixed)
		{
			Mthd mark = library.arrayHelper("mark");
			ctx.arch.genCallConst(mark, mark.parSize);
			ctx.arch.genMoveFromPrimary(reg, StdTypes.T_PTR);
			ctx.arch.genPush(reg, StdTypes.T_PTR);
		}

		if (empty(value))
			ctx.arch.genPushConstVal(0, StdTypes.T_PTR);
		else
		{
			if (pool != 0 && value instanceof ExCall && ((ExCall) value).poolArguments != 0)
				result((ExCall) value, reg, pool, ctx);
			else
				value.genOutputVal(reg, ctx);

			ctx.arch.genPush(reg, StdTypes.T_PTR);
		}

		ctx.arch.genCallConst(method, method.parSize);

		if (pool == 0 && fresh)
		{
			ctx.arch.genLoadVarVal(reg, ctx.arch.regBase, null, var.relOff, StdTypes.T_PTR);
			ctx.arch.genPush(reg, StdTypes.T_PTR);
			LibraryLifetime.drop(ctx);
		}

		ctx.arch.deallocRestoreReg(reg, 0, saved);
		ctx.arch.deallocRestoreReg(0, 0, restore);
	}
}
