/*
 * Copyright (C) 2026 Konloch
 *
 * This file is part of the Jaxon project.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package sjc.output;

import java.util.HashMap;
import sjc.compbase.*;
import sjc.osio.TextPrinter;

/**
 * @author Konloch
 * @date 12/17/2026
 */
final class ExportHeader
{
	private final HashMap<String, Unit> structures = new HashMap<>();
	private final StringBuilder header = new StringBuilder();
	private final TextPrinter out;

	ExportHeader(TextPrinter out)
	{
		this.out = out;
	}

	String generate(SharedLibrary.Method first)
	{
		header.append(SharedLibrary.HEADER_MARKER).append("\n#pragma once\n#include <stdint.h>\n\n");
		header.append("#if defined(_WIN32) && !defined(_WIN64)\n#define JAXON_CALL __cdecl\n#else\n#define JAXON_CALL\n#endif\n\n");

		for (SharedLibrary.Method export = first; export != null; export = export.nextExport)
		{
			Mthd method = export.method;

			if (!identifier(method.name) || !declare(method.retType))
				return null;

			for (Param p = method.param; p != null; p = p.nextParam)
				if (!declare(p.type))
					return null;
		}

		header.append("#ifdef __cplusplus\nextern \"C\" {\n#endif\n\n");

		for (SharedLibrary.Method export = first; export != null; export = export.nextExport)
		{
			Mthd method = export.method;

			if (export.text != null)
				header.append("/* Borrowed UTF-8, valid until the library is unloaded. Do not free. */\n");

			if (ExportSignature.borrowed(method))
				header.append("/* Mutable caller buffer followed by its byte count. Borrowed for this call. */\n");

			header.append(export.text == null ? type(method.retType) : "const char *");
			header.append(" JAXON_CALL ").append(method.name).append('(');

			if (method.param == null)
				header.append("void");

			int index = 0;
			for (Param p = method.param; p != null; p = p.nextParam)
			{
				if (index != 0)
					header.append(", ");

				header.append(type(p.type)).append(" arg").append(index++);
			}

			header.append(");\n");
		}

		header.append("\n#ifdef __cplusplus\n}\n#endif\n#undef JAXON_CALL\n");
		return header.toString();
	}

	private boolean identifier(String name)
	{
		for (int i = 0; i < name.length(); i++)
		{
			char c = name.charAt(i);

			if (c != '_' && !(c >= 'a' && c <= 'z') && !(c >= 'A' && c <= 'Z') && !(i > 0 && c >= '0' && c <= '9'))
			{
				out.println("Invalid C identifier in library header: " + name);
				return false;
			}
		}

		return true;
	}

	private boolean declare(TypeRef type)
	{
		if (!ExportSignature.pointer(type))
			return true;

		Unit unit = type.qid.unitDest;
		Unit previous = structures.get(unit.name);

		if (previous == unit)
			return true;

		if (previous != null || unit.extsID != null && unit.extsID.unitDest.extsID != null)
		{
			out.println("Duplicate or inherited library struct: " + unit.name);
			return false;
		}

		if (!identifier(unit.name))
			return false;

		structures.put(unit.name, unit);

		if ((unit.marker & Marks.K_CALLBACK) != 0)
			return callback(unit);

		if (unit.instScalarTableSize == 0)
		{
			if (SharedLibrary.isIntCallback(type))
				header.append("typedef int32_t (JAXON_CALL *IntCallback)(int32_t, int32_t);\n\n");

			return true;
		}

		if (SharedLibrary.isIntCallback(type))
		{
			out.println("IntCallback must be an empty STRUCT");
			return false;
		}

		header.append("#pragma pack(push, 1)\nstruct ").append(unit.name).append("\n{\n");

		int offset = 0;
		for (Vrbl field = unit.vars; field != null; field = field.nextVrbl)
		{
			if ((field.modifier & Modifier.M_STAT) != 0)
				continue;

			String name = type(field.type);

			if (field.type.arrDim != 0 || field.type.baseType <= 0 || name == null || field.relOff != offset || !identifier(field.name))
			{
				out.println("Expected sequential primitive fields in exported struct " + unit.name);
				return false;
			}

			header.append("\t").append(name).append(' ').append(field.name).append(";\n");
			offset += field.minSize;
		}

		header.append("};\n#pragma pack(pop)\n\n");
		return true;
	}

	private boolean callback(Unit unit)
	{
		Mthd method = unit.mthds;

		if (!declare(method.retType))
			return false;

		for (Param p = method.param; p != null; p = p.nextParam)
			if (!declare(p.type))
				return false;

		header.append("typedef ").append(type(method.retType)).append(" (JAXON_CALL *").append(unit.name).append(")(");

		if (method.param == null)
			header.append("void");

		for (Param p = method.param; p != null; p = p.nextParam)
		{
			if (p != method.param)
				header.append(", ");

			header.append(type(p.type));
		}

		header.append(");\n\n");
		return true;
	}

	private String type(TypeRef type)
	{
		if (type.arrDim != 0)
			return "int8_t *";

		if (ExportSignature.pointer(type))
		{
			Unit unit = type.qid.unitDest;

			if ((unit.marker & Marks.K_CALLBACK) != 0)
				return unit.name;

			if (unit.instScalarTableSize != 0)
				return "struct " + unit.name + " *";

			return SharedLibrary.isIntCallback(type) ? "IntCallback" : "void *";
		}

		switch (type.baseType)
		{
			case StdTypes.T_VOID:
				return "void";
			case StdTypes.T_BYTE:
				return "int8_t";
			case StdTypes.T_BOOL:
				return "uint8_t";
			case StdTypes.T_CHAR:
				return "uint16_t";
			case StdTypes.T_SHRT:
				return "int16_t";
			case StdTypes.T_INT:
				return "int32_t";
			case StdTypes.T_LONG:
				return "int64_t";
			case StdTypes.T_FLT:
				return "float";
			case StdTypes.T_DBL:
				return "double";
		}

		return null;
	}
}
