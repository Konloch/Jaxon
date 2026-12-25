package sjc.frontend.sjava;

import sjc.compbase.*;

/**
 * @author Konloch
 * @date 12/20/2026
 */
class LibraryBorrow
{
	// Parameters of the same helper can escape independently.
	private static class Summary
	{
		Mthd method;
		Param param;
		boolean escapes;
		Caller callers;
		Summary next, pending;
	}

	private static class Caller
	{
		Summary summary;
		Caller next;
	}

	private Summary first, last, current, pending;

	static boolean safe(ExCall call, AccVar var, Context ctx, LibraryBorrow proof)
	{
		Mthd method = call.dest;

		if (call.magicType != 0 || method == null)
			return false;

		// ExDeRef checks the explicit receiver. Permit implicit this or a separate
		// local receiver, but never let an unchecked override consume the owner.
		boolean instance = (method.modifier & Modifier.M_STAT) == 0;

		if (instance && (call.forwardTarget != null || call.outerLevel != 0 || method.isConstructor ||
				call.receiver != null && (!(call.receiver instanceof ExVar) || LibraryLifetime.reference((ExVar) call.receiver, var))))
			return false;

		Param param = method.param;
		for (FilledParam arg = call.par; arg != null; arg = arg.nextParam)
		{
			if (param == null || arg.expr == null)
				return false;

			if (LibraryLifetime.reference(arg.expr, var))
			{
				if (instance || call.forwardTarget != null || !matches(var.type, param.type, ctx))
					return false;

				if (proof == null)
					proof = new LibraryBorrow();

				if (!proof.borrow(method, param, ctx))
					return false;
			}
			else if (!LibraryLifetime.safe(arg.expr, var, ctx, proof))
				return false;

			param = param.nextParam;
		}

		return param == null;
	}

	private static boolean matches(TypeRef source, TypeRef target, Context ctx)
	{
		if (source == null || target == null || source.arrDim != target.arrDim || source.baseType != target.baseType ||
				source.param != null || target.param != null)
			return false;

		if (source.arrDim != 0)
			return source.arrDim == 1 && source.baseType >= StdTypes.T_BYTE && source.baseType <= StdTypes.T_BOOL;

		if (source.baseType != StdTypes.T_QID || source.qid == null || target.qid == null || source.qid.unitDest != target.qid.unitDest)
			return false;

		Unit owner = source.qid.unitDest;

		if (!(owner instanceof Clss) || owner.extsID == null || owner.extsID.unitDest != ctx.langRoot || owner.typeParams != null ||
				(owner.modifier & Modifier.M_STRUCT) != 0 || ((Clss) owner).anonymous || ((Clss) owner).explicitOuter ||
				owner.outerUnit != null && (owner.modifier & Modifier.M_STAT) == 0)
			return false;

		for (Vrbl field = owner.vars; field != null; field = field.nextVrbl)
			if ((field.modifier & Modifier.M_STAT) == 0 && !LibraryConstructor.scalar(field.type))
				return false;

		return true;
	}

	private boolean borrow(Mthd method, Param param, Context ctx)
	{
		if (!(method instanceof JMthd) || method.redirect != null || method.bridgeTarget != null || method.typeParams != null ||
				method.isConstructor || method.linkSymbol != null || method.importModule != null || method.nativeAddress != null ||
				(method.modifier & (Modifier.M_NAT | Modifier.M_ABSTR | Modifier.M_SYNC)) != 0 ||
				(method.marker & (Marks.K_EXPORT | Marks.K_CALLBACK | Marks.K_INTR | Marks.K_NTCB)) != 0 ||
				(method.owner.marker & Marks.K_CALLBACK) != 0 ||
				param.varargs || param.addressTaken || param.captured || param.captureInvalid || param.location != AccVar.L_PARAM)
			return false;

		StBlock block = ((JMthd) method).block;

		if (block == null || block instanceof StTryCaFi)
			return false;

		Summary summary = first;
		while (summary != null && (summary.method != method || summary.param != param))
			summary = summary.next;

		if (summary == null)
		{
			summary = new Summary();
			summary.method = method;
			summary.param = param;

			if (last == null)
				first = summary;
			else
				last.next = summary;

			last = summary;

			if (current == null)
				resolve(summary, ctx);
		}

		if (current != null && !summary.escapes)
		{
			Caller caller = new Caller();
			caller.summary = current;
			caller.next = summary.callers;
			summary.callers = caller;
		}

		return !summary.escapes;
	}

	private void escape(Summary summary)
	{
		if (summary.escapes)
			return;

		summary.escapes = true;
		summary.pending = pending;
		pending = summary;
	}

	private void resolve(Summary start, Context ctx)
	{
		// Calls append their parameters to the list. Read each body once, including cycles.
		for (current = start; current != null; current = current.next)
		{
			StBlock block = ((JMthd) current.method).block;

			if (!LibraryLifetime.safeBlock(block.stmts, current.param, ctx, false, this))
				escape(current);
		}

		// Each escaping parameter notifies its callers once, even across back edges.
		while (pending != null)
		{
			Summary summary = pending;
			pending = summary.pending;

			for (Caller caller = summary.callers; caller != null; caller = caller.next)
				escape(caller.summary);
		}
	}
}
