package java.util;

/**
 * @author Konloch
 * @since 12/11/2026
 */
public class HashSet<E> extends AbstractSet<E>
{
	private static final Object PRESENT = new Object();
	private final HashMap<E, Object> map;

	HashSet(HashMap<E, Object> map)
	{
		this.map = map;
	}

	public HashSet()
	{
		map = new HashMap<E, Object>();
	}

	public HashSet(int initialCapacity)
	{
		map = new HashMap<E, Object>(initialCapacity);
	}

	public HashSet(int initialCapacity, float loadFactor)
	{
		map = new HashMap<E, Object>(initialCapacity, loadFactor);
	}

	public HashSet(Collection<? extends E> values)
	{
		if (values == null)
			throw new NullPointerException("Missing collection");

		map = new HashMap<E, Object>(values.size());
		addAll(values);
	}

	@Override
	public int size()
	{
		return map.size();
	}

	@Override
	public boolean contains(Object value)
	{
		return map.containsKey(value);
	}

	@Override
	public boolean add(E value)
	{
		return map.put(value, PRESENT) == null;
	}

	@Override
	public boolean remove(Object value)
	{
		return map.remove(value) == PRESENT;
	}

	@Override
	public Iterator<E> iterator()
	{
		return map.keySet().iterator();
	}

	@Override
	public void clear()
	{
		map.clear();
	}
}
