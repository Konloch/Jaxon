/*
 * Copyright (C) 2026 Konloch
 *
 * This file is part of the Jaxon project.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package sjc.backend.wasm;

import java.util.HashMap;
import sjc.backend.ssa.SSADef;
import sjc.compbase.*;
import sjc.osio.TextPrinter;

/**
 * @author Konloch
 * @date 12/17/2026
 */
public class WasmImports
{
	private static class Binding
	{
		String module, symbol;
		Mthd method;
		int index = -1;
		Binding next;
	}

	static class Call
	{
		int offset;
		Binding binding;
		WasmModule.Function target;
		Call next;
	}

	private final HashMap<Mthd, Binding> bindings = new HashMap<>();
	private Binding first;
	private WasmModule.Function current, pending;
	private Call tail;
	int count;

	public void declare(Mthd method, String module, String symbol)
	{
		Binding binding = new Binding();
		binding.module = module;
		binding.symbol = symbol;
		binding.method = method;
		bindings.put(method, binding);
	}

	static int type(TypeRef ref)
	{
		if (ref == null || ref.arrDim != 0)
			return 0;

		switch (ref.baseType)
		{
			case StdTypes.T_BOOL:
			case StdTypes.T_BYTE:
			case StdTypes.T_CHAR:
			case StdTypes.T_SHRT:
			case StdTypes.T_INT:
				return 0x7F;
			case StdTypes.T_LONG:
				return 0x7E;
			case StdTypes.T_FLT:
				return 0x7D;
			case StdTypes.T_DBL:
				return 0x7C;
		}

		return 0;
	}

	private boolean error(TextPrinter out, Mthd method, String message)
	{
		out.print(message);
		method.printNamePar(out);
		out.println();
		return false;
	}

	private boolean compatible(Mthd method, Mthd other)
	{
		if (type(method.retType) != type(other.retType) || method.parCnt != other.parCnt)
			return false;

		Param q = other.param;
		for (Param p = method.param; p != null; p = p.nextParam)
		{
			if (type(p.type) != type(q.type))
				return false;

			q = q.nextParam;
		}

		return true;
	}

	boolean collect(UnitList units, TextPrinter out)
	{
		Binding last = null;
		for (UnitList entry = units; entry != null; entry = entry.next)
		{
			for (Mthd m = entry.unit.mthds; m != null; m = m.nextMthd)
			{
				if ((m.modifier & Modifier.M_NAT) == 0)
					continue;

				Binding binding = bindings.get(m);
				if (binding == null)
					return error(out, m, "WebAssembly native methods require @Import: ");

				if ((m.modifier & Modifier.M_SYNC) != 0 || (m.marker & (Marks.K_EXPORT | Marks.K_INTR | Marks.K_NTCB | Marks.K_FINL)) != 0)
					return error(out, m, "Invalid modifiers for @Import: ");

				if (type(m.retType) == 0 && m.retType.baseType != StdTypes.T_VOID)
					return error(out, m, "WebAssembly imports require a primitive or void result: ");

				for (Param p = m.param; p != null; p = p.nextParam)
					if (type(p.type) == 0)
						return error(out, m, "WebAssembly imports require primitive parameters: ");

				Binding existing = first;
				while (existing != null && (!existing.module.equals(binding.module) || !existing.symbol.equals(binding.symbol)))
					existing = existing.next;

				if (existing != null)
				{
					if (!compatible(m, existing.method))
						return error(out, m, "Incompatible WebAssembly import signatures: ");

					bindings.put(m, existing);
					continue;
				}

				if (last == null)
					first = binding;
				else
					last.next = binding;

				last = binding;
			}
		}

		return true;
	}

	void enter(WasmModule.Function function)
	{
		current = function;
		tail = null;
	}

	// Function imports precede all internal functions, so defer direct calls until
	// the complete set of imports reachable from the module entry points is known.
	private void record(WasmWriter body, WasmModule.Function target, Binding binding)
	{
		body.callBoundary();
		Call call = new Call();
		call.offset = body.size;
		call.target = target;
		call.binding = binding;

		if (tail == null)
			current.calls = call;
		else
			tail.next = call;

		tail = call;
	}

	void direct(WasmWriter body, WasmModule.Function target)
	{
		if (first == null)
			body.instruction(0x10, target.index);
		else
			record(body, target, null);
	}

	private void visit(WasmModule.Function function)
	{
		if (function.reachable)
			return;

		function.reachable = true;
		function.pending = pending;
		pending = function;
	}

	void finish(WasmModule.Function functions, Context context)
	{
		if (first == null)
			return;

		// An indirect call can enter any method with a class descriptor slot.
		for (WasmModule.Function f = functions; f != null; f = f.next)
			if (f.exported || f.method == context.startMthd || f.method.owner == context.rteDynamicRuntime || f.method.relOff != 0)
				visit(f);

		while (pending != null)
		{
			WasmModule.Function f = pending;
			pending = f.pending;

			for (Call call = f.calls; call != null; call = call.next)
				if (call.target != null)
					visit(call.target);
				else
					call.binding.index = 0;
		}

		for (Binding b = first; b != null; b = b.next)
			if (b.index >= 0)
				b.index = count++;

		for (WasmModule.Function f = functions; f != null; f = f.next)
			if (f.calls != null)
				resolve(f);
	}

	private void resolve(WasmModule.Function function)
	{
		WasmWriter source = function.body;
		WasmWriter body = new WasmWriter();
		function.body = body;

		// Keep the table slot of an unreachable method without requiring host bindings.
		if (!function.reachable)
		{
			body.write(0);
			body.write(0);
			body.write(0x0B);
			return;
		}

		int offset = 0;
		for (Call call = function.calls; call != null; call = call.next)
		{
			while (offset < call.offset)
				body.write(source.data[offset++]);

			body.instruction(0x10, call.target == null ? call.binding.index : count + call.target.index);
		}

		while (offset < source.size)
			body.write(source.data[offset++]);
	}

	void signatures(WasmWriter types)
	{
		for (Binding b = first; b != null; b = b.next)
		{
			if (b.index < 0)
				continue;

			types.write(0x60);
			types.unsigned(b.method.parCnt);
			for (Param p = b.method.param; p != null; p = p.nextParam)
				types.write(type(p.type));

			int result = type(b.method.retType);
			types.write(result == 0 ? 0 : 1);
			if (result != 0)
				types.write(result);
		}
	}

	void section(WasmWriter module, int firstType)
	{
		if (count == 0)
			return;

		WasmWriter body = new WasmWriter();
		body.unsigned(count);
		for (Binding b = first; b != null; b = b.next)
		{
			if (b.index < 0)
				continue;

			body.name(b.module);
			body.name(b.symbol);
			body.write(0);
			body.unsigned(firstType + b.index);
		}

		module.section(2, body);
	}

	private void result(WasmWriter body, int type)
	{
		switch (type)
		{
			case StdTypes.T_VOID:
				return;
			case StdTypes.T_BOOL:
				body.write(0x45);
				body.write(0x45);
				break;
			case StdTypes.T_BYTE:
				body.write(0xC0);
				break;
			case StdTypes.T_SHRT:
				body.write(0xC1);
				break;
			case StdTypes.T_CHAR:
				body.integer(65535);
				body.write(0x71);
				break;
			case StdTypes.T_FLT:
				body.write(0xBC);
				break;
			case StdTypes.T_DBL:
				body.write(0xBD);
				break;
		}

		if (type != StdTypes.T_LONG && type != StdTypes.T_DBL)
			body.write(0xAC);

		body.instruction(0x21, SSADef.R_PRIR);
	}

	boolean call(WasmWriter body, Mthd method)
	{
		if ((method.modifier & Modifier.M_NAT) == 0)
			return false;

		// Java pushes arguments left to right. Parameter offsets already include stack alignment.
		for (Param p = method.param; p != null; p = p.nextParam)
		{
			body.instruction(0x23, 0);
			body.write(0x28 + 0x7F - type(p.type));
			body.write(0);
			body.unsigned(p.relOff);
		}

		body.stack(method.parSize);
		record(body, null, bindings.get(method));
		result(body, method.retType.baseType);
		return true;
	}
}
