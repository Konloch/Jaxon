package java.util;

/**
 * @author Konloch
 * @date 12/16/2026
 */
public class LinkedHashMap<K, V> extends HashMap<K, V>
{
	private Link<K, V> first, last;
	private boolean accessOrder, copying;

	public LinkedHashMap()
	{
		super();
	}

	public LinkedHashMap(int initialCapacity)
	{
		super(initialCapacity);
	}

	public LinkedHashMap(int initialCapacity, float loadFactor)
	{
		super(initialCapacity, loadFactor);
	}

	public LinkedHashMap(int initialCapacity, float loadFactor, boolean accessOrder)
	{
		super(initialCapacity, loadFactor);
		this.accessOrder = accessOrder;
	}

	public LinkedHashMap(Map<? extends K, ? extends V> map)
	{
		super(map == null ? 0 : HashMap.capacityFor(map.size()));
		copying = true;
		super.putAll(map);
		copying = false;
	}

	private void append(Link<K, V> link)
	{
		link.before = last;

		if (last == null)
			first = link;
		else
			last.after = link;

		last = link;
	}

	@Override
	HashMap.Node<K, V> newNode(int hash, K key, V value, HashMap.Node<K, V> next)
	{
		Link<K, V> link = new Link<K, V>(hash, key, value, next);
		append(link);
		return link;
	}

	@Override
	HashMap.Node<K, V> firstLinked()
	{
		return first;
	}

	@Override
	void afterRemoval(HashMap.Node<K, V> node)
	{
		Link<K, V> link = (Link<K, V>) node;

		if (link.before == null)
			first = link.after;
		else
			link.before.after = link.after;

		if (link.after == null)
			last = link.before;
		else
			link.after.before = link.before;

		link.before = null;
		link.after = null;
	}

	@Override
	void afterAccess(HashMap.Node<K, V> node)
	{
		if (!accessOrder || node == last)
			return;

		afterRemoval(node);
		append((Link<K, V>) node);
		changes++;
	}

	@Override
	void afterInsertion()
	{
		Link<K, V> eldest = first;

		if (!copying && removeEldestEntry(eldest))
			super.remove(eldest.key);
	}

	protected boolean removeEldestEntry(Map.Entry<K, V> eldest)
	{
		return false;
	}

	@Override
	public boolean containsValue(Object value)
	{
		for (Link<K, V> link = first; link != null; link = link.after)
			if (HashMap.equal(value, link.value))
				return true;

		return false;
	}

	@Override
	public V get(Object key)
	{
		HashMap.Node<K, V> node = find(key);

		if (node == null)
			return null;

		afterAccess(node);
		return node.value;
	}

	@Override
	public V getOrDefault(Object key, V defaultValue)
	{
		HashMap.Node<K, V> node = find(key);

		if (node == null)
			return defaultValue;

		afterAccess(node);
		return node.value;
	}

	@Override
	public void clear()
	{
		super.clear();
		first = null;
		last = null;
	}

	private static class Link<K, V> extends HashMap.Node<K, V>
	{
		Link<K, V> before, after;

		Link(int hash, K key, V value, HashMap.Node<K, V> next)
		{
			super(hash, key, value, next);
		}

		@Override
		HashMap.Node<K, V> nextLinked()
		{
			return after;
		}
	}
}
