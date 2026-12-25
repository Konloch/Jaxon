package sjc.frontend.sjava;

import sjc.backend.Instruction;
import sjc.backend.VectorLoop;
import sjc.backend.VectorOp;
import sjc.compbase.*;

/**
 * Keep the accumulator in a register between matches. Only a checked
 * append and reset can continue without retesting the loop operands.
 */
class ScanReduction
{
	private StFor stmt;
	private VectorLoop loop;
	private AccVar element, state;
	private int key;

	static boolean generate(StFor stmt, Stmt body, Vectorizer map, VectorLoop loop, Context ctx)
	{
		if (!(body.nextStmt instanceof StIf) || body.nextStmt.nextStmt != null)
			return false;

		StVrbl declaration = (StVrbl) body;
		Vrbl local = declaration.varList;
		StIf branch = (StIf) body.nextStmt;

		if (declaration.varCount != 1 || !local.type.isIntType() || local.addressTaken || !(branch.cond instanceof ExBin) || branch.faStmt == null)
			return false;

		Expr access = local.init;
		while (access instanceof ExEnc && (access.isIntType() || ((ExEnc) access).convertTo == null))
			access = ((ExEnc) access).ex;

		if (!(access instanceof ExDeArray) || access.baseType != StdTypes.T_BYTE && access.baseType != StdTypes.T_CHAR && access.baseType != StdTypes.T_INT)
			return false;

		ExDeArray load = (ExDeArray) access;

		if (!(load.le instanceof ExVar) || !((ExVar) load.le).isFrameReference() || load.le.arrDim != 1 || !operand(load.ind, loop.counter))
			return false;

		ExBin test = (ExBin) branch.cond;
		Expr constant = test.ri;
		while (constant instanceof ExEnc && constant.isIntType())
			constant = ((ExEnc) constant).ex;

		if (test.op != (Ops.S_CMP << 16 | Ops.C_EQ) || !operand(test.le, local) || !map.constant(constant) ||
				!test.ri.isIntType() || test.ri.calcConstantType(ctx) != StdTypes.T_INT)
			return false;

		Stmt update = branch.faStmt;

		if (update instanceof StBlock && !(update instanceof StTryCaFi) && ((StBlock) update).frameOffset == 0 && ((StBlock) update).poolOffset == 0)
			update = ((StBlock) update).stmts;

		if (!(update instanceof StExpr) || update.nextStmt != null || !(((StExpr) update).ex instanceof ExBin))
			return false;

		ExBin store = (ExBin) ((StExpr) update).ex;

		if (store.op >>> 16 != Ops.S_ASN || !(store.le instanceof ExVar) || !((ExVar) store.le).isFrameOperand(StdTypes.T_INT) ||
				((ExVar) store.le).addressTaken() || store.le.getDestVar() == local || store.le.getDestVar() == loop.counter)
			return false;

		ScanReduction scan = new ScanReduction();
		scan.stmt = stmt;
		scan.loop = loop;
		scan.element = local;
		scan.state = store.le.getDestVar();
		scan.key = test.ri.getConstIntValue(ctx);

		if (!scan.expression(store.ri, map, ctx))
			return false;

		loop.source = load.le.getDestVar();

		if (map.bound(((ExBin) stmt.cond).ri) && loop.bound != scan.state)
		{
			scan.append(branch.trStmt, map, ctx);
			branch.reduction = scan;
		}

		return true;
	}

	private void append(Stmt body, Vectorizer map, Context ctx)
	{
		if (!(body instanceof StBlock) || body instanceof StTryCaFi || ((StBlock) body).frameOffset != 0 || ((StBlock) body).poolOffset != 0)
			return;

		Stmt first = ((StBlock) body).stmts;

		if (!(first instanceof StExpr) || !(((StExpr) first).ex instanceof ExBin) || !(first.nextStmt instanceof StExpr) ||
				!(((StExpr) first.nextStmt).ex instanceof ExBin) || first.nextStmt.nextStmt != null)
			return;

		ExBin store = (ExBin) ((StExpr) first).ex;
		ExBin reset = (ExBin) ((StExpr) first.nextStmt).ex;

		if (store.op >>> 16 != Ops.S_ASN || !(store.le instanceof ExDeArray) || !store.le.isIntType() || !operand(store.ri, state) ||
				reset.op >>> 16 != Ops.S_ASN || !operand(reset.le, state) || !map.constant(reset.ri) || !reset.ri.isIntType())
			return;

		ExDeArray array = (ExDeArray) store.le;

		if (!(array.le instanceof ExVar) || !((ExVar) array.le).isFrameReference() || array.le.arrDim != 1 || !(array.ind instanceof ExPrePst))
			return;

		ExPrePst index = (ExPrePst) array.ind;

		if (index.pre || index.op != (Ops.S_PFX << 16 | Ops.P_INC) || !(index.ex instanceof ExVar) ||
				!((ExVar) index.ex).isFrameOperand(StdTypes.T_INT) || ((ExVar) index.ex).addressTaken())
			return;

		AccVar position = index.ex.getDestVar();

		if (position == state || position == element || position == loop.counter || position == loop.bound)
			return;

		loop.destination = array.le.getDestVar();
		loop.position = position;
		loop.reset = reset.ri.getConstIntValue(ctx);
	}

	private static boolean operand(Expr value, AccVar var)
	{
		return value instanceof ExVar && ((ExVar) value).isFrameOperand(StdTypes.T_INT) && value.getDestVar() == var;
	}

	private boolean expression(Expr value, Vectorizer map, Context ctx)
	{
		VectorOp result = null;
		boolean used = false;
		int count = 0;
		while (value instanceof ExBin && value.isIntType() && count++ < 8)
		{
			ExBin binary = (ExBin) value;
			int op = binary.op & 0xFFFF;

			if (binary.op >>> 16 != Ops.S_ARI || op != Ops.A_MUL && op != Ops.A_PLUS && op != Ops.A_MINUS && op != Ops.A_XOR)
				return false;

			Expr right = binary.ri;
			while (right instanceof ExEnc && right.isIntType())
				right = ((ExEnc) right).ex;

			VectorOp source;

			if (operand(right, element))
			{
				source = new VectorOp(VectorOp.LOAD, null, null);
				used = true;
			}
			else if (map.constant(right) && binary.ri.isIntType() && binary.ri.calcConstantType(ctx) == StdTypes.T_INT)
			{
				source = new VectorOp(VectorOp.CONST, null, null);
				source.value = binary.ri.getConstIntValue(ctx);
			}
			else
				return false;

			result = new VectorOp(op, result, source);
			value = binary.le;
		}

		if (!used || !operand(value, state))
			return false;

		loop.result = result;
		return true;
	}

	void generate(Instruction match, Context ctx)
	{
		stmt.scanDest = ctx.arch.genScanReduction(loop, element, state, key, match, stmt.breakDest, stmt.scanDest);
	}
}
