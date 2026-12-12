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
	private int conversions;

	CallSignature(Mthd method, Unit unit, int level)
	{
		this.method = method;
		this.unit = unit;
		this.level = level;
	}

	boolean check(ExAbsCall call, boolean allowBaseTypeConv, boolean report, Context ctx)
	{
		Unit owner = method.sourceOwner();
		boolean instance = owner.typeParams != null && (method.modifier & Modifier.M_STAT) == 0;
		boolean baseConv = allowBaseTypeConv && (method.marker & Marks.K_EXPC) == 0;
		TypeRef[] args = call.typeArgs;
		result = method.retType;
		generic = instance || args != null || Generics.genericSignature(method) || method.isConstructor && call.receiver != null &&
				call.receiver.args != null && call.receiver.args.length == 0;

		if (!generic)
		{
			conversions = method.checkParamConversions(call.par, baseConv, ctx);
			return conversions >= 0;
		}

		if (args != null && (method.typeParams == null || args.length != method.typeParams.length))
		{
			if (report)
			{
				call.printPos(ctx, method.name);
				ctx.out.print(" requires ");
				ctx.out.print(method.typeParams == null ? 0 : method.typeParams.length);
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

		boolean raw = instance && receiver.args == null;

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

			if (comparison != TypeRef.C_EQ)
				conversions++;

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
		if (best == null || conversions < best.conversions)
			return this;

		if (conversions > best.conversions)
			return best;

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

		boolean narrower = false;
		Param left = method.param, right = other.method.param;
		for (int i = 0; i < method.parCnt; i++)
		{
			TypeRef a = params == null ? left.type : params[i];
			TypeRef b = other.params == null ? right.type : other.params[i];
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

		return narrower || method.typeParams == null && other.method.typeParams != null;
	}
}
