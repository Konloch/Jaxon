package jaxon;

/**
 * @author Konloch
 * @date 12/20/2026
 */
class LibraryMonitor
{
	static String source(boolean wide, String platform, boolean arm64)
	{
		boolean windows = platform.equals("windows");
		String type = wide && !windows ? "long" : "int";
		String library = windows ? "kernel32.dll" : platform.equals("linux") ? "libc.so.6" : "/usr/lib/libSystem.B.dylib";
		String symbol = windows ? "GetCurrentThreadId" : "pthread_self";
		String pointer = wide ? "long" : "int";
		String read = wide ? "rMem64" : "rMem32";
		String write = wide ? "wMem64" : "wMem32";
		int width = wide ? 8 : 4;
		int next = width * 2;
		String release = arm64 ? "exchange(0);" : "gate = 0;";
		StringBuilder source = new StringBuilder();
		source.append("\tprivate static int gate;\n");
		source.append("\tprivate static " + pointer + " monitors;\n\n");
		source.append("\t@Import(\"" + library + "\", \"" + symbol + "\")\n");
		source.append("\tprivate static native " + type + " thread();\n\n");
		source.append("\t@NoInline\n");
		source.append("\tprivate static int exchange(int value)\n");
		source.append("\t{\n");
		source.append("\t\tint previous = gate;\n");
		source.append("\t\tgate = value;\n");
		source.append("\t\treturn previous;\n");
		source.append("\t}\n\n");
		source.append("\t@NoInline\n");
		source.append("\tprivate static int exchangeClass(" + pointer + " address, int value)\n");
		source.append("\t{\n");
		source.append("\t\tint previous = MAGIC.rMem32(address);\n");
		source.append("\t\tMAGIC.wMem32(address, value);\n");
		source.append("\t\treturn previous;\n");
		source.append("\t}\n\n");

		// Each class has an aligned gate, recursion depth and thread identifier in the image.
		source.append("\tpublic static void lockClass(" + pointer + " address)\n");
		source.append("\t{\n");
		source.append("\t\t" + pointer + " current = thread();\n\n");
		source.append("\t\tif (MAGIC." + read + "(address + 8) != current)\n");
		source.append("\t\t{\n");
		source.append("\t\t\twhile (exchangeClass(address, 1) != 0)\n");
		source.append("\t\t\t{\n");
		source.append("\t\t\t}\n\n");
		source.append("\t\t\tMAGIC." + write + "(address + 8, current);\n");
		source.append("\t\t}\n\n");
		source.append("\t\tMAGIC.wMem32(address + 4, MAGIC.rMem32(address + 4) + 1);\n");
		source.append("\t}\n\n");
		source.append("\tpublic static void unlockClass(" + pointer + " address)\n");
		source.append("\t{\n");
		source.append("\t\tint depth = MAGIC.rMem32(address + 4) - 1;\n");
		source.append("\t\tMAGIC.wMem32(address + 4, depth);\n\n");
		source.append("\t\tif (depth == 0)\n");
		source.append("\t\t{\n");
		source.append("\t\t\tMAGIC." + write + "(address + 8, (" + pointer + ") 0);\n");
		source.append("\t\t\texchangeClass(address, 0);\n");
		source.append("\t\t}\n");
		source.append("\t}\n\n");

		// Each synchronized scope links its own stack record while held. The gate protects only the list.
		source.append("\tpublic static void lock(" + pointer + " record)\n");
		source.append("\t{\n");
		source.append("\t\t" + pointer + " key = MAGIC." + read + "(record);\n");
		source.append("\t\t" + pointer + " current = thread();\n");
		source.append("\t\tMAGIC." + write + "(record + " + width + ", current);\n\n");
		source.append("\t\twhile (true)\n");
		source.append("\t\t{\n");
		source.append("\t\t\twhile (exchange(1) != 0)\n");
		source.append("\t\t\t{\n");
		source.append("\t\t\t}\n\n");
		source.append("\t\t\t" + pointer + " entry = monitors;\n");
		source.append("\t\t\twhile (entry != 0 && MAGIC." + read + "(entry) != key)\n");
		source.append("\t\t\t\tentry = MAGIC." + read + "(entry + " + next + ");\n\n");
		source.append("\t\t\tif (entry == 0 || MAGIC." + read + "(entry + " + width + ") == current)\n");
		source.append("\t\t\t{\n");
		source.append("\t\t\t\tMAGIC." + write + "(record + " + next + ", monitors);\n");
		source.append("\t\t\t\tmonitors = record;\n");
		source.append("\t\t\t\t" + release + "\n");
		source.append("\t\t\t\treturn;\n");
		source.append("\t\t\t}\n\n");
		source.append("\t\t\t" + release + "\n");
		source.append("\t\t}\n");
		source.append("\t}\n\n");
		source.append("\tpublic static void unlock(" + pointer + " record)\n");
		source.append("\t{\n");
		source.append("\t\twhile (exchange(1) != 0)\n");
		source.append("\t\t{\n");
		source.append("\t\t}\n\n");
		source.append("\t\t" + pointer + " next = MAGIC." + read + "(record + " + next + ");\n\n");
		source.append("\t\tif (monitors == record)\n");
		source.append("\t\t\tmonitors = next;\n");
		source.append("\t\telse\n");
		source.append("\t\t{\n");
		source.append("\t\t\t" + pointer + " entry = monitors;\n");
		source.append("\t\t\twhile (MAGIC." + read + "(entry + " + next + ") != record)\n");
		source.append("\t\t\t\tentry = MAGIC." + read + "(entry + " + next + ");\n\n");
		source.append("\t\t\tMAGIC." + write + "(entry + " + next + ", next);\n");
		source.append("\t\t}\n\n");
		source.append("\t\t" + release + "\n");
		source.append("\t}\n\n");
		return source.toString();
	}
}
