/*
 * Copyright (C) 2026 Konloch
 *
 * This file is part of the Jaxon project.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package sjc.backend.wasm;

import java.util.HashMap;
import sjc.compbase.*;
import sjc.memory.ImageContainer;
import sjc.osio.BinWriter;
import sjc.osio.OsIO;
import sjc.osio.TextPrinter;
import sjc.output.OutputFormat;

/**
 * @author Konloch
 * @date 12/17/2026
 */
public class WasmModule extends OutputFormat
{
	static final int CONTEXT = 1, EXCEPTION = 2, CLASS = 3, MAP = 4;
	public final WasmImports imports = new WasmImports();
	public int codeBytes;

	static class Function
	{
		Mthd method;
		int index;
		WasmWriter body;
		Function next;
		boolean exported;
		WasmImports.Call calls;
		Function pending;
		boolean reachable;
	}

	private final HashMap<Mthd, Function> functions = new HashMap<>();
	private final boolean wide;
	private final int pointerSize, pointerType;
	private Function first, last;
	private Function collect, pin, handle;
	private Context context;
	private Unit host;
	private boolean references;
	private int count, exportCount;
	private BinWriter writer;
	private TextPrinter out;
	Mthd start;

	WasmModule(boolean wide)
	{
		this.wide = wide;
		pointerSize = wide ? 8 : 4;
		pointerType = wide ? 0x7E : 0x7F;
	}

	@Override
	public boolean setParameter(String value, TextPrinter out)
	{
		return false;
	}

	@Override
	public boolean checkParameter(OsIO io, TextPrinter out)
	{
		writer = io.getNewBinWriter();
		this.out = out;
		return true;
	}

	Function function(Mthd method)
	{
		Function result = functions.get(method);
		if (result != null)
			return result;

		result = new Function();
		result.method = method;
		result.index = count++;
		functions.put(method, result);

		if (last == null)
			first = result;
		else
			last.next = result;

		last = result;
		return result;
	}

	private boolean reference(TypeRef ref)
	{
		return ref.arrDim != 0 || ref.baseType == StdTypes.T_QID;
	}

	private int type(TypeRef ref)
	{
		if (!reference(ref))
			return WasmImports.type(ref);

		if (ref.isIntfType() || ref.isStructType() || ref.arrDim > 1 || ref.arrDim != 0 && ref.baseType == StdTypes.T_QID)
			return 0;

		return pointerType;
	}

	private void descriptor(WasmWriter body, TypeRef ref)
	{
		if (ref.arrDim != 0)
			body.write('[');

		if (ref.baseType == StdTypes.T_QID)
			body.write(ref.qid.unitDest == context.langString ? 'T' : 'L');
		else if (ref.baseType == StdTypes.T_VOID)
			body.write('V');
		else
			body.write(" BSCIJFDZ".charAt(ref.baseType));
	}

	private void register(Mthd method)
	{
		function(method).exported = true;
		exportCount++;
		method.owner.modifier |= Modifier.MA_ACCSSD;
		method.modifier |= Modifier.MA_ACCSSD | Modifier.M_NDCODE;
		method.marker |= Marks.K_NINL;
	}

	private void runtime()
	{
		for (Mthd m = context.rteDynamicRuntime.mthds; m != null; m = m.nextMthd)
		{
			if (m.name.equals("collect"))
				collect = function(m);
			else if (m.name.equals("pin"))
				pin = function(m);
			else if (m.name.equals("handle"))
				handle = function(m);
			else
				continue;

			m.modifier |= Modifier.MA_ACCSSD | Modifier.M_NDCODE;
			m.marker |= Marks.K_NINL;
		}

		if (!references)
			return;

		host = context.root.searchUnit(StringList.buildStringList("rte.WasmHost"));
		for (Mthd m = host.mthds; m != null; m = m.nextMthd)
			if (m.name.startsWith("__jaxon_"))
				register(m);
	}

	private boolean error(Mthd method, String message)
	{
		out.print(message);
		method.printNamePar(out);
		out.println();
		return false;
	}

	public boolean exports(Context ctx, UnitList units)
	{
		context = ctx;

		if (!imports.collect(units, out))
			return false;

		int required = Modifier.M_PUB | Modifier.M_STAT;
		for (UnitList entry = units; entry != null; entry = entry.next)
		{
			Unit unit = entry.unit;
			for (Mthd m = unit.mthds; m != null; m = m.nextMthd)
			{
				if ((m.marker & Marks.K_EXPORT) == 0)
					continue;

				if ((m.modifier & required) != required || (m.modifier & (Modifier.M_NAT | Modifier.M_ABSTR)) != 0 ||
						(m.marker & (Marks.K_INTR | Marks.K_NTCB | Marks.K_FINL)) != 0 || m.retType == null || Generics.genericSignature(m))
					return error(m, "Expected a concrete public static @Export method: ");

				if (type(m.retType) == 0 && m.retType.baseType != StdTypes.T_VOID)
					return error(m, "Unsupported WebAssembly result: ");

				references |= reference(m.retType);
				for (Param p = m.param; p != null; p = p.nextParam)
				{
					if (type(p.type) == 0)
						return error(m, "Unsupported WebAssembly parameter: ");

					references |= reference(p.type);
					if (p.type.baseType == StdTypes.T_QID)
						p.type.qid.unitDest.modifier |= Modifier.MA_ACCSSD;
				}

				if (m.name.equals("memory") || m.name.startsWith("__jaxon_"))
					return error(m, "Reserved WebAssembly export: ");

				for (Function f = first; f != null; f = f.next)
					if (f.method.name.equals(m.name))
						return error(m, "Duplicate WebAssembly export: ");

				register(m);
			}
		}

		if (exportCount == 0)
		{
			out.println("WebAssembly requires at least one @Export public static method");
			return false;
		}

		runtime();
		if (collect == null || pin == null || handle == null)
		{
			out.println("Missing WebAssembly heap runtime");
			return false;
		}

		return true;
	}

	private void signature(WasmWriter types, Mthd method)
	{
		types.write(0x60);
		int parameters = 0;
		for (Param p = method.param; p != null; p = p.nextParam)
			parameters++;

		types.unsigned(parameters);
		for (Param p = method.param; p != null; p = p.nextParam)
			types.write(type(p.type));

		int result = type(method.retType);
		types.write(result == 0 ? 0 : 1);
		if (result != 0)
			types.write(result);
	}

	private void push(WasmWriter body, long value)
	{
		body.reserve(pointerSize);
		body.pointer(value);
		body.memory(wide ? 0x37 : 0x36);
	}

	private void pushReference(WasmWriter body, int index)
	{
		body.reserve(pointerSize);
		body.instruction(0x20, index);
		body.memory(wide ? 0x37 : 0x36);
	}

	private void check(WasmWriter body, int saved)
	{
		body.instruction(0x04, 0x40);
		body.pointer(0);
		body.instruction(0x24, EXCEPTION);
		body.instruction(0x20, saved);
		body.instruction(0x24, 0);
		body.write(0);
		body.write(0x0B);
	}

	private void call(WasmWriter body, Function function, int saved)
	{
		body.instruction(0x10, imports.count + function.index);
		body.instruction(0x23, EXCEPTION);
		body.nonzero();
		check(body, saved);
	}

	// Never treat a caller-supplied integer as an object without checking its pin and type.
	private void validate(WasmWriter body, int index, TypeRef ref, int saved)
	{
		body.instruction(0x20, index);
		body.nonzero();
		body.instruction(0x04, 0x40);
		pushReference(body, index);
		call(body, handle, saved);
		body.write(0x50);
		check(body, saved);

		if (ref.arrDim != 0 || ref.qid.unitDest != context.langRoot)
		{
			pushReference(body, index);

			if (ref.arrDim != 0)
			{
				push(body, ref.baseType);
				push(body, 0);
				push(body, ref.arrDim);
				push(body, 0);
				call(body, functions.get(context.rteDRIsArrayMd), saved);
			}
			else
			{
				push(body, context.mem.getAddrAsLong(ref.qid.unitDest.outputLocation, 0));
				push(body, 0);
				call(body, functions.get(context.rteDRIsInstMd), saved);
			}

			body.write(0x50);
			check(body, saved);
		}

		body.write(0x0B);
	}

	// Internal functions use the SJC stack and return raw register bits.
	private WasmWriter wrapper(Function function, int stack)
	{
		WasmWriter body = new WasmWriter(wide);
		int saved = function.method.parCnt;
		body.write(1);
		body.write(2);
		body.write(pointerType);
		body.instruction(0x23, 0);
		body.instruction(0x21, saved);

		if (imports.count != 0)
		{
			// Catch host exceptions outside the Java frames and rethrow after restoring the stack.
			body.instruction(0x02, 0x69); //block (result exnref)
			body.instruction(0x1F, 0x40); //try_table
			body.write(1);
			body.instruction(0x03, 0); //catch_all_ref
		}

		// Reentrant calls from host imports still have live Java frames.
		if (function.method != start)
		{
			body.instruction(0x20, saved);
			body.pointer(stack);
			body.write(wide ? 0x51 : 0x46);
			body.instruction(0x04, 0x40);
			call(body, collect, saved);
			body.write(0x1A);
			body.write(0x0B);
		}

		body.stack(-pointerSize);

		int index = 0;
		for (Param p = function.method.param; p != null; p = p.nextParam)
		{
			if (reference(p.type))
				validate(body, index, p.type, saved);

			int value = type(p.type);
			body.reserve(wide || value == 0x7E || value == 0x7C ? 8 : 4);
			body.instruction(0x20, index++);

			if (p.type.baseType == StdTypes.T_BOOL && p.type.arrDim == 0)
			{
				body.write(0x45);
				body.write(0x45);
			}

			body.memory(0x36 + 0x7F - value);
		}

		call(body, function, saved);

		if (reference(function.method.retType))
		{
			if (!wide)
				body.write(0xA7);

			body.instruction(0x21, saved + 1);
			pushReference(body, saved + 1);
			call(body, pin, saved);
		}

		body.instruction(0x20, saved);
		body.instruction(0x24, 0);
		int result = type(function.method.retType);

		if (result == 0)
			body.write(0x1A);
		else
			body.unpack(result == 0x7C ? 9 : result == 0x7D ? 5 : result == 0x7E ? 8 : 4);

		if (imports.count != 0)
		{
			body.write(0x0F); //return
			body.write(0x0B);
			body.write(0x00); //unreachable
			body.write(0x0B);
			body.instruction(0x20, saved);
			body.instruction(0x24, 0);
			body.write(0x0A); //throw_ref
		}

		body.write(0x0B);
		return body;
	}

	private int segments(ImageContainer image, WasmWriter data)
	{
		// Module-owned memory starts at zero. Leave long zero runs at their original addresses.
		int count = 0, start = 0;
		for (int i = 0; i <= image.memBlockLen; i++)
		{
			int end = i;
			while (i < image.memBlockLen && image.memBlock[i] == 0)
				i++;

			if (i < image.memBlockLen && (i - end < 64 || count >= 2047))
				continue;

			if (end > start)
			{
				count++;

				if (data != null)
				{
					data.write(0);
					data.pointer(image.baseAddress + start);
					data.write(0x0B);
					data.unsigned(end - start);
					for (int pos = start; pos < end; pos++)
						data.write(image.memBlock[pos]);
				}
			}

			start = i;
		}

		return count;
	}

	@Override
	public boolean writeOutput(ImageContainer image, ImageContainer compressed, int length)
	{
		imports.finish(first, context);

		WasmWriter module = new WasmWriter();
		byte[] header = {0, 97, 115, 109, 1, 0, 0, 0};
		module.write(header, header.length);

		WasmWriter types = new WasmWriter();
		types.unsigned(exportCount + 2 + imports.count);
		types.write(0x60);
		types.write(0);
		types.write(1);
		types.write(0x7E);
		types.write(0x60);
		types.write(0);
		types.write(0);

		WasmWriter declarations = new WasmWriter();
		WasmWriter code = new WasmWriter();
		WasmWriter exports = new WasmWriter();
		declarations.unsigned(count + exportCount + 1);
		code.unsigned(count + exportCount + 1);
		exports.unsigned(exportCount + 1);
		exports.name("memory");
		exports.write(2);
		exports.write(0);

		WasmWriter bindings = new WasmWriter();
		bindings.name("jaxon");

		for (Function f = first; f != null; f = f.next)
		{
			if (f.body == null)
				return error(f.method, "Missing WebAssembly method body: ");

			declarations.write(0);
			code.append(f.body);
		}

		int index = 0;
		for (Function f = first; f != null; f = f.next)
		{
			if (!f.exported)
				continue;

			signature(types, f.method);
			declarations.unsigned(index + 2);
			code.append(wrapper(f, image.baseAddress));

			exports.name(f.method.name);
			exports.write(0);
			exports.unsigned(imports.count + count + index++);

			if (f.method.owner == host)
				continue;

			bindings.text(f.method.name);
			bindings.write('\t');
			for (Param p = f.method.param; p != null; p = p.nextParam)
				descriptor(bindings, p.type);

			bindings.write('\t');
			descriptor(bindings, f.method.retType);
			bindings.write('\n');
		}

		Function initializer = functions.get(start);
		if (initializer == null)
		{
			out.println("Missing WebAssembly initializer");
			return false;
		}

		declarations.write(1);
		code.append(wrapper(initializer, image.baseAddress));
		imports.signatures(types);
		module.section(1, types);
		imports.section(module, exportCount + 2);
		module.section(3, declarations);

		// Slot zero remains null. SJC method descriptors store one-based slots.
		WasmWriter table = new WasmWriter();
		table.write(1);
		table.write(0x70);
		table.write(0);
		table.unsigned(count + 1);
		module.section(4, table);

		WasmWriter memory = new WasmWriter();
		memory.write(1);
		memory.write(wide ? 4 : 0);
		memory.unsigned((image.baseAddress + image.memBlockLen + 65535) >>> 16);
		module.section(5, memory);

		WasmWriter globals = new WasmWriter(wide);
		globals.write(wide ? 5 : 3);
		globals.write(pointerType);
		globals.write(1);
		globals.pointer(image.baseAddress);
		globals.write(0x0B);
		globals.write(0x7E);
		globals.write(1);
		globals.constant(0);
		globals.write(0x0B);
		for (int i = EXCEPTION; i <= (wide ? MAP : EXCEPTION); i++)
		{
			globals.write(pointerType);
			globals.write(1);
			globals.pointer(0);
			globals.write(0x0B);
		}

		module.section(6, globals);
		module.section(7, exports);

		WasmWriter init = new WasmWriter();
		init.unsigned(imports.count + count + exportCount);
		module.section(8, init);

		WasmWriter elements = new WasmWriter();
		elements.write(1);
		elements.write(0);
		elements.integer(1);
		elements.write(0x0B);
		elements.unsigned(count);
		for (int i = 0; i < count; i++)
			elements.unsigned(imports.count + i);

		module.section(9, elements);
		module.section(10, code);
		codeBytes = code.size;

		WasmWriter data = new WasmWriter(wide);
		data.unsigned(segments(image, null));
		segments(image, data);
		module.section(11, data);
		module.section(0, bindings);

		if (wide)
		{
			WasmWriter feature = new WasmWriter();
			feature.name("memory64");
			module.section(0, feature);
		}

		if (!writer.open("build.wasm"))
			return false;

		try
		{
			return writer.write(module.data, 0, module.size);
		}
		finally
		{
			writer.close();
		}
	}
}
