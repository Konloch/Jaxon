package java.awt;

/**
 * @author Konloch
 * @date 12/18/2026
 */
final class Listeners
{
	private Object[] entries = new Object[1];
	private int count;

	void add(Object listener)
	{
		if (count == entries.length)
		{
			Object[] larger = new Object[count * 2];
			for (int i = 0; i < count; i++)
				larger[i] = entries[i];

			entries = larger;
		}

		entries[count++] = listener;
	}

	void remove(Object listener)
	{
		for (int i = 0; i < count; i++)
		{
			if (entries[i] != listener)
				continue;

			count--;
			for (int j = i; j < count; j++)
				entries[j] = entries[j + 1];

			entries[count] = null;
			return;
		}
	}

	int size()
	{
		return count;
	}

	Object get(int index)
	{
		return entries[index];
	}
}
