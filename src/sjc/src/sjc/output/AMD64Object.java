package sjc.output;

import java.util.ArrayList;
import sjc.compbase.Mthd;
import sjc.memory.ImageContainer;

/**
 * Clang assembles the same image into ELF or COFF with native pointer relocations.
 *
 * @author Konloch
 * @date 12/22/2026
 */
public class AMD64Object extends RawOut
{
	public static final int BASE = 0x100000;
	public final boolean windows;
	private final ArrayList<String> symbols = new ArrayList<>();
	private final byte[] kinds;
	private ImageContainer image;

	public AMD64Object(boolean windows, int size)
	{
		this.windows = windows;
		kinds = new byte[size];
	}

	public static boolean valid(Mthd method)
	{
		if (!ARM64Object.valid(method))
			return false;

		for (int i = 0; i < method.linkSymbol.length(); i++)
		{
			char c = method.linkSymbol.charAt(i);
			if (c != '_' && (i == 0 || c < '0' || c > '9') && (c < 'a' || c > 'z') && (c < 'A' || c > 'Z'))
				return false;
		}

		return true;
	}

	public void reference(int address, boolean present)
	{
		kinds[address - BASE] = (byte) (present ? 1 : 0);
	}

	public void method(int address, int size, int header)
	{
		int start = address - BASE;
		for (int i = start - header; i < start + size; i++)
			kinds[i] = 2;
	}

	public int external(String symbol)
	{
		int index = 0;
		while (index < symbols.size() && !symbols.get(index).equals(symbol))
			index++;

		if (index == symbols.size())
			symbols.add(symbol);

		return BASE - (index + 1) * 8;
	}

	@Override
	public boolean writeOutput(ImageContainer image, ImageContainer compressed, int length)
	{
		if (image.baseAddress != BASE || compressed != null || image.startCode < BASE || image.startCode >= BASE + image.memBlockLen)
			return false;

		this.image = image;
		return super.writeOutput(image, compressed, length);
	}

	private void bytes(StringBuilder source, String file, int start, int end)
	{
		if (start < end)
			source.append(".incbin \"").append(file).append("\",").append(start).append(',').append(end - start).append('\n');
	}

	public String assembly(String file)
	{
		// R15 stays biased by BASE across both native ABIs. Direct calls retain their original distances.
		StringBuilder source = new StringBuilder();
		source.append(".text\n.globl jaxonMain\njaxonMain:\n");
		source.append("push %rbp\npush %rbx\npush %rsi\npush %rdi\npush %r12\npush %r13\npush %r14\npush %r15\n");
		source.append("lea jaxonData-").append(BASE).append("(%rip),%r15\n");
		source.append("lea ").append(image.startUnit).append("(%r15),%rdi\n");
		source.append("call jaxonText+").append(image.startCode - BASE).append('\n');
		source.append("pop %r15\npop %r14\npop %r13\npop %r12\npop %rdi\npop %rsi\npop %rbx\npop %rbp\nret\n");
		source.append(".p2align 4\njaxonText:\n");
		bytes(source, file, 0, image.memBlockLen);
		source.append(".data\n.p2align 3\n");

		for (int i = symbols.size() - 1; i >= 0; i--)
			source.append(".quad ").append(symbols.get(i)).append('\n');

		source.append("jaxonData:\n");

		byte[] data = image.memBlock;
		int start = 0;
		for (int i = 0; i < image.memBlockLen; i++)
		{
			if (kinds[i] != 1)
				continue;

			bytes(source, file, start, i);

			int target = ((data[i] & 255) | (data[i + 1] & 255) << 8 | (data[i + 2] & 255) << 16 | data[i + 3] << 24) - BASE;
			if (target < 0 || target >= image.memBlockLen)
				throw new IllegalArgumentException("Invalid AMD64 image reference at " + i);

			source.append(kinds[target] == 2 ? ".quad jaxonText+" : ".quad jaxonData+").append(target).append('\n');
			start = i + 8;
		}

		bytes(source, file, start, image.memBlockLen);
		return source.toString();
	}
}
