package sjc.frontend.sjava;

import sjc.backend.Instruction;
import sjc.backend.VectorLoop;
import sjc.backend.VectorOp;
import sjc.compbase.*;
import sjc.frontend.ExVal;

/**
 * Lower a pure array map to lane operations. Keep the original loop for
 * failed guards and for the elements left after the last complete group.
 */
class Vectorizer
{
	private final Context ctx;
	private final VectorLoop loop = new VectorLoop();
	private final Vrbl[] locals = new Vrbl[8];
	private final VectorOp[] values = new VectorOp[8];
	private int count, type, nodes, usedLocals;

	private Vectorizer(Context ctx)
	{
		this.ctx = ctx;
	}

	static void generate(StFor stmt, Context ctx)
	{
		if (!(stmt.init instanceof StVrbl) || stmt.init.nextStmt != null || ((StVrbl) stmt.init).varCount != 1 ||
				!(stmt.cond instanceof ExBin) || !(stmt.lupd instanceof StExpr) || stmt.lupd.nextStmt != null || stmt.loStmt instanceof StTryCaFi)
			return;

		Vrbl counter = ((StVrbl) stmt.init).varList;

		if (!counter.type.isIntType() || counter.addressTaken)
			return;

		ExBin test = (ExBin) stmt.cond;

		if (test.op != (Ops.S_CMP << 16 | Ops.C_LW) || !index(test.le, counter))
			return;

		Expr update = ((StExpr) stmt.lupd).ex;

		if (!(update instanceof ExPrePst) || ((ExPrePst) update).op != (Ops.S_PFX << 16 | Ops.P_INC) || !index(((ExPrePst) update).ex, counter))
			return;

		Stmt body = stmt.loStmt instanceof StBlock ? ((StBlock) stmt.loStmt).stmts : stmt.loStmt;

		if (body == null)
			return;

		if (body instanceof StIf && ctx.arch.supportsVectorLoops() && (!(stmt.loStmt instanceof StBlock) || plainBlock((StBlock) stmt.loStmt)))
			((StIf) body).scan = stmt;

		if (!(counter.init instanceof ExVal) || !counter.init.isConstZero())
			return;

		if (ctx.arch.supportsPrimitiveCopy() && primitiveCopy(body, counter, test.ri, ctx))
			return;

		if (!ctx.arch.supportsVectorLoops())
			return;

		Vectorizer map = new Vectorizer(ctx);
		map.loop.counter = counter;

		if (body instanceof StVrbl && stmt.loStmt instanceof StBlock && plainBlock((StBlock) stmt.loStmt) && ScanReduction.generate(stmt, body, map, map.loop, ctx))
			return;

		if (map.body(body) && map.bound(test.ri) && (!map.loop.floating || !(stmt.loStmt instanceof StBlock) || plainBlock((StBlock) stmt.loStmt)))
		{
			map.loop.lengthOffset = ctx.rteSArrayLength;
			map.loop.dataOffset = ctx.rteSArray.instScalarTableSize;
			ctx.arch.genVectorLoop(map.loop);
		}
	}

	private static boolean plainBlock(StBlock block)
	{
		return !(block instanceof StTryCaFi) && block.frameOffset == 0 && block.poolOffset == 0;
	}

	private static boolean continues(Stmt skip)
	{
		if (skip instanceof StBlock && plainBlock((StBlock) skip))
			skip = ((StBlock) skip).stmts;

		return skip instanceof StEndLoop && skip.nextStmt == null && ((StEndLoop) skip).contNotBreak && ((StEndLoop) skip).labelToEnd == null;
	}

	private ExPrePst countUpdate(Stmt body)
	{
		if (body instanceof StBlock && plainBlock((StBlock) body))
			body = ((StBlock) body).stmts;

		if (!(body instanceof StExpr) || body.nextStmt != null || !(((StExpr) body).ex instanceof ExPrePst))
			return null;

		ExPrePst update = (ExPrePst) ((StExpr) body).ex;

		if (update.op != (Ops.S_PFX << 16 | Ops.P_INC) && update.op != (Ops.S_PFX << 16 | Ops.P_DEC))
			return null;

		if (!(update.ex instanceof ExVar) || !((ExVar) update.ex).isFrameOperand(StdTypes.T_INT) || ((ExVar) update.ex).addressTaken())
			return null;

		AccVar count = update.ex.getDestVar();
		return count == loop.counter || count == loop.bound ? null : update;
	}

	// A nonmatching element must go straight to the loop update. After a match
	// the body can change any operand, so reload them on every entry.
	static void scan(StFor stmt, StIf branch, Instruction match, boolean taken, Context ctx)
	{
		if (branch.faStmt != null || !(branch.cond instanceof ExBin))
			return;

		ExBin test = (ExBin) branch.cond;

		if (taken)
		{
			if (test.op != (Ops.S_CMP << 16 | Ops.C_EQ) || branch.nextStmt != null)
				return;
		}
		else if (test.op != (Ops.S_CMP << 16 | Ops.C_NE) || !continues(branch.trStmt))
			return;

		Vectorizer scan = new Vectorizer(ctx);
		Expr key = test.ri;
		while (key instanceof ExEnc || key instanceof ExUna)
			key = key instanceof ExEnc ? ((ExEnc) key).ex : ((ExUna) key).ex;

		if (!scan.constant(key) || test.ri.calcConstantType(ctx) != StdTypes.T_INT)
			return;

		Expr access = test.le;
		while (access instanceof ExEnc && (((ExEnc) access).convertTo == null || access.isIntType()))
			access = ((ExEnc) access).ex;

		if (!(access instanceof ExDeArray) || access.baseType != StdTypes.T_BYTE && access.baseType != StdTypes.T_CHAR && access.baseType != StdTypes.T_INT)
			return;

		int value = test.ri.getConstIntValue(ctx);

		if (access.baseType == StdTypes.T_BYTE && value != (byte) value || access.baseType == StdTypes.T_CHAR && value != (char) value)
			return;

		ExDeArray element = (ExDeArray) access;
		AccVar counter = ((StVrbl) stmt.init).varList;

		if (!(element.le instanceof ExVar) || !((ExVar) element.le).isFrameReference() || element.le.arrDim != 1 || !index(element.ind, counter))
			return;

		scan.loop.counter = counter;
		scan.loop.source = element.le.getDestVar();

		if (!scan.bound(((ExBin) stmt.cond).ri))
			return;

		// A scalar equality match falls through here. A continue already jumps to the update.
		if (taken)
		{
			ctx.arch.genJmp(match);

			ExPrePst update = scan.countUpdate(branch.trStmt);

			if (update != null)
			{
				stmt.scanDest = ctx.arch.genArrayCount(scan.loop, update.ex.getDestVar(), (update.op & 0xFFFF) == Ops.P_DEC, value, stmt.breakDest, stmt.scanDest);
				return;
			}
		}

		stmt.scanDest = ctx.arch.genArrayScan(scan.loop.source, counter, scan.loop.arrayLength ? null : scan.loop.bound,
				scan.loop.boundValue, value, match, stmt.breakDest, stmt.scanDest);
	}

	// dest[destPos + i] = src[srcPos + i] with unchanged array, position and length parameters.
	private static boolean primitiveCopy(Stmt body, Vrbl counter, Expr length, Context ctx)
	{
		if (!(body instanceof StExpr) || body.nextStmt != null || !(((StExpr) body).ex instanceof ExBin) || !copyParameter(length))
			return false;

		ExBin store = (ExBin) ((StExpr) body).ex;

		if (store.op >>> 16 != Ops.S_ASN || !(store.le instanceof ExDeArray) || !(store.ri instanceof ExDeArray) ||
				store.le.baseType <= 0 || store.le.baseType != store.ri.baseType)
			return false;

		ExDeArray src = (ExDeArray) store.ri, dest = (ExDeArray) store.le;
		AccVar srcPos = copyPosition(src, counter), destPos = copyPosition(dest, counter);

		if (srcPos == null || destPos == null)
			return false;

		VectorLoop loop = new VectorLoop();
		loop.counter = counter;
		loop.source = src.le.getDestVar();
		loop.destination = dest.le.getDestVar();
		loop.bound = length.getDestVar();
		loop.elementSize = TypeRef.getMinSize(src.baseType);
		ctx.arch.genPrimitiveCopy(loop, srcPos, destPos);
		return true;
	}

	private static boolean copyParameter(Expr value)
	{
		return value instanceof ExVar && ((ExVar) value).isFrameOperand(StdTypes.T_INT) &&
				value.getDestVar() instanceof Param && !((ExVar) value).addressTaken();
	}

	private static AccVar copyPosition(ExDeArray element, Vrbl counter)
	{
		if (!(element.le instanceof ExVar) || !((ExVar) element.le).isFrameReference() || element.le.arrDim != 1 ||
				!(element.le.getDestVar() instanceof Param) || !(element.ind instanceof ExBin))
			return null;

		ExBin position = (ExBin) element.ind;

		if (position.op != (Ops.S_ARI << 16 | Ops.A_PLUS) || !copyParameter(position.le) || !index(position.ri, counter))
			return null;

		return position.le.getDestVar();
	}

	private static boolean index(Expr value, AccVar counter)
	{
		return value instanceof ExVar && ((ExVar) value).isFrameOperand(StdTypes.T_INT) && value.getDestVar() == counter;
	}

	boolean bound(Expr value)
	{
		if (!value.isIntType())
			return false;

		if (constant(value))
		{
			loop.boundValue = value.getConstIntValue(ctx);
			return loop.boundValue > 0;
		}

		if (value instanceof ExVar && ((ExVar) value).isFrameOperand(StdTypes.T_INT) && !((ExVar) value).addressTaken())
		{
			loop.bound = value.getDestVar();
			return loop.bound != loop.counter;
		}

		if (!(value instanceof ExDeRef))
			return false;

		ExDeRef length = (ExDeRef) value;

		if (!(length.le instanceof ExVar) || !((ExVar) length.le).isFrameReference() || length.le.arrDim != 1 || !(length.ri instanceof ExVar))
			return false;

		AccVar field = length.ri.getDestVar();

		if (field == null || field.owner != ctx.rteSArray || !field.name.equals("length") || (field.modifier & (Modifier.M_STAT | Modifier.M_VOLAT)) != 0)
			return false;

		loop.arrayLength = true;
		loop.bound = length.le.getDestVar();
		return loop.bound == loop.source || loop.bound == loop.destination || loop.source2 != null && loop.bound == loop.source2;
	}

	private boolean body(Stmt first)
	{
		Stmt last = first;
		while (last.nextStmt != null)
			last = last.nextStmt;

		if (!(last instanceof StExpr) || !(((StExpr) last).ex instanceof ExBin))
			return false;

		ExBin store = (ExBin) ((StExpr) last).ex;

		if (!(store.le instanceof ExDeArray))
			return false;

		type = store.le.baseType;

		if (type != StdTypes.T_INT && type != StdTypes.T_CHAR && type != StdTypes.T_FLT)
			return false;

		loop.floating = type == StdTypes.T_FLT;
		int kind = store.op >>> 16, op = store.op & 0xFFFF;

		if (kind != Ops.S_ASN && (!loop.floating || kind != Ops.S_ASNARI || !floatArithmetic(op)))
			return false;

		loop.elementSize = type == StdTypes.T_CHAR ? 2 : 4;
		loop.destination = array((ExDeArray) store.le);

		if (loop.destination == null)
			return false;

		for (Stmt stmt = first; stmt != last; stmt = stmt.nextStmt)
		{
			if (stmt instanceof StVrbl)
			{
				StVrbl declaration = (StVrbl) stmt;
				Vrbl local = declaration.varList;

				if (declaration.varCount != 1 || count == locals.length || local.init == null || local.addressTaken)
					return false;

				if (loop.floating ? local.type.baseType != StdTypes.T_FLT || local.type.arrDim != 0 : !local.type.isIntType())
					return false;

				VectorOp init = expression(local.init, 0);

				if (init == null)
					return false;

				locals[count] = local;
				values[count++] = init;
			}
			else if (!(stmt instanceof StIf) || !conditional((StIf) stmt))
				return false;
		}

		loop.result = expression(store.ri, 0);

		if (kind == Ops.S_ASNARI && loop.result != null)
		{
			VectorOp left = expression(store.le, 0);

			if (left == null)
				return false;

			loop.result = new VectorOp(op, left, loop.result);
		}

		return loop.source != null && loop.result != null && fits(loop.result, 0);
	}

	// Count repeated uses too. A short chain of local declarations can
	// otherwise expand exponentially in a backend without shared subtrees.
	private boolean fits(VectorOp value, int depth)
	{
		if (++nodes > 64 || depth > 16)
			return false;

		return value.left == null || fits(value.left, depth + 1) && fits(value.right, depth + 1);
	}

	private AccVar array(ExDeArray element)
	{
		if (!(element.le instanceof ExVar) || !((ExVar) element.le).isFrameReference() || element.le.arrDim != 1 ||
				element.le.baseType != type || !index(element.ind, loop.counter))
			return null;

		return element.le.getDestVar();
	}

	boolean constant(Expr value)
	{
		return value instanceof ExVal && value.calcConstantType(ctx) == StdTypes.T_INT || value instanceof ExVar && ((ExVar) value).isIntConstant();
	}

	private VectorOp literal(int number)
	{
		VectorOp value = new VectorOp(VectorOp.CONST, null, null);
		value.value = number;
		return value;
	}

	private int local(Expr value)
	{
		if (!(value instanceof ExVar))
			return -1;

		for (int i = 0; i < count; i++)
			if (value.getDestVar() == locals[i])
				return i;

		return -1;
	}

	// Strict comparisons keep the original lane on equality or unordered input.
	private boolean clip(StIf branch, int previous, VectorOp limit)
	{
		if (!(branch.cond instanceof ExBin))
			return false;

		ExBin test = (ExBin) branch.cond;
		int slot = local(test.le);

		if (slot < 0 || test.op != (Ops.S_CMP << 16 | Ops.C_GT) && test.op != (Ops.S_CMP << 16 | Ops.C_LW))
			return false;

		Stmt body = branch.trStmt;

		if (body instanceof StBlock && plainBlock((StBlock) body))
			body = ((StBlock) body).stmts;

		if (!(body instanceof StExpr) || body.nextStmt != null || !(((StExpr) body).ex instanceof ExBin))
			return false;

		ExBin update = (ExBin) ((StExpr) body).ex;

		if (update.op >>> 16 != Ops.S_ASN || local(update.le) != slot || !floatConstant(test.ri) || !floatConstant(update.ri))
			return false;

		int edge = test.ri.getConstIntValue(ctx);

		if (edge != update.ri.getConstIntValue(ctx) || (edge & 0x7FFFFFFF) > 0x7F800000)
			return false;

		int op = test.op == (Ops.S_CMP << 16 | Ops.C_GT) ? VectorOp.MIN : VectorOp.MAX;

		// An else-if may run unconditionally only if it cannot change the first replacement.
		if (limit != null && (slot != previous || branch.faStmt != null ||
				ctx.arch.real.compareConstFloat(limit.value, edge, test.op & 0xFFFF) != 0))
			return false;

		VectorOp replacement = literal(edge);
		values[slot] = new VectorOp(op, values[slot], replacement);
		return branch.faStmt == null || branch.faStmt instanceof StIf && clip((StIf) branch.faStmt, slot, replacement);
	}

	private boolean floatConstant(Expr value)
	{
		if (value.arrDim != 0 || value.baseType != StdTypes.T_FLT)
			return false;

		Expr operand = value;
		while (operand instanceof ExEnc || operand instanceof ExUna)
			operand = operand instanceof ExEnc ? ((ExEnc) operand).ex : ((ExUna) operand).ex;

		return constant(operand) && value.calcConstantType(ctx) == StdTypes.T_INT;
	}

	private boolean floatArithmetic(int op)
	{
		return op == Ops.A_PLUS || op == Ops.A_MINUS || op == Ops.A_MUL || op == Ops.A_DIV;
	}

	private boolean conditional(StIf branch)
	{
		if (loop.floating)
			return clip(branch, -1, null);

		// A zero update is the identity for addition, subtraction and xor.
		if (type != StdTypes.T_CHAR || branch.faStmt != null || !(branch.trStmt instanceof StExpr) || !(((StExpr) branch.trStmt).ex instanceof ExBin))
			return false;

		ExBin update = (ExBin) ((StExpr) branch.trStmt).ex;
		int slot = local(update.le), op = update.op & 0xFFFF;

		if (slot < 0 || values[slot].op != VectorOp.LOAD || update.op >>> 16 != Ops.S_ASNARI ||
				op != Ops.A_PLUS && op != Ops.A_MINUS && op != Ops.A_XOR || !constant(update.ri) || !update.ri.isIntType())
			return false;

		VectorOp mask = mask(branch.cond, slot, 0);

		if (mask == null)
			return false;

		VectorOp delta = new VectorOp(Ops.A_AND, mask, literal(update.ri.getConstIntValue(ctx)));
		values[slot] = new VectorOp(op, values[slot], delta);
		return true;
	}

	private VectorOp mask(Expr test, int slot, int depth)
	{
		if (!(test instanceof ExBin) || depth > 4)
			return null;

		ExBin comparison = (ExBin) test;

		if (comparison.op == (Ops.S_LOG << 16 | Ops.L_AND))
		{
			VectorOp left = mask(comparison.le, slot, depth + 1);
			VectorOp right = mask(comparison.ri, slot, depth + 1);
			return left == null || right == null ? null : new VectorOp(Ops.A_AND, left, right);
		}

		if (comparison.op >>> 16 != Ops.S_CMP || local(comparison.le) != slot)
			return null;

		VectorOp limit = expression(comparison.ri, 0);

		if (limit == null || limit.op != VectorOp.CONST || limit.value < 0 || limit.value > 65535)
			return null;

		int op = comparison.op & 0xFFFF;

		if (op == Ops.C_GE || op == Ops.C_LE)
		{
			int edge = limit.value + (op == Ops.C_GE ? -1 : 1);

			if (edge < 0 || edge > 65535)
				return literal(-1);

			limit = literal(edge);
		}

		if (op == Ops.C_GT || op == Ops.C_GE)
			return new VectorOp(Ops.C_GT, values[slot], limit);

		if (op == Ops.C_LW || op == Ops.C_LE)
			return new VectorOp(Ops.C_GT, limit, values[slot]);

		return null;
	}

	private VectorOp expression(Expr value, int depth)
	{
		if (depth > 16 || value.arrDim != 0)
			return null;

		if (loop.floating ? value.baseType != StdTypes.T_FLT : value.baseType != StdTypes.T_INT && value.baseType != StdTypes.T_CHAR)
			return null;

		if (loop.floating ? floatConstant(value) : constant(value))
			return literal(value.getConstIntValue(ctx));

		if (value instanceof ExEnc && (value.isIntType() || type == StdTypes.T_CHAR || loop.floating) && ((ExEnc) value).ex != null)
			return expression(((ExEnc) value).ex, depth + 1);

		if (value instanceof ExVar)
		{
			int slot = local(value);

			if (slot < 0)
				return null;

			// Expanding a float local twice could read two different values for a single array load.
			if (loop.floating && values[slot].op != VectorOp.CONST)
			{
				if ((usedLocals & 1 << slot) != 0)
					return null;

				usedLocals |= 1 << slot;
			}

			return values[slot];
		}

		if (value instanceof ExDeArray)
		{
			AccVar source = array((ExDeArray) value);

			if (source == null)
				return null;

			if (loop.source == null || loop.source == source)
			{
				loop.source = source;
				return new VectorOp(VectorOp.LOAD, null, null);
			}

			if (!loop.floating || loop.source2 != null && loop.source2 != source)
				return null;

			loop.source2 = source;
			VectorOp load = new VectorOp(VectorOp.LOAD, null, null);
			load.value = 1;
			return load;
		}

		if (value instanceof ExDeRef && type == StdTypes.T_CHAR && value.baseType == StdTypes.T_CHAR && loop.source == null)
		{
			ExDeRef access = (ExDeRef) value;

			if (!(access.le instanceof ExVar) || !((ExVar) access.le).isFrameReference() || access.le.arrDim != 0 ||
					!(access.ri instanceof ExCall) || !VectorAccessor.load(access, loop, ctx))
				return null;

			loop.source = access.le.getDestVar();
			return new VectorOp(VectorOp.LOAD, null, null);
		}

		if (!(value instanceof ExBin) || !loop.floating && !value.isIntType())
			return null;

		ExBin binary = (ExBin) value;
		int kind = binary.op >>> 16, op = binary.op & 0xFFFF;

		if (kind == Ops.S_BSH)
		{
			// Only low bits survive a char store. Right shifts can pull
			// discarded high bits back into the result.
			if (type == StdTypes.T_CHAR || !constant(binary.ri) || !binary.ri.isIntType())
				return null;

			VectorOp left = expression(binary.le, depth + 1);
			return left == null ? null : new VectorOp(op, left, literal(binary.ri.getConstIntValue(ctx) & 31));
		}

		if (kind != Ops.S_ARI)
			return null;

		if (loop.floating ? !floatArithmetic(op) : op != Ops.A_PLUS && op != Ops.A_MINUS && op != Ops.A_MUL && op != Ops.A_AND && op != Ops.A_OR && op != Ops.A_XOR)
			return null;

		VectorOp left = expression(binary.le, depth + 1);
		VectorOp right = expression(binary.ri, depth + 1);
		return left == null || right == null ? null : new VectorOp(op, left, right);
	}
}
