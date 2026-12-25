package java.util;

/**
 * @author Konloch
 * @date 12/16/2026
 */
public class TreeSet<E> extends AbstractSet<E>
{
	private final TreeMap<E, Object> map;

	public TreeSet()
	{
		map = new TreeMap<E, Object>();
	}

	public TreeSet(Comparator<? super E> comparator)
	{
		map = new TreeMap<E, Object>(comparator);
	}

	public TreeSet(Collection<? extends E> values)
	{
		this();
		addAll(values);
	}

	public TreeSet(TreeSet<E> values)
	{
		this(values.comparator());
		addAll(values);
	}

	public Comparator<? super E> comparator()
	{
		return map.comparator();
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
		return map.put(value, this) == null;
	}

	@Override
	public boolean remove(Object value)
	{
		return map.remove(value) == this;
	}

	@Override
	public Iterator<E> iterator()
	{
		return map.keySet().iterator();
	}

	public Iterator<E> descendingIterator()
	{
		return map.descendingKeyIterator();
	}

	@Override
	public void clear()
	{
		map.clear();
	}

	public E first()
	{
		return map.firstKey();
	}

	public E last()
	{
		return map.lastKey();
	}

	public E lower(E value)
	{
		return map.lowerKey(value);
	}

	public E floor(E value)
	{
		return map.floorKey(value);
	}

	public E ceiling(E value)
	{
		return map.ceilingKey(value);
	}

	public E higher(E value)
	{
		return map.higherKey(value);
	}

	public E pollFirst()
	{
		return map.pollFirstKey();
	}

	public E pollLast()
	{
		return map.pollLastKey();
	}
}
