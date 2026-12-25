/*
 * Copyright (C) 2026 Konloch
 *
 * This file is part of the Jaxon project.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package sjc.frontend.sjava;

import sjc.compbase.*;
import sjc.output.SharedLibrary;

/**
 * @author Konloch
 * @date 12/20/2026
 */
class LibraryAddress extends LibraryLastUse
{
	private StLoop loop;
	private VrblList written;

	private static class Method
	{
		Mthd method;
		Method next;
	}

	// Follow helper calls once per loop. A helper can hide a managed
	// address in a scalar result or store it outside the caller.
	static class Calls extends LibraryLastUse
	{
		private Method visited;
		private Context ctx;

		boolean safe(Mthd method, Context ctx)
		{
			this.ctx = ctx;

			if (method == null || !LibraryArena.virtual(method) || (method.owner.marker & Marks.K_CALLBACK) != 0)
				return body(method);

			boolean concrete = !(method.owner instanceof Intf) && (method.modifier & Modifier.M_ABSTR) == 0;

			if (concrete && !body(method))
				return false;

			for (UnitList entry = ((SharedLibrary) ctx.imgOut).units; entry != null; entry = entry.next)
			{
				Mthd target = LibraryDispatch.override(entry.unit, method, ctx);

				if (target == null)
					continue;

				if (!body(target))
					return false;

				concrete = true;
			}

			return concrete;
		}

		private boolean body(Mthd method)
		{
			if (!(method instanceof JMthd) || ((JMthd) method).block == null)
				return true;

			for (Method item = visited; item != null; item = item.next)
				if (item.method == method)
					return true;

			Method entry = new Method();
			entry.method = method;
			entry.next = visited;
			visited = entry;
			block(((JMthd) method).block.stmts);
			return !unknown;
		}

		@Override
		protected void expression(Expr value)
		{
			if (unknown)
				return;

			if (value instanceof ExCall && ((ExCall) value).magicType == Magic.M_CST2REF)
				unknown = true;
			else if (value instanceof ExAbsCall && !safe(((ExAbsCall) value).dest, ctx))
				unknown = true;
			else
				super.expression(value);
		}
	}

	static boolean forward(Expr value)
	{
		if (!(value instanceof ExCall))
			return false;

		ExCall call = (ExCall) value;

		if (call.magicType == Magic.M_CST2REF)
			return true;

		return call.par != null && call.arrDim == 0 && (call.baseType == StdTypes.T_LONG || call.baseType == StdTypes.T_INT) &&
				LibraryAddressFlow.forward(call);
	}

	// A zero initializer alone does not prove what reaches the loop. An
	// enclosing loop can also carry a later assignment back to this entry.
	static boolean track(StLoop loop, LibraryIteration iteration, Context ctx, JMthd method)
	{
		LibraryAddress scan = new LibraryAddress();
		scan.loop = loop;
		scan.block(method.block.stmts);
		return !scan.unknown && LibraryAddressFlow.track(loop, iteration, ctx, scan);
	}

	boolean zero(AccVar var)
	{
		if (!(var instanceof Vrbl) || ((Vrbl) var).init == null || !((Vrbl) var).init.isConstZero())
			return false;

		for (VrblList item = written; item != null; item = item.next)
			if (item.vrbl == var)
				return false;

		return true;
	}

	@Override
	protected void statement(Stmt stmt)
	{
		if (stmt != loop)
			super.statement(stmt);
	}

	static Expr target(ExPrePst operation)
	{
		Expr target = operation.ex;
		while (target instanceof ExEnc && ((ExEnc) target).convertTo == null)
			target = ((ExEnc) target).ex;

		return target;
	}

	@Override
	protected void expression(Expr value)
	{
		Expr target = null;

		if (value instanceof ExBin)
		{
			ExBin operation = (ExBin) value;
			int type = operation.op >>> 16;

			if (type == Ops.S_ASN || type == Ops.S_ASNARI || type == Ops.S_ASNBSH)
				target = operation.referenceTarget();
		}
		else if (value instanceof ExPrePst)
			target = target((ExPrePst) value);

		if (target != null && target.getDestVar() instanceof Vrbl)
		{
			VrblList item = new VrblList((Vrbl) target.getDestVar());
			item.next = written;
			written = item;
		}

		super.expression(value);
	}
}
