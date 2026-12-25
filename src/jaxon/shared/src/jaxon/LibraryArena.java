package jaxon;

import sjc.compbase.StdTypes;

/**
 * @author Konloch
 * @date 12/20/2026
 */
class LibraryArena
{
	static final String PATH = "<library>/kernel/Arena.java";

	static String source(boolean wide)
	{
		String pointer = wide ? "long" : "int";
		StringBuilder source = new StringBuilder();
		source.append("package kernel;\n\n");
		source.append("/**\n");
		source.append(" * @author Konloch\n");
		source.append(" * @date 12/20/2026\n");
		source.append(" */\n");
		source.append("public final class Arena\n");
		source.append("{\n");
		source.append("\t" + pointer + " handle;\n\n");
		source.append("\tpublic Arena(int size)\n");
		source.append("\t{\n");
		source.append("\t\thandle = Kernel.openArena(size);\n");
		source.append("\t}\n\n");

		array(source, "byte", 1, StdTypes.T_BYTE);
		array(source, "short", 2, StdTypes.T_SHRT);
		array(source, "char", 2, StdTypes.T_CHAR);
		array(source, "int", 4, StdTypes.T_INT);
		array(source, "long", 8, StdTypes.T_LONG);
		array(source, "float", 4, StdTypes.T_FLT);
		array(source, "double", 8, StdTypes.T_DBL);
		array(source, "boolean", 1, StdTypes.T_BOOL);

		// The compiler directs the allocation into the arena before evaluating new.
		source.append("\tpublic Object alloc(Object value)\n");
		source.append("\t{\n");
		source.append("\t\treturn value;\n");
		source.append("\t}\n\n");

		source.append("\tpublic void close()\n");
		source.append("\t{\n");
		source.append("\t\t" + pointer + " address = handle;\n");
		source.append("\t\thandle = 0;\n\n");
		source.append("\t\tif (address != 0)\n");
		source.append("\t\t\tKernel.closeArena(address);\n");
		source.append("\n");
		source.append("\t\tKernel.drop(this);\n");
		source.append("\t}\n");
		source.append("}\n");
		return source.toString();
	}

	private static void array(StringBuilder source, String type, int width, int tag)
	{
		source.append("\tpublic " + type + "[] " + type + "s(int length)\n");
		source.append("\t{\n");
		source.append("\t\treturn (" + type + "[]) Kernel.arenaArray(handle, length, " + width + ", " + tag + ");\n");
		source.append("\t}\n\n");
	}
}
