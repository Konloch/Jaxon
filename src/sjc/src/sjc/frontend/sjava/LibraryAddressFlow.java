/*
 * Copyright (C) 2026 Konloch
 *
 * This file is part of the Jaxon project.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package sjc.frontend.sjava;

import sjc.compbase.*;
import sjc.frontend.ExVal;

/**
 * @author Konloch
 * @date 12/20/2026
 */
class LibraryAddressFlow extends LibraryLastUse
{
	private static final int ADDRESS = 1;
	private static final int ZERO = 2;
	private static final int OTHER = 4;

	private static class Slot
	{
		AccVar var;
		int values;
		boolean root;
		Slot next;
	}

	private static class Summary
	{
		JMthd method;
		int result;
		Summary next;
	}

	private Slot slots;
	private Summary methods;
	private Summary current;
	private LibraryAddress caller;
	private StLoop loop;
	private boolean changed;

	// Join all assignments, arguments and return paths to a fixed point.
	// A recursive edge reads the last result instead of recursing into the
	// callee. Only an unchanged address or zero is a valid caller root.
	static boolean forward(ExCall call)
	{
		LibraryAddressFlow scan = new LibraryAddressFlow();
		Summary entry = scan.summary(call);

		if (entry == null)
			return false;

		for (Param param = entry.method.param; param != null; param = param.nextParam)
			scan.assign(param, OTHER);

		return scan.solve() && (entry.result & ADDRESS) != 0 && (entry.result & OTHER) == 0;
	}

	static boolean track(StLoop loop, LibraryIteration iteration, Context ctx, LibraryAddress caller)
	{
		LibraryAddressFlow scan = new LibraryAddressFlow();
		scan.caller = caller;
		scan.loop = loop;

		if (!scan.solve())
			return false;

		int type = ctx.arch.relocBytes == 8 ? StdTypes.T_LONG : StdTypes.T_INT;
		for (Slot item = scan.slots; item != null; item = item.next)
		{
			if (!item.root || (item.values & ADDRESS) == 0)
				continue;

			if ((item.values & OTHER) != 0 || !(item.var instanceof Vrbl) || item.var.relOff == AccVar.INV_RELOFF ||
					item.var.type.getRegType(ctx) != type)
				return false;

			iteration.address((Vrbl) item.var);
		}

		return true;
	}

	private boolean solve()
	{
		do
		{
			changed = false;

			if (loop != null)
			{
				current = null;
				statement(loop);

				if (unknown)
					return false;
			}

			for (Summary item = methods; item != null; item = item.next)
			{
				current = item;
				block(item.method.block.stmts);

				if (unknown)
					return false;
			}
		}
		while (changed);

		return true;
	}

	private Summary summary(ExCall call)
	{
		if (call.magicType != 0 || call.forwardTarget != null || !(call.dest instanceof JMthd) ||
				(call.dest.modifier & (Modifier.M_STAT | Modifier.M_NAT)) != Modifier.M_STAT || ((JMthd) call.dest).block == null)
		{
			unknown = true;
			return null;
		}

		for (Summary item = methods; item != null; item = item.next)
			if (item.method == call.dest)
				return item;

		Summary entry = new Summary();
		entry.method = (JMthd) call.dest;
		entry.next = methods;
		methods = entry;
		changed = true;
		return entry;
	}

	private Slot slot(AccVar var, boolean root)
	{
		for (Slot item = slots; item != null; item = item.next)
			if (item.var == var)
				return item;

		Slot entry = new Slot();
		entry.var = var;

		if (root && current == null && caller != null)
		{
			entry.root = true;
			entry.values = caller.zero(var) ? ZERO : OTHER;
		}

		entry.next = slots;
		slots = entry;
		return entry;
	}

	private boolean local(AccVar var)
	{
		return var != null && !var.captured && (var.location == AccVar.L_LOCAL || var.location == AccVar.L_PARAM) &&
				!(var instanceof Vrbl && ((Vrbl) var).addressTaken) && !(var instanceof Param && ((Param) var).addressTaken);
	}

	private void assign(AccVar var, int values)
	{
		if (!local(var))
		{
			if (current != null || caller == null || (values & ADDRESS) != 0)
				unknown = true;

			return;
		}

		Slot target = slot(var, true);

		if ((values & ~target.values) != 0)
		{
			target.values |= values;
			changed = true;
		}
	}

	@Override
	protected void statement(Stmt stmt)
	{
		if (unknown)
			return;

		if (stmt instanceof StVrbl)
		{
			StVrbl declaration = (StVrbl) stmt;
			Vrbl var = declaration.varList;
			for (int i = 0; i < declaration.varCount; i++, var = var.nextVrbl)
			{
				// Only declarations in the body expire on each back edge.
				if (!(loop instanceof StFor) || stmt != ((StFor) loop).init)
					slot(var, false);

				if (var.init != null)
					assign(var, value(var.init));
			}
		}
		else if (stmt instanceof StExpr)
			value(((StExpr) stmt).ex);
		else if (stmt instanceof StReturn && current != null)
		{
			int result = value(((StReturn) stmt).retVal);

			if ((result & ~current.result) != 0)
			{
				current.result |= result;
				changed = true;
			}
		}
		else
			super.statement(stmt);
	}

	@Override
	protected void expression(Expr expr)
	{
		if (expr != null && !unknown && (value(expr) & ADDRESS) != 0)
			unknown = true;
	}

	private int invoke(ExCall call)
	{
		if (call.magicType == Magic.M_CST2REF)
		{
			expression(call.par.expr);
			return ADDRESS;
		}

		if (call.magicType == Magic.M_CST2OBJ)
		{
			if (!call.id.equals("cast2Obj"))
				unknown = true;
			else
				value(call.par.expr);

			return OTHER;
		}

		// LibraryIteration already checked other calls for hidden conversions.
		// An opaque argument must never carry an address into such a call.
		if (current == null && (call.dest == null || (call.dest.modifier & (Modifier.M_STAT | Modifier.M_NAT)) != Modifier.M_STAT ||
				call.arrDim != 0 || call.baseType != StdTypes.T_LONG && call.baseType != StdTypes.T_INT))
		{
			super.expression(call);
			return OTHER;
		}

		Summary target = summary(call);

		if (target == null)
			return OTHER;

		Param param = target.method.param;
		FilledParam arg = call.par;
		while (param != null && arg != null)
		{
			slot(param, false);
			assign(param, value(arg.expr));
			param = param.nextParam;
			arg = arg.nextParam;
		}

		if (param != null || arg != null)
			unknown = true;

		return target.result;
	}

	private int value(Expr expr)
	{
		if (expr == null || unknown)
			return OTHER;

		if (expr instanceof ExVal)
			return expr.isConstZero() ? ZERO : OTHER;

		if (expr instanceof ExVar)
		{
			AccVar var = expr.getDestVar();

			if (local(var))
				return slot(var, true).values;

			return OTHER;
		}

		if (expr instanceof ExEnc)
		{
			ExEnc enclosed = (ExEnc) expr;

			if (enclosed.convertTo == null || enclosed.baseType == enclosed.ex.baseType)
				return value(enclosed.ex);

			expression(enclosed.ex);
			return OTHER;
		}

		if (expr instanceof ExDeRef && !(expr instanceof ExStrConcat))
		{
			ExDeRef access = (ExDeRef) expr;
			expression(access.le);
			return value(access.ri);
		}

		if (expr instanceof ExCall)
			return invoke((ExCall) expr);

		if (expr instanceof ExChoose)
		{
			ExChoose choice = (ExChoose) expr;
			expression(choice.le);
			return value(choice.ce) | value(choice.ri);
		}

		if (expr instanceof ExBin)
		{
			ExBin operation = (ExBin) expr;
			int type = operation.op >>> 16;

			if (type == Ops.S_ASN && operation.referenceTarget() instanceof ExVar)
			{
				int result = value(operation.ri);
				assign(operation.referenceTarget().getDestVar(), result);
				return result;
			}

			if (type == Ops.S_CMP)
			{
				value(operation.le);
				value(operation.ri);
				return OTHER;
			}

			if (type == Ops.S_ASNARI || type == Ops.S_ASNBSH)
				assign(operation.referenceTarget().getDestVar(), OTHER);
		}
		else if (expr instanceof ExPrePst)
			assign(LibraryAddress.target((ExPrePst) expr).getDestVar(), OTHER);
		else if (current != null && !(expr instanceof ExUna))
			unknown = true;

		super.expression(expr);
		return OTHER;
	}
}
