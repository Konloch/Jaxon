package sjc.frontend.sjava;

import sjc.backend.VectorLoop;
import sjc.compbase.*;
import sjc.frontend.ExVal;

class VectorAccessor
{
	static boolean load(ExDeRef access, VectorLoop loop, Context ctx)
	{
		ExCall call = (ExCall) access.ri;

		if (!(call.dest instanceof JMthd) || call.forwardTarget != null || call.outerLevel != 0 || call.magicType != 0)
			return false;

		if (call.par == null || call.par.nextParam != null || !index(call.par.expr, loop.counter) ||
				!((ExVar) call.par.expr).isFrameOperand(StdTypes.T_INT))
			return false;

		// MethodBridge marks the parent when any subclass overrides this slot.
		JMthd method = (JMthd) call.dest;

		if ((method.modifier & (Modifier.M_STAT | Modifier.M_OVERLD | Modifier.M_ABSTR | Modifier.M_NAT | Modifier.M_SYNC)) != 0 ||
				(method.marker & (Marks.K_NOPT | Marks.K_NINL | Marks.K_INTR | Marks.K_NTCB | Marks.K_EXPORT | Marks.K_PROF | Marks.K_SEPC)) != 0)
			return false;

		if (method.owner != ctx.langString || access.le.qid == null || access.le.qid.unitDest != method.owner ||
				method.param == null || method.param.nextParam != null || !method.param.type.isIntType() ||
				method.retType == null || method.retType.baseType != StdTypes.T_CHAR || method.retType.arrDim != 0 || method.block == null)
			return false;

		Stmt stmt = method.block.stmts;
		AccVar count = null;

		if (stmt instanceof StIf)
		{
			count = limit((StIf) stmt, method);

			if (count == null || count.location != AccVar.L_INSTSCL || !count.type.isIntType())
				return false;

			stmt = stmt.nextStmt;
		}

		if (!(stmt instanceof StReturn) || !(stmt.nextStmt instanceof StRetMissing) || stmt.nextStmt.nextStmt != null)
			return false;

		Expr value = ((StReturn) stmt).retVal;

		if (!(value instanceof ExDeArray))
			return false;

		ExDeArray array = (ExDeArray) value;
		AccVar source = field(array.le, method);

		if (source == null || source.location != AccVar.L_INSTREL || source.type.baseType != StdTypes.T_CHAR ||
				source.type.arrDim != 1 || !index(array.ind, method.param))
			return false;

		loop.sourceOffset = source.relOff;
		loop.countOffset = count == null ? AccVar.INV_RELOFF : count.relOff;
		return true;
	}

	// Only the throwing path may have side effects. The vector guard proves
	// every index is nonnegative and strictly below the receiver's count.
	private static AccVar limit(StIf check, JMthd method)
	{
		if (!(check.trStmt instanceof StThrow) || check.faStmt != null || !(check.cond instanceof ExBin))
			return null;

		ExBin condition = (ExBin) check.cond;

		if (condition.op != (Ops.S_LOG << 16 | Ops.L_OR) || !(condition.le instanceof ExBin) || !(condition.ri instanceof ExBin))
			return null;

		ExBin lower = (ExBin) condition.le;

		if (lower.op != (Ops.S_CMP << 16 | Ops.C_LW) || !index(lower.le, method.param) ||
				!(lower.ri instanceof ExVal) || !lower.ri.isIntType() || ((ExVal) lower.ri).intValue != 0)
			return null;

		ExBin upper = (ExBin) condition.ri;

		if (upper.op != (Ops.S_CMP << 16 | Ops.C_GE) || !index(upper.le, method.param))
			return null;

		return field(upper.ri, method);
	}

	private static boolean index(Expr value, AccVar counter)
	{
		return value instanceof ExVar && ((ExVar) value).dest == counter && ((ExVar) value).outerLevel == 0 && value.isIntType();
	}

	private static AccVar field(Expr value, JMthd method)
	{
		if (value instanceof ExDeRef)
		{
			ExDeRef access = (ExDeRef) value;

			if (!(access.le instanceof ExVar) || !((ExVar) access.le).isThis || ((ExVar) access.le).outerLevel != 0)
				return null;

			value = access.ri;
		}

		if (!(value instanceof ExVar) || ((ExVar) value).outerLevel != 0)
			return null;

		AccVar field = ((ExVar) value).dest;

		if (field == null || field.owner != method.owner || field.relOff == AccVar.INV_RELOFF ||
				field.type.typeSpecial != TypeRef.S_NOSPECIAL || (field.modifier & (Modifier.M_STAT | Modifier.M_VOLAT)) != 0)
			return null;

		return field;
	}
}
