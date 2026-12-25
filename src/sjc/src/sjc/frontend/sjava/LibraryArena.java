package sjc.frontend.sjava;

import sjc.compbase.*;
import sjc.frontend.ExVal;
import sjc.output.SharedLibrary;

/**
 * A local arena owns all its allocations. Helpers may borrow the arena
 * for the duration of the call but may neither close it nor retain it.
 *
 * @author Konloch
 * @date 12/20/2026
 */
public class LibraryArena
{
	private static class Local
	{
		AccVar variable;
		StBlock block;
		Local arena, next;
		boolean closed;
	}

	private Local locals, receiver;
	private LibraryArena caller;
	private Mthd target;
	private Context ctx;
	private int open;

	static boolean arena(Unit unit, Context ctx)
	{
		return unit != null && unit.name.equals("Arena") && unit.outerUnit == null &&
				unit.pack.packDest.outer == ctx.root && unit.pack.packDest.name.equals("kernel");
	}

	private static boolean arena(TypeRef type, Context ctx)
	{
		return type != null && type.arrDim == 0 && type.baseType == StdTypes.T_QID && type.qid != null && arena(type.qid.unitDest, ctx);
	}

	private static boolean kernel(Unit unit, Context ctx)
	{
		return unit.outerUnit == null && unit.name.equals("Kernel") && unit.pack.packDest.outer == ctx.root && unit.pack.packDest.name.equals("kernel");
	}

	static boolean call(ExAbsCall call, Mthd method, Context ctx)
	{
		Unit owner = call.dest.owner;

		if (arena(owner, ctx))
		{
			if (!(method instanceof JMthd) || method == method.owner.initStat || method == method.owner.initDyna)
			{
				call.printPos(ctx, "Arena operations require a method body");
				return false;
			}

			((JMthd) method).usesArena = true;
		}
		else if (kernel(owner, ctx))
		{
			String name = call.dest.name;

			if (name != null && (name.equals("publish") || name.equals("beginRead") || name.equals("endRead") || name.equals("snapshot") ||
					name.equals("endSnapshot") || name.equals("hazard") || name.equals("endHazard") || name.equals("mark") ||
					name.equals("freshSince") || name.equals("releaseSince") || name.equals("assignMixed") ||
					name.equals("enterLoop") || name.equals("leaveLoop") || name.equals("openLoop") ||
					name.equals("advanceLoop") || name.equals("closeLoop") ||
					name.equals("region") || name.equals("poolInstance") ||
					name.equals("poolArray") || name.equals("shareLocal") || name.equals("closePool") || name.equals("stackInstance") ||
					name.equals("shareStack")) && method.owner != owner)
			{
				call.printPos(ctx, "Internal ownership operation");
				return false;
			}

			if (name != null && (name.equals("openArena") || name.equals("arenaArray") || name.equals("arenaObjects") ||
					name.equals("arenaInstance") || name.equals("closeArena") || name.equals("drop")) &&
					method.owner != owner && !arena(method.owner, ctx))
			{
				call.printPos(ctx, "Use Arena instead of calling the allocation runtime directly");
				return false;
			}
		}

		return true;
	}

	// A receiver can call methods declared after its caller. Check the complete
	// call chain once all method bodies and overrides have been resolved.
	public static boolean check(Context ctx, UnitList first)
	{
		for (UnitList units = first; units != null; units = units.next)
			for (Mthd method = units.unit.mthds; method != null; method = method.nextMthd)
				if (method instanceof JMthd && !check((JMthd) method, ctx))
					return false;

		return true;
	}

	private static boolean check(JMthd method, Context ctx)
	{
		if (method.block == null || kernel(method.owner, ctx) || arena(method.owner, ctx))
			return true;

		LibraryArena check = null;
		for (Param param = method.param; param != null; param = param.nextParam)
		{
			if (!arena(param.type, ctx))
				continue;

			if (param.captured)
			{
				method.printPos(ctx, "A borrowed Arena cannot be captured");
				return false;
			}

			if (check == null)
				check = new LibraryArena();

			check.add(param, null, null);
		}

		if (check == null)
		{
			if (!method.usesArena)
				return true;

			check = new LibraryArena();
		}

		check.ctx = ctx;

		if (!check.block(method.block))
		{
			method.printPos(ctx, "Arena references must stay local or within the same arena and the owner must close the Arena once in its declaring block");
			return false;
		}

		return true;
	}

	static boolean method(Mthd method, Context ctx)
	{
		return method(method, ctx, null);
	}

	static boolean virtual(Mthd method)
	{
		return !method.isConstructor && (method.modifier & (Modifier.M_STAT | Modifier.M_PRIV)) == 0 && (method.owner instanceof Intf ||
				(method.modifier & (Modifier.M_ABSTR | Modifier.M_OVERLD)) != 0);
	}

	private static boolean method(Mthd method, Context ctx, LibraryArena caller)
	{
		if (!virtual(method))
			return body(method, ctx, caller);

		if ((method.owner.marker & Marks.K_CALLBACK) != 0)
			return false;

		boolean concrete = !(method.owner instanceof Intf) && (method.modifier & Modifier.M_ABSTR) == 0;

		if (concrete && !body(method, ctx, caller))
			return false;

		for (UnitList entry = ((SharedLibrary) ctx.imgOut).units; entry != null; entry = entry.next)
		{
			Mthd target = LibraryDispatch.override(entry.unit, method, ctx);

			if (target == null)
				continue;

			if (!body(target, ctx, caller))
				return false;

			concrete = true;
		}

		return concrete;
	}

	private static boolean body(Mthd method, Context ctx, LibraryArena caller)
	{
		if (!(method instanceof JMthd) || method.isConstructor || ((JMthd) method).block == null ||
				(method.modifier & (Modifier.M_STAT | Modifier.M_NAT | Modifier.M_ABSTR | Modifier.M_SYNC)) != 0 ||
				(method.owner.modifier & Modifier.M_INDIR) != 0 || (method.owner.marker & Marks.K_CALLBACK) != 0)
			return false;

		// Recursive calls have the same contract. The enclosing check still
		// has to validate every statement in the method.
		for (LibraryArena parent = caller; parent != null; parent = parent.caller)
			if (parent.target == method)
				return true;

		LibraryArena check = new LibraryArena();
		check.ctx = ctx;
		check.caller = caller;
		check.target = method;
		check.receiver = new Local();

		for (Param param = method.param; param != null; param = param.nextParam)
		{
			if (LibraryConstructor.scalar(param.type))
				continue;

			if (param.captured || param.varargs || arena(param.type, ctx))
				return false;

			check.add(param, null, check.receiver);
		}

		return check.block(((JMthd) method).block);
	}

	private boolean arguments(FilledParam first, Local owner)
	{
		for (FilledParam arg = first; arg != null; arg = arg.nextParam)
		{
			if (LibraryConstructor.scalar(arg.expr))
			{
				if (!expression(arg.expr))
					return false;
			}
			else if (!(arg.expr instanceof ExVal && arg.expr.isNullType()) && reference(arg.expr) != owner)
				return false;
		}

		return true;
	}

	private boolean invoke(ExCall call, Local owner)
	{
		if (call.magicType != 0 || call.outerLevel != 0 || call.forwardTarget != null ||
				!arguments(call.par, owner) || !method(call.dest, ctx, this))
			return false;

		if (receiver == null)
			call.arenaAccess = true;

		return true;
	}

	private void add(AccVar variable, StBlock block, Local arena)
	{
		Local local = new Local();
		local.variable = variable;
		local.block = block;
		local.arena = arena;
		local.next = locals;
		locals = local;
	}

	private Local local(Expr value)
	{
		if (value instanceof ExVar)
		{
			AccVar variable = value.getDestVar();

			for (Local local = locals; local != null; local = local.next)
				if (local.variable == variable)
					return local;
		}

		return null;
	}

	private boolean block(StBlock block)
	{
		int count = open;
		return statements(block.stmts, block) && open == count;
	}

	private boolean statements(Stmt first, StBlock block)
	{
		for (Stmt stmt = first; stmt != null; stmt = stmt.nextStmt)
			if (!statement(stmt, block))
				return false;

		return true;
	}

	private boolean statement(Stmt stmt, StBlock block)
	{
		if (stmt instanceof StVrbl)
		{
			StVrbl declaration = (StVrbl) stmt;
			Vrbl var = declaration.varList;
			for (int i = 0; i < declaration.varCount; i++, var = var.nextVrbl)
				if (!declare(var, block))
					return false;

			return true;
		}

		if (stmt instanceof StExpr)
		{
			Expr value = ((StExpr) stmt).ex;

			if (value instanceof ExDeRef)
			{
				ExDeRef access = (ExDeRef) value;
				Local owner = local(access.le);

				if (owner != null && owner.arena == null && access.ri instanceof ExCall)
				{
					ExCall call = (ExCall) access.ri;

					if (block == null || owner.block != block || owner.closed || !call.id.equals("close") || call.par != null)
						return false;

					owner.closed = true;
					open--;
					return true;
				}
			}

			// A fluent call may discard the returned reference here.
			if ((value instanceof ExCall || value instanceof ExDeRef && ((ExDeRef) value).ri instanceof ExCall) &&
					value.baseType != StdTypes.T_VOID && !LibraryConstructor.scalar(value) && reference(value) != null)
				return true;

			// An assignment itself yields a reference. Only accept a store as a complete statement.
			if (value instanceof ExBin && !(value instanceof ExChoose))
			{
				ExBin operation = (ExBin) value;

				if (operation.op >>> 16 == Ops.S_ASN)
				{
					Local owner = reference(operation.le);

					if (owner != null)
						return operation.ri instanceof ExVal && operation.ri.isNullType() || reference(operation.ri) == owner;
				}
			}

			return expression(value);
		}

		if (stmt instanceof StReturn)
		{
			Expr value = ((StReturn) stmt).retVal;

			if (receiver != null && value != null && !LibraryConstructor.scalar(value))
				return value instanceof ExVal && value.isNullType() || reference(value) == receiver;

			return open == 0 && expression(value);
		}

		if (stmt instanceof StEndLoop)
			return open == 0;

		if (stmt instanceof StBlock && !(stmt instanceof StTryCaFi))
			return block((StBlock) stmt);

		if (stmt instanceof StIf)
		{
			StIf branch = (StIf) stmt;
			return expression(branch.cond) && statements(branch.trStmt, null) && statements(branch.faStmt, null);
		}

		if (stmt instanceof StFor)
		{
			StFor loop = (StFor) stmt;
			return statements(loop.init, null) && expression(loop.cond) && statements(loop.lupd, null) && statements(loop.loStmt, null);
		}

		if (stmt instanceof StWhile)
		{
			StWhile loop = (StWhile) stmt;
			return expression(loop.cond) && statements(loop.loStmt, null);
		}

		return stmt instanceof StRetMissing || stmt instanceof StEmpty;
	}

	private boolean declare(Vrbl var, StBlock block)
	{
		if (receiver != null && !LibraryConstructor.scalar(var.type))
		{
			if (var.addressTaken || var.captured || arena(var.type, ctx) ||
					var.init != null && !(var.init instanceof ExVal && var.init.isNullType()) && reference(var.init) != receiver)
				return false;

			add(var, block, receiver);
			return true;
		}

		if (arena(var.type, ctx))
		{
			if (block == null || !(var.init instanceof ExNew) || !arena(var.init, ctx) || var.addressTaken || var.captured)
				return false;

			ExNew allocation = (ExNew) var.init;

			if (allocation.par == null || !expression(allocation.par.expr))
				return false;

			add(var, block, null);
			open++;
			return true;
		}

		// An interface declaration wraps the allocation in a reference conversion.
		Expr init = var.init;
		while (init instanceof ExEnc && init.baseType == StdTypes.T_QID && !init.isStructType())
			init = ((ExEnc) init).ex;

		if (init instanceof ExDeRef)
		{
			ExDeRef access = (ExDeRef) init;
			Local owner = local(access.le);

			if (owner != null && owner.arena == null && access.ri instanceof ExCall)
			{
				ExCall call = (ExCall) access.ri;

				if (owner.closed || var.addressTaken || var.captured || call.par == null || call.par.nextParam != null)
					return false;

				if (call.id.equals("alloc"))
				{
					ExNew allocation = access.arenaAllocation;

					if (allocation == null || allocation != call.par.expr || arena(allocation, ctx))
						return false;

					if (!arguments(allocation.par, owner))
						return false;
				}
				else if (var.type.arrDim != 1 || var.type.baseType <= 0 || call.dest == null || !arena(call.dest.owner, ctx) || !expression(call.par.expr))
					return false;

				add(var, block, owner);
				return true;
			}
		}

		Local owner = reference(var.init);

		if (owner == null)
			return expression(var.init);

		if (var.addressTaken || var.captured)
			return false;

		add(var, block, owner);
		return true;
	}

	// Every reference reachable from an arena object must belong to its owner.
	private Local reference(Expr value)
	{
		if (value == null || value.arrDim == 0 && value.baseType > 0)
			return null;

		if (value instanceof ExEnc && value.baseType == StdTypes.T_QID && !value.isStructType())
			return reference(((ExEnc) value).ex);

		Local local = local(value);

		if (local != null)
			return local.arena != null && !local.arena.closed ? local.arena : null;

		return access(value);
	}

	private Local access(Expr value)
	{
		if (receiver != null && value instanceof ExVar)
		{
			ExVar var = (ExVar) value;

			if (var.outerLevel == 0 && (var.isThis || var.id.equals(SJava.KEY_SUPER) || var.dest != null && var.dest.location == AccVar.L_INSTREL))
				return receiver;
		}

		if (receiver != null && value instanceof ExCall && invoke((ExCall) value, receiver))
			return receiver;

		if (value instanceof ExDeArray)
		{
			ExDeArray access = (ExDeArray) value;
			Local owner = reference(access.le);

			if (owner != null && expression(access.ind))
			{
				if (receiver == null)
					access.arenaAccess = true;

				return owner;
			}
		}
		else if (value instanceof ExDeRef && !(value instanceof ExStrConcat))
		{
			ExDeRef access = (ExDeRef) value;
			Local owner = reference(access.le);

			if (owner != null && access.ri instanceof ExCall && invoke((ExCall) access.ri, owner))
				return owner;

			if (owner != null && access.ri instanceof ExVar)
			{
				AccVar field = access.ri.getDestVar();

				if (field != null && (field.location == AccVar.L_INSTSCL || field.location == AccVar.L_INSTREL ||
						field.location == AccVar.L_INSTIDS || field.owner == ctx.rteSArray && field.name.equals("length")))
				{
					// The same method can also run on a heap object. Only elide
					// ownership operations at a proven arena allocation site.
					if (receiver == null)
					{
						access.arenaAccess = true;
						access.ri.arenaAccess = true;
					}

					return owner;
				}
			}
		}

		return null;
	}

	private boolean expression(Expr value)
	{
		if (value == null || value instanceof ExVal)
			return true;

		if (receiver != null && !LibraryConstructor.scalar(value) && value.baseType != StdTypes.T_VOID && value.baseType != StdTypes.T_DESC)
			return false;

		if (value.arrDim == 0 && (value.baseType > 0 || value.baseType == StdTypes.T_VOID) && access(value) != null)
			return true;

		if (value instanceof ExVar)
			return local(value) == null && !arena(value, ctx);

		if (value instanceof ExCall)
		{
			ExCall call = (ExCall) value;

			if (call.dest == null || call.magicType != 0 || arena(call.dest.owner, ctx))
				return false;

			if (receiver != null && (call.dest.modifier & Modifier.M_STAT) == 0)
				return false;

			Param param = call.dest.param;
			for (FilledParam arg = call.par; arg != null; arg = arg.nextParam)
			{
				Local owner = local(arg.expr);

				if (owner != null)
				{
					if (owner.arena != null || owner.closed || param == null || !arena(param.type, ctx) ||
							(call.dest.modifier & (Modifier.M_NAT | Modifier.M_ABSTR)) != 0 ||
							!(call.dest instanceof JMthd) || ((JMthd) call.dest).block == null)
						return false;
				}
				else if (!expression(arg.expr))
					return false;

				if (param != null)
					param = param.nextParam;
			}

			return true;
		}

		if (value instanceof ExDeArray)
		{
			ExDeArray access = (ExDeArray) value;
			return expression(access.le) && expression(access.ind);
		}

		if (value instanceof ExDeRef && !(value instanceof ExStrConcat))
		{
			ExDeRef access = (ExDeRef) value;

			return expression(access.le) && expression(access.ri);
		}

		if (value instanceof ExBin)
		{
			ExBin operation = (ExBin) value;

			if (operation instanceof ExChoose)
				return expression(operation.le) && expression(((ExChoose) operation).ce) && expression(operation.ri);

			if (operation.op >>> 16 == Ops.S_CMP)
			{
				Local left = reference(operation.le);
				Local right = reference(operation.ri);

				if (left != null || right != null)
					return (left != null || operation.le instanceof ExVal && operation.le.isNullType()) &&
							(right != null || operation.ri instanceof ExVal && operation.ri.isNullType());
			}

			return expression(operation.le) && expression(operation.ri);
		}

		if (value instanceof ExPrePst)
			return expression(((ExPrePst) value).ex);

		if (value instanceof ExUna)
			return expression(((ExUna) value).ex);

		if (value instanceof ExEnc)
			return expression(((ExEnc) value).ex);

		if (value instanceof ExNew && !(value instanceof ExArrayValues))
		{
			ExNew allocation = (ExNew) value;

			if (!allocation.asArray)
				return allocation.par == null && !arena(allocation, ctx);

			return allocation.obj.arrDim == 1 && allocation.obj.baseType > 0 &&
					allocation.par != null && expression(allocation.par.expr);
		}

		return false;
	}
}
