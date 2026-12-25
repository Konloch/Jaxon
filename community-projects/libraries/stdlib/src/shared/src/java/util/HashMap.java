package java.util;

/**
 * @author Konloch
 * @since 12/11/2026
 */
public class HashMap<K, V> implements Map<K, V>
{
	// Keep the power-of-two bucket count and its byte size within the runtime's signed allocation size.
	private static final int MAX_CAPACITY = 0x40000000 / MAGIC.ptrSize;
	private float loadFactor;
	private Node<K, V>[] table;
	private int size, threshold;
	int changes;
	private Set<K> keys;
	private Collection<V> values;
	private Set<Map.Entry<K, V>> entries;

	public HashMap()
	{
		this(16);
	}

	public HashMap(int initialCapacity)
	{
		this(initialCapacity, 0.75f);
	}

	public HashMap(int initialCapacity, float loadFactor)
	{
		if (initialCapacity < 0)
			throw new IllegalArgumentException("Negative HashMap capacity");

		int bits = Float.floatToRawIntBits(loadFactor);
		if (bits <= 0 || bits > 0x7F800000)
			throw new IllegalArgumentException("Invalid HashMap load factor");

		this.loadFactor = loadFactor;

		// Until the first insertion, threshold holds the requested table size.
		threshold = 1;
		while (threshold < initialCapacity && threshold < MAX_CAPACITY)
			threshold <<= 1;
	}

	public HashMap(Map<? extends K, ? extends V> map)
	{
		this(map == null ? 0 : capacityFor(map.size()));
		putEntries(map);
	}

	static int capacityFor(int size)
	{
		// Reserve enough buckets for the default load factor without resizing during the copy.
		if (size >= MAX_CAPACITY)
			return MAX_CAPACITY;

		return size + (size + 2) / 3;
	}

	static boolean equal(Object a, Object b)
	{
		return a == b || a != null && a.equals(b);
	}

	private static int hash(Object key)
	{
		if (key == null)
			return 0;

		int hash = key.hashCode();
		return hash ^ hash >>> 16;
	}

	@SuppressWarnings("unchecked")
	private void grow()
	{
		int capacity = table == null ? threshold : table.length << 1;
		// Only nodes created by this map are stored in the bucket array.
		Node<K, V>[] buckets = (Node<K, V>[]) new Node<?, ?>[capacity];

		if (table != null)
		{
			for (int i = 0; i < table.length; i++)
			{
				Node<K, V> node = table[i];
				while (node != null)
				{
					Node<K, V> next = node.next;
					int index = node.hash & (capacity - 1);
					node.next = buckets[index];
					buckets[index] = node;
					node = next;
				}
			}
		}

		table = buckets;
		float limit = capacity * loadFactor;
		threshold = capacity == MAX_CAPACITY || limit >= 2147483648.0f ? 0x7FFFFFFF : (int) limit;
	}

	final Node<K, V> find(Object key)
	{
		return table == null ? null : find(key, hash(key));
	}

	private Node<K, V> find(Object key, int hash)
	{
		if (table == null)
			return null;

		for (Node<K, V> node = table[hash & (table.length - 1)]; node != null; node = node.next)
			if (node.hash == hash && equal(key, node.key))
				return node;

		return null;
	}

	@Override
	public int size()
	{
		return size;
	}

	@Override
	public boolean isEmpty()
	{
		return size == 0;
	}

	@Override
	public boolean containsKey(Object key)
	{
		return find(key) != null;
	}

	@Override
	public boolean containsValue(Object value)
	{
		if (size == 0)
			return false;

		for (int i = 0; i < table.length; i++)
			for (Node<K, V> node = table[i]; node != null; node = node.next)
				if (equal(value, node.value))
					return true;

		return false;
	}

	@Override
	public V get(Object key)
	{
		Node<K, V> node = find(key);
		return node == null ? null : node.value;
	}

	@Override
	public V getOrDefault(Object key, V defaultValue)
	{
		Node<K, V> node = find(key);
		return node == null ? defaultValue : node.value;
	}

	@Override
	public V put(K key, V value)
	{
		return put(key, value, false);
	}

	@Override
	public V putIfAbsent(K key, V value)
	{
		return put(key, value, true);
	}

	Node<K, V> newNode(int hash, K key, V value, Node<K, V> next)
	{
		return new Node<K, V>(hash, key, value, next);
	}

	void afterAccess(Node<K, V> node)
	{
	}

	void afterInsertion()
	{
	}

	void afterRemoval(Node<K, V> node)
	{
	}

	Node<K, V> firstLinked()
	{
		return null;
	}

	private V put(K key, V value, boolean onlyIfAbsent)
	{
		int hash = hash(key);
		Node<K, V> node = find(key, hash);

		if (node != null)
		{
			afterAccess(node);

			if (onlyIfAbsent && node.value != null)
				return node.value;

			return node.setValue(value);
		}

		if (table == null || size >= threshold)
			grow();

		int index = hash & (table.length - 1);
		table[index] = newNode(hash, key, value, table[index]);
		size++;
		changes++;
		afterInsertion();
		return null;
	}

	@Override
	public void putAll(Map<? extends K, ? extends V> map)
	{
		putEntries(map);
	}

	final void putEntries(Map<? extends K, ? extends V> map)
	{
		if (map == null)
			throw new NullPointerException("Missing map");

		Iterator<? extends Map.Entry<? extends K, ? extends V>> iterator = map.entrySet().iterator();
		while (iterator.hasNext())
		{
			Map.Entry<? extends K, ? extends V> entry = iterator.next();
			put(entry.getKey(), entry.getValue(), false);
		}
	}

	private Node<K, V> removeNode(Object key, int hash, Object value, boolean matchValue)
	{
		if (table == null)
			return null;

		int index = hash & (table.length - 1);
		Node<K, V> previous = null;
		for (Node<K, V> node = table[index]; node != null; node = node.next)
		{
			if (node.hash == hash && equal(key, node.key))
			{
				if (matchValue && !equal(value, node.value))
					return null;

				if (previous == null)
					table[index] = node.next;
				else
					previous.next = node.next;

				node.next = null;
				size--;
				changes++;
				afterRemoval(node);
				return node;
			}

			previous = node;
		}

		return null;
	}

	@Override
	public V remove(Object key)
	{
		Node<K, V> node = removeNode(key, hash(key), null, false);
		return node == null ? null : node.value;
	}

	@Override
	public void clear()
	{
		changes++;

		if (size == 0)
			return;

		for (int i = 0; i < table.length; i++)
			table[i] = null;

		size = 0;
	}

	@Override
	public Set<K> keySet()
	{
		if (keys == null)
			keys = new Keys<K, V>(this);

		return keys;
	}

	@Override
	public Collection<V> values()
	{
		if (values == null)
			values = new Values<K, V>(this);

		return values;
	}

	@Override
	public Set<Map.Entry<K, V>> entrySet()
	{
		if (entries == null)
			entries = new Entries<K, V>(this);

		return entries;
	}

	@Override
	public boolean equals(Object other)
	{
		if (other == this)
			return true;

		if (!(other instanceof Map<?, ?>))
			return false;

		Map<?, ?> map = (Map<?, ?>) other;

		if (size != map.size())
			return false;

		try
		{
			HashIterator<K, V> iterator = new HashIterator<K, V>(this);
			while (iterator.hasNext())
			{
				Node<K, V> node = iterator.nextNode();
				Object value = map.get(node.key);

				if (!equal(node.value, value) || value == null && !map.containsKey(node.key))
					return false;
			}
		}
		catch (NullPointerException ignored)
		{
			return false;
		}
		catch (ClassCastException ignored)
		{
			return false;
		}

		return true;
	}

	@Override
	public int hashCode()
	{
		int hash = 0;
		HashIterator<K, V> iterator = new HashIterator<K, V>(this);
		while (iterator.hasNext())
			hash += iterator.nextNode().hashCode();

		return hash;
	}

	private void append(StringBuilder builder, Object value)
	{
		if (value == this)
			builder.append("(this Map)");
		else
			builder.append(value);
	}

	@Override
	public String toString()
	{
		StringBuilder builder = new StringBuilder();
		builder.append('{');

		HashIterator<K, V> iterator = new HashIterator<K, V>(this);
		while (iterator.hasNext())
		{
			Node<K, V> node = iterator.nextNode();
			append(builder, node.key);
			builder.append('=');
			append(builder, node.value);

			if (iterator.hasNext())
				builder.append(", ");
		}

		return builder.append('}').toString();
	}

	static class Node<K, V> implements Map.Entry<K, V>
	{
		final int hash;
		final K key;
		V value;
		Node<K, V> next;

		Node(int hash, K key, V value, Node<K, V> next)
		{
			this.hash = hash;
			this.key = key;
			this.value = value;
			this.next = next;
		}

		Node<K, V> nextLinked()
		{
			return null;
		}

		@Override
		public K getKey()
		{
			return key;
		}

		@Override
		public V getValue()
		{
			return value;
		}

		@Override
		public V setValue(V value)
		{
			V old = this.value;
			this.value = value;
			return old;
		}

		@Override
		public boolean equals(Object other)
		{
			if (!(other instanceof Map.Entry<?, ?>))
				return false;

			Map.Entry<?, ?> entry = (Map.Entry<?, ?>) other;
			return equal(key, entry.getKey()) && equal(value, entry.getValue());
		}

		@Override
		public int hashCode()
		{
			return (key == null ? 0 : key.hashCode()) ^ (value == null ? 0 : value.hashCode());
		}

		@Override
		public String toString()
		{
			return new StringBuilder().append(key).append('=').append(value).toString();
		}
	}

	private static class HashIterator<K, V>
	{
		private final HashMap<K, V> map;
		private Node<K, V> next, current;
		private int index, expected;

		HashIterator(HashMap<K, V> map)
		{
			this.map = map;
			expected = map.changes;

			// Linked maps follow insertion or access order instead of scanning buckets.
			next = map.firstLinked();

			if (next != null)
				index = -1;
			else if (map.size != 0)
				advance();
		}

		private void advance()
		{
			while (next == null && index < map.table.length)
				next = map.table[index++];
		}

		public boolean hasNext()
		{
			return next != null;
		}

		Node<K, V> nextNode()
		{
			if (map.changes != expected)
				throw new ConcurrentModificationException("HashMap changed during iteration");

			if (next == null)
				throw new NoSuchElementException("End of HashMap");

			current = next;

			if (index < 0)
				next = current.nextLinked();
			else
			{
				next = current.next;
				advance();
			}

			return current;
		}

		public void remove()
		{
			if (current == null)
				throw new IllegalStateException("No current HashMap entry");

			if (map.changes != expected)
				throw new ConcurrentModificationException("HashMap changed during iteration");

			map.removeNode(current.key, current.hash, null, false);
			expected = map.changes;
			current = null;
		}
	}

	private static class KeyIterator<K, V> extends HashIterator<K, V> implements Iterator<K>
	{
		KeyIterator(HashMap<K, V> map)
		{
			super(map);
		}

		@Override
		public K next()
		{
			return nextNode().key;
		}
	}

	private static class ValueIterator<K, V> extends HashIterator<K, V> implements Iterator<V>
	{
		ValueIterator(HashMap<K, V> map)
		{
			super(map);
		}

		@Override
		public V next()
		{
			return nextNode().value;
		}
	}

	private static class EntryIterator<K, V> extends HashIterator<K, V> implements Iterator<Map.Entry<K, V>>
	{
		EntryIterator(HashMap<K, V> map)
		{
			super(map);
		}

		@Override
		public Map.Entry<K, V> next()
		{
			return nextNode();
		}
	}

	private static class Keys<K, V> extends AbstractSet<K>
	{
		private final HashMap<K, V> map;

		Keys(HashMap<K, V> map)
		{
			this.map = map;
		}

		@Override
		public int size()
		{
			return map.size;
		}

		@Override
		public void clear()
		{
			map.clear();
		}

		@Override
		public boolean contains(Object key)
		{
			return map.containsKey(key);
		}

		@Override
		public boolean remove(Object key)
		{
			return map.removeNode(key, hash(key), null, false) != null;
		}

		@Override
		public Iterator<K> iterator()
		{
			return new KeyIterator<K, V>(map);
		}
	}

	private static class Values<K, V> extends AbstractCollection<V>
	{
		private final HashMap<K, V> map;

		Values(HashMap<K, V> map)
		{
			this.map = map;
		}

		@Override
		public int size()
		{
			return map.size;
		}

		@Override
		public void clear()
		{
			map.clear();
		}

		@Override
		public boolean contains(Object value)
		{
			return map.containsValue(value);
		}

		@Override
		public Iterator<V> iterator()
		{
			return new ValueIterator<K, V>(map);
		}
	}

	private static class Entries<K, V> extends AbstractSet<Map.Entry<K, V>>
	{
		private final HashMap<K, V> map;

		Entries(HashMap<K, V> map)
		{
			this.map = map;
		}

		@Override
		public int size()
		{
			return map.size;
		}

		@Override
		public void clear()
		{
			map.clear();
		}

		@Override
		public boolean contains(Object value)
		{
			if (!(value instanceof Map.Entry<?, ?>))
				return false;

			Map.Entry<?, ?> entry = (Map.Entry<?, ?>) value;
			Object key = entry.getKey();
			Node<K, V> node = map.find(key);
			return node != null && equal(entry.getValue(), node.value);
		}

		@Override
		public boolean remove(Object value)
		{
			if (!(value instanceof Map.Entry<?, ?>))
				return false;

			Map.Entry<?, ?> entry = (Map.Entry<?, ?>) value;
			Object key = entry.getKey();
			return map.removeNode(key, hash(key), entry.getValue(), true) != null;
		}

		@Override
		public Iterator<Map.Entry<K, V>> iterator()
		{
			return new EntryIterator<K, V>(map);
		}
	}
}
