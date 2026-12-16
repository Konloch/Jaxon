package sjc.frontend.sjava;

import sjc.compbase.*;

/**
 * Keeps inferred arguments with the candidate until overload resolution picks a method.
 *
 * @author Konloch
 * @since 12/11/2026
 */
class CallSignature
{
	Mthd method;
	int level;
	boolean generic;
	TypeRef result;
	TypeRef[] diamond, arguments;
	CallSignature next;

	private Unit unit;
	private TypeRef receiver, unchecked;
	private TypeRef[] params;
	private boolean boxing;

	CallSignature(Mthd method, Unit unit, int level)
	{
		this.method = method;
		this.unit = unit;
		this.level = level;
	}

	boolean check(ExAbsCall call, boolean allowBaseTypeConv, boolean report, Context ctx)
	{
		Unit owner = method.sourceOwner();
		boolean instance = (owner.typeParams != null || Generics.genericOwner(owner)) && (method.modifier & Modifier.M_STAT) == 0;
		boolean baseConv = allowBaseTypeConv && (method.marker & Marks.K_EXPC) == 0;
		TypeRef[] args = method.typeParams == null ? null : call.typeArgs;
		result = method.retType;
		generic = instance || args != null || Generics.genericSignature(method) || method.isConstructor && call.receiver != null &&
				call.receiver.args != null && call.receiver.args.length == 0;

		if (!generic)
		{
			int conversions = method.checkParamConversions(call.par, baseConv, ctx);

			if (conversions >= 0 || !baseConv)
				return conversions >= 0;
		}

		if (args != null && args.length != method.typeParams.length)
		{
			if (report)
			{
				call.printPos(ctx, method.name);
				ctx.out.print(" requires ");
				ctx.out.print(method.typeParams.length);
				ctx.out.print(" type arguments, found ");
				ctx.out.print(args.length);
			}

			return false;
		}

		TypeInference inference = null;
		receiver = call.receiver;

		if (method.isConstructor && receiver != null && receiver.args != null && receiver.args.length == 0)
		{
			inference = new TypeInference(receiver.qid.unitDest.typeParams);
			diamond = inference.infer(call, method, receiver, true, report, ctx);

			if (diamond == null)
				return false;

			receiver = receiver.copy();
			receiver.args = diamond;
		}

		if (instance)
		{
			if (receiver == null)
				receiver = Generics.self(unit, ctx);

			receiver = Generics.capture(Generics.view(receiver, owner, ctx), ctx);

			if (receiver == null)
			{
				if (report)
				{
					call.printPos(ctx, "cannot determine type arguments of ");
					ctx.out.print(owner.name);
				}

				return false;
			}
		}

		boolean raw = instance && receiver.args == null && receiver.enclosing == null;

		if (method.typeParams != null && !raw)
		{
			if (args == null)
			{
				inference = new TypeInference(method.typeParams);
				args = inference.infer(call, method, instance ? receiver : null, false, report, ctx);

				if (args == null)
					return false;
			}
			else if (!Generics.checkBounds(method.typeParams, args, instance ? receiver : null, report, ctx))
				return false;
		}

		if (!raw)
			arguments = args;

		if (result != null)
		{
			if (instance)
				result = Generics.member(receiver, owner, result, ctx);

			if (args != null && !raw)
				result = Generics.substitute(result, method.typeParams, args, ctx);
		}

		params = new TypeRef[method.parCnt];
		Param param = method.param;
		FilledParam filled = call.par;
		for (int i = 0; i < params.length; i++)
		{
			TypeRef type = param.type;

			if (instance)
				type = Generics.member(receiver, owner, type, ctx);

			if (args != null && !raw)
				type = Generics.substitute(type, method.typeParams, args, ctx);

			if (raw && !Generics.same(type, param.type))
				unchecked = type;

			params[i] = type;
			TypeRef actual = inference == null ? filled.expr : inference.actuals[i];
			int comparison = actual.compareType(type, true, ctx);
			boolean compatible;

			if (param.type.param != null)
				compatible = Generics.assignable(type, actual, ctx);
			else
				compatible = comparison == TypeRef.C_EQ || comparison == TypeRef.C_OT || baseConv && actual.getBaseTypeConvertionType(type, false) != null;

			if (!compatible && baseConv && Boxing.compatible(actual, type, ctx))
			{
				boxing = true;
				compatible = true;
			}

			if (!compatible)
			{
				if (report)
				{
					filled.expr.printPos(ctx, "");

					if (instance)
					{
						receiver.printType(ctx.out);
						ctx.out.print('.');
					}

					ctx.out.print(method.name);
					ctx.out.print(" requires ");
					type.printType(ctx.out);
					ctx.out.print(", found ");
					filled.expr.printType(ctx.out);

					if (type.param != null && type.param.wildcard == TypeRef.EXTENDS)
						ctx.out.print(" (the actual subtype is unknown)");
				}

				return false;
			}

			filled = filled.nextParam;
			param = param.nextParam;
		}

		return true;
	}

	void warn(ExAbsCall call, Context ctx)
	{
		if (unchecked == null)
		{
			if (params != null)
			{
				FilledParam filled = call.par;
				for (int i = 0; i < params.length; i++)
				{
					SJava.checkUnchecked(params[i], filled.expr, ctx);
					filled = filled.nextParam;
				}
			}

			return;
		}

		call.printPos(ctx, "warning: unchecked call to raw ");
		receiver.printType(ctx.out);
		ctx.out.print('.');
		ctx.out.print(method.name);
		ctx.out.print(" with erased parameter ");
		unchecked.printType(ctx.out);
		ctx.out.println();
	}

	// Keep unrelated candidates until a more specific method supersedes them.
	CallSignature select(CallSignature best, Context ctx)
	{
		if (best == null)
			return this;

		// Widening precedes boxing. Within a phase compare the complete signatures.
		if (boxing != best.boxing)
			return boxing ? best : this;

		for (CallSignature other = best; other != null; other = other.next)
		{
			if (other.moreSpecific(this, ctx))
				return best;
		}

		CallSignature last = this;
		for (CallSignature other = best; other != null; other = other.next)
		{
			if (!moreSpecific(other, ctx))
				last = last.next = other;
		}

		last.next = null;
		return this;
	}

	private boolean moreSpecific(CallSignature other, Context ctx)
	{
		if (other.method.isOverloadedBy(method))
			return true;

		if ((method.modifier & Modifier.M_STAT) != 0 && (other.method.modifier & Modifier.M_STAT) != 0 &&
				method.owner != other.method.owner && other.method.owner.isParent(method.owner, ctx) && method.matches(other.method, ctx))
			return true;

		boolean narrower = false;
		Param left = method.param, right = other.method.param;
		for (int i = 0; i < method.parCnt; i++)
		{
			TypeRef a = specificityType(left.type, i);
			TypeRef b = other.specificityType(right.type, i);
			int comparison = a.compareType(b, true, ctx);

			if (comparison != TypeRef.C_EQ)
			{
				if (comparison != TypeRef.C_OT && a.getBaseTypeConvertionType(b, false) == null)
					return false;

				narrower = true;
			}

			left = left.nextParam;
			right = right.nextParam;
		}

		// Two bounds may declare the same method with covariant returns.
		if (!narrower && ((other.method.owner.modifier & Modifier.M_INDIR) != 0 ||
				(method.owner.modifier & Modifier.M_INDIR) != 0 && (other.method.modifier & Modifier.M_ABSTR) != 0 && !method.isOverloadedBy(other.method)) &&
				method.matches(other.method, ctx) && Generics.assignable(other.result, result, ctx))
			return true;

		return narrower || method.typeParams == null && other.method.typeParams != null;
	}

	private TypeRef specificityType(TypeRef type, int index)
	{
		// A plain method bound determines specificity even when the call supplies a narrower argument.
		if (type.param != null && type.param.mthd == method && type.param.bound.param == null && type.param.bound.args == null && type.param.additional == null)
			return Generics.erase(type);

		return params == null ? type : params[index];
	}
}
