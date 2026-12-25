package java.util;

/**
 * @author Konloch
 * @date 12/16/2026
 */
public class LinkedHashSet<E> extends HashSet<E>
{
	public LinkedHashSet()
	{
		super(new LinkedHashMap<E, Object>());
	}

	public LinkedHashSet(int initialCapacity)
	{
		super(new LinkedHashMap<E, Object>(initialCapacity));
	}

	public LinkedHashSet(int initialCapacity, float loadFactor)
	{
		super(new LinkedHashMap<E, Object>(initialCapacity, loadFactor));
	}

	public LinkedHashSet(Collection<? extends E> values)
	{
		this(values == null ? 0 : values.size());
		addAll(values);
	}
}
