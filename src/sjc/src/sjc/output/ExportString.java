/*
 * Copyright (C) 2026 Konloch
 *
 * This file is part of the Jaxon project.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package sjc.output;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import sjc.compbase.*;
import sjc.frontend.sjava.JMthd;

/**
 * @author Konloch
 * @date 12/17/2026
 */
final class ExportString
{
	static boolean result(Mthd method, Context ctx)
	{
		TypeRef type = method.retType;
		return type != null && type.arrDim == 0 && type.baseType == StdTypes.T_QID && type.qid.unitDest == ctx.langString;
	}

	static byte[] literal(Mthd method, Context ctx)
	{
		if (method.param != null || method.owner.initGuard != null || !(method instanceof JMthd))
			return null;

		String value = ((JMthd) method).constantStringResult(ctx);

		if (value == null)
			return null;

		// A native caller must get the entire string without truncation or replacement characters.
		for (int i = 0; i < value.length(); i++)
		{
			char c = value.charAt(i);

			if (c == 0 || c >= 0xDC00 && c <= 0xDFFF)
				return null;

			if (c >= 0xD800 && c <= 0xDBFF)
			{
				if (++i == value.length())
					return null;

				char low = value.charAt(i);
				if (low < 0xDC00 || low > 0xDFFF)
					return null;
			}
		}

		return value.getBytes(StandardCharsets.UTF_8);
	}

	static void write(ByteBuffer file, byte[] text, boolean amd64, boolean arm64)
	{
		// Return the address immediately after the ret instruction, relative to the program counter.
		if (arm64)
		{
			file.putInt(0x10000040); //adr x0, #8
			file.putInt(0xD65F03C0); //ret
		}
		else if (amd64)
		{
			file.put((byte) 0x48).put((byte) 0x8D).put((byte) 0x05).putInt(1); //lea rax, [rip+1]
			file.put((byte) 0xC3);
		}
		else
		{
			file.put((byte) 0xE8).putInt(0); //call next instruction
			file.put((byte) 0x58); //pop eax
			file.put((byte) 0x83).put((byte) 0xC0).put((byte) 5); //add eax, 5
			file.put((byte) 0xC3);
		}

		file.put(text).put((byte) 0);

		if (arm64)
			file.position((file.position() + 3) & -4);
	}
}
