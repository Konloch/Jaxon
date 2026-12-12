package sjc.frontend.sjava;

import sjc.compbase.*;

// Constraints belong to one candidate. Never use an erased match to resolve a conflict.
class TypeInference
{
	private static final int EXACT = 0, LOWER = 1, UPPER = 2;

	TypeRef[] actuals;
	private TypeParameter[] params;
	private TypeRef[] exact, lower, upper;

	TypeInference(TypeParameter[] params)
	{
		this.params = params;
		exact = new TypeRef[params.length];
		lower = new TypeRef[params.length];
		upper = new TypeRef[params.length];
	}

	TypeRef[] infer(ExAbsCall call, Mthd method, TypeRef receiver, boolean diamond, boolean report, Context ctx)
	{
		actuals = new TypeRef[method.parCnt];
		FilledParam filled = call.par;
		Param param = method.param;
		for (int i = 0; i < actuals.length; i++)
		{
			TypeRef type = param.type;

			if (!diamond && receiver != null)
				type = Generics.member(receiver, method.sourceOwner(), type, ctx);

			actuals[i] = Generics.capture(filled.expr, ctx);

			if (!collect(type, actuals[i], LOWER, ctx))
				return failed(call, method, report, ctx);

			filled = filled.nextParam;
			param = param.nextParam;
		}

		TypeRef target = call.expectedType;

		if (target != null && (target.baseType == TypeRef.T_QID || target.arrDim > 0))
		{
			TypeRef result = diamond ? Generics.self(receiver.qid.unitDest, ctx) : method.retType;

			if (result != null && !collect(result, target, UPPER, ctx))
				return failed(call, method, report, ctx);
		}

		TypeRef[] args = new TypeRef[params.length];
		for (int i = 0; i < params.length; i++)
		{
			TypeRef type = exact[i] == null ? lower[i] : exact[i];

			if (type == null)
			{
				type = Generics.substitute(params[i].bound, params, args, ctx);

				if (!diamond && receiver != null)
					type = Generics.member(receiver, method.sourceOwner(), type, ctx);

				if (upper[i] != null && !Generics.assignable(upper[i], type, ctx))
					type = upper[i];

				if (depends(type))
					return failed(call, method, report, ctx);
			}

			if (lower[i] != null && !Generics.assignable(type, lower[i], ctx) ||
					upper[i] != null && !Generics.assignable(upper[i], type, ctx))
			{
				if (report)
				{
					call.printPos(ctx, diamond ? receiver.qid.unitDest.name : method.name);
					ctx.out.print(" requires ");
					TypeRef expected = exact[i] != null ? exact[i] : upper[i];
					expected.printType(ctx.out);
					ctx.out.print(", found ");
					TypeRef actual = lower[i] != null ? lower[i] : type;
					actual.printType(ctx.out);
				}

				return null;
			}

			args[i] = type;
		}

		if (!Generics.checkBounds(params, args, diamond ? null : receiver, report, ctx))
			return null;

		return args;
	}

	private boolean depends(TypeRef type)
	{
		if (type.param != null && type.param.index < params.length && params[type.param.index] == type.param)
			return true;

		if (type.args != null)
		{
			for (int i = 0; i < type.args.length; i++)
			{
				if (depends(type.args[i]))
					return true;
			}
		}

		return false;
	}

	private boolean collect(TypeRef formal, TypeRef actual, int direction, Context ctx)
	{
		if (actual == null || actual.isNullType() || !depends(formal))
			return true;

		if (actual.arrDim < formal.arrDim)
			return direction == UPPER;

		if (formal.param != null)
		{
			TypeRef type = actual.copy();
			type.arrDim -= formal.arrDim;
			type.wildcard = 0;
			return constrain(formal.param.index, type, direction, ctx);
		}

		if (actual.baseType != TypeRef.T_QID || actual.arrDim != formal.arrDim)
			return false;

		if (actual.arrDim != 0)
		{
			formal = formal.copy();
			formal.arrDim = 0;
			actual = actual.copy();
			actual.arrDim = 0;
		}

		if (direction == UPPER)
			formal = Generics.view(formal, actual.qid.unitDest, ctx);
		else
			actual = Generics.view(actual, formal.qid.unitDest, ctx);

		if (formal == null || actual == null || actual.args == null || formal.args == null)
			return direction == UPPER;

		for (int i = 0; i < formal.args.length; i++)
		{
			TypeRef param = formal.args[i], arg = actual.args[i];
			int constraint = EXACT;

			if (direction == UPPER)
			{
				if (arg.wildcard == TypeRef.WILDCARD)
					continue;

				if (arg.wildcard == TypeRef.EXTENDS)
					constraint = UPPER;
				else if (arg.wildcard == TypeRef.SUPER)
					constraint = LOWER;
			}
			else if (param.wildcard == TypeRef.EXTENDS)
			{
				arg = Generics.upper(arg, ctx);
				constraint = LOWER;
			}
			else if (param.wildcard == TypeRef.SUPER)
			{
				arg = Generics.lower(arg);
				constraint = UPPER;
			}

			if (!collect(param, arg, constraint, ctx))
				return false;
		}

		return true;
	}

	private boolean constrain(int index, TypeRef type, int direction, Context ctx)
	{
		if (direction == EXACT)
		{
			if (exact[index] != null && !Generics.same(exact[index], type))
				return false;

			exact[index] = type;
		}
		else if (direction == LOWER)
		{
			if (lower[index] == null || Generics.assignable(type, lower[index], ctx))
				lower[index] = type;
			else if (!Generics.assignable(lower[index], type, ctx))
				return false;
		}
		else
		{
			if (upper[index] == null || Generics.assignable(upper[index], type, ctx))
				upper[index] = type;
			else if (!Generics.assignable(type, upper[index], ctx))
				return false;
		}

		return true;
	}

	private TypeRef[] failed(ExAbsCall call, Mthd method, boolean report, Context ctx)
	{
		if (report)
		{
			call.printPos(ctx, "cannot infer type arguments for ");
			ctx.out.print(method.name);
			ctx.out.print(", use explicit type arguments or a typed local");
		}

		return null;
	}
}
