package sjc.output;

import sjc.compbase.Mthd;

/**
 * @author Konloch
 * @date 12/22/2026
 */
public class XboxImage extends RawOut
{
	private final int base;
	private String[] symbols = new String[16];
	private int count;

	public XboxImage(int base)
	{
		this.base = base;
	}

	public static boolean valid(Mthd method)
	{
		if (!PPCObject.valid(method))
			return false;

		for (int i = 0; i < method.linkSymbol.length(); i++)
		{
			char c = method.linkSymbol.charAt(i);
			if (c != '_' && (c < 'a' || c > 'z') && (c < 'A' || c > 'Z') && (c < '0' || c > '9'))
				return false;
		}

		return true;
	}

	public int external(String symbol)
	{
		int index = 0;
		while (index < count && !symbols[index].equals(symbol))
			index++;

		if (index == count)
		{
			if (count == symbols.length)
			{
				String[] grown = new String[count * 2];
				for (int i = 0; i < count; i++)
					grown[i] = symbols[i];

				symbols = grown;
			}

			symbols[count++] = symbol;
		}

		return base - (index + 1) * 4;
	}

	public String assembly(String file)
	{
		StringBuilder source = new StringBuilder();
		source.append(".set @feat.00, 1\n.section .jaxon,\"xrw\"\n.globl _image\n.p2align 3\n");

		if ((count & 1) != 0)
			source.append(".long 0\n");

		// The linker fills the cdecl function pointers immediately before the Java image.
		for (int i = count - 1; i >= 0; i--)
			source.append(".long _").append(symbols[i]).append('\n');

		source.append("_image:\n.incbin \"").append(file).append("\"\n");
		return source.toString();
	}
}
