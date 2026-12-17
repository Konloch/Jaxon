package jaxon;

import sjc.compbase.Context;
import sjc.output.SharedLibrary;

/**
 * @author Konloch
 * @date 12/16/2026
 */
public class BinaryAnalysis
{
	private int image, code, strings, runtime;
	private boolean library, wasm;

	public void measure(Context compiler, HostIO host)
	{
		image = compiler.bootMem.memBlockLen;
		SharedLibrary output = host.libraryOutput;

		if (output != null)
		{
			library = true;
			code = output.codeBytes;
			strings = output.stringBytes;
			runtime = output.bridgeBytes;
			return;
		}

		wasm = host.wasm != null;
		strings = compiler.stringMemBytes;
		code = wasm ? host.wasm.module.codeBytes : compiler.mthdCodeSize;
		runtime = image - strings - (wasm ? 0 : code);
	}

	void print(int total)
	{
		int difference = total - image;
		String sign = difference > 0 ? "+" : "";
		String change = image == 0 ? "" : "  (" + sign + percent(difference, image) + ")";
		String line = repeat((char) 0x2500, 56);

		System.out.println();
		System.out.println("Binary Size Analysis");
		System.out.println(line);
		System.out.println();
		System.out.println("  Compiler image     " + right(bytes(image), 19));
		System.out.println("  Final binary       " + right(bytes(total), 19));
		System.out.println("  Difference         " + right(sign + bytes(difference), 19) + change);
		System.out.println();

		int other = total - code - strings - runtime;

		if (runtime < 0 || other < 0 || total <= 0)
		{
			System.out.println("  Section sizes unavailable for this output.");
			return;
		}

		String[] names = {wasm ? "Wasm code" : "Machine code", "String data",
				library ? "Export bridges" : "Runtime & data", "Headers & layout"};
		int[] sizes = {code, strings, runtime, other};

		System.out.println("  Section                           Size     % of binary");
		System.out.println(line);

		for (int i = 0; i < names.length; i++)
			System.out.println("  " + names[i] + right(bytes(sizes[i]), 38 - names[i].length()) + right(percent(sizes[i], total), 16));

		System.out.println(line);
		System.out.println("  Total              " + right(bytes(total), 19) + "         100.00%");
		System.out.println();

		for (int i = 0; i < names.length; i++)
		{
			int filled = (int) (((long) sizes[i] * 36 + total / 2) / total);
			System.out.println("  " + names[i] + repeat(' ', 18 - names[i].length()) +
					repeat((char) 0x2588, filled) + repeat((char) 0x2591, 36 - filled));
		}

		System.out.println();
	}

	private static String bytes(int value)
	{
		String digits = String.valueOf(value < 0 ? -value : value);
		StringBuilder result = new StringBuilder();

		if (value < 0)
			result.append('-');

		for (int i = 0; i < digits.length(); i++)
		{
			if (i > 0 && (digits.length() - i) % 3 == 0)
				result.append(',');

			result.append(digits.charAt(i));
		}

		return result.append(" B").toString();
	}

	private static String percent(int value, int total)
	{
		long amount = value < 0 ? -(long) value : value;
		long rounded = (amount * 10000 + total / 2) / total;
		int fraction = (int) (rounded % 100);

		return (value < 0 ? "-" : "") + (rounded / 100) + (fraction < 10 ? ".0" : ".") + fraction + "%";
	}

	private static String right(String value, int width)
	{
		return repeat(' ', width - value.length()) + value;
	}

	private static String repeat(char c, int count)
	{
		if (count <= 0)
			return "";

		char[] text = new char[count];
		for (int i = 0; i < count; i++)
			text[i] = c;

		return new String(text);
	}
}
