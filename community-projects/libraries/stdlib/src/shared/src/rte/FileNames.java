package rte;

/**
 * @author Konloch
 * @since 12/8/2026
 */
class FileNames
{
	private String[] names = new String[16];
	private int count;

	void add(String name)
	{
		if (name.equals(".") || name.equals(".."))
			return;
		if (count == names.length)
		{
			String[] grown = new String[count * 2];
			Arrays.copy(names, 0, grown, 0, count);
			names = grown;
		}
		names[count++] = name;
	}

	String[] toArray()
	{
		String[] result = new String[count];
		Arrays.copy(names, 0, result, 0, count);
		return result;
	}
}
