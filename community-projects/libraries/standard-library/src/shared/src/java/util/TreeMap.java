package java.util;

/**
 * @author Konloch
 * @date 12/16/2026
 */
public class TreeMap<K, V> implements Map<K, V>
{
	private Comparator<? super K> comparator;
	private Node<K, V> root;
	private int size, changes;
	private Set<K> keys;
	private Collection<V> values;
	private Set<Map.Entry<K, V>> entries;

	public TreeMap()
	{
	}

	public TreeMap(Comparator<? super K> comparator)
	{
		this.comparator = comparator;
	}

	public TreeMap(Map<? extends K, ? extends V> map)
	{
		putAll(map);
	}

	public TreeMap(TreeMap<K, ? extends V> map)
	{
		if (map == null)
			throw new NullPointerException("Missing map");

		comparator = map.comparator();
		putAll(map);
	}

	public Comparator<? super K> comparator()
	{
		return comparator;
	}

	private static boolean equal(Object a, Object b)
	{
		return a == b || a != null && a.equals(b);
	}

	@SuppressWarnings("unchecked")
	private int compare(Object first, Object second)
	{
		if (comparator != null)
			return ((Comparator) comparator).compare(first, second);

		if (first == null)
			throw new NullPointerException("Missing TreeMap key");

		return ((Comparable) first).compareTo(second);
	}

	private Node<K, V> find(Object key)
	{
		if (root == null && comparator == null)
		{
			if (key == null)
				throw new NullPointerException("Missing TreeMap key");

			if (!(key instanceof Comparable<?>))
				throw new ClassCastException("TreeMap key must be comparable");
		}

		Node<K, V> node = root;
		while (node != null)
		{
			int order = compare(key, node.key);
			if (order == 0)
				return node;

			node = order < 0 ? node.left : node.right;
		}

		return null;
	}

	public K firstKey()
	{
		if (root == null)
			throw new NoSuchElementException("Empty TreeMap");

		return root.first().key;
	}

	public K lastKey()
	{
		if (root == null)
			throw new NoSuchElementException("Empty TreeMap");

		return root.last().key;
	}

	public K lowerKey(K key)
	{
		return bound(key, false, false);
	}

	public K floorKey(K key)
	{
		return bound(key, false, true);
	}

	public K ceilingKey(K key)
	{
		return bound(key, true, true);
	}

	public K higherKey(K key)
	{
		return bound(key, true, false);
	}

	private K bound(K key, boolean higher, boolean inclusive)
	{
		K candidate = null;
		Node<K, V> node = root;
		while (node != null)
		{
			int order = compare(key, node.key);
			if (order == 0 && inclusive)
				return node.key;

			if (order < 0 || order == 0 && !higher)
			{
				if (higher)
					candidate = node.key;

				node = node.left;
			}
			else
			{
				if (!higher)
					candidate = node.key;

				node = node.right;
			}
		}

		return candidate;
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
		if (root == null)
			return false;

		for (Node<K, V> node = root.first(); node != null; node = node.next())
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

	private V put(K key, V value, boolean onlyIfAbsent)
	{
		Node<K, V> parent = null, node = root;
		int order = 0;
		while (node != null)
		{
			order = compare(key, node.key);
			if (order == 0)
			{
				if (onlyIfAbsent && node.value != null)
					return node.value;

				return node.setValue(value);
			}

			parent = node;
			node = order < 0 ? node.left : node.right;
		}

		if (parent == null)
		{
			compare(key, key);
			root = new Node<K, V>(key, value, null);
		}
		else
		{
			if (order < 0)
				parent.left = new Node<K, V>(key, value, parent);
			else
				parent.right = new Node<K, V>(key, value, parent);

			balance(parent);
		}

		size++;
		changes++;
		return null;
	}

	@Override
	public void putAll(Map<? extends K, ? extends V> map)
	{
		if (map == null)
			throw new NullPointerException("Missing map");

		Iterator<? extends Map.Entry<? extends K, ? extends V>> iterator = map.entrySet().iterator();
		while (iterator.hasNext())
		{
			Map.Entry<? extends K, ? extends V> entry = iterator.next();
			put(entry.getKey(), entry.getValue());
		}
	}

	private void replace(Node<K, V> node, Node<K, V> replacement)
	{
		Node<K, V> parent = node.parent;

		if (parent == null)
			root = replacement;
		else if (parent.left == node)
			parent.left = replacement;
		else
			parent.right = replacement;

		if (replacement != null)
			replacement.parent = parent;
	}

	private Node<K, V> rotateLeft(Node<K, V> node)
	{
		Node<K, V> pivot = node.right;
		replace(node, pivot);
		node.right = pivot.left;

		if (node.right != null)
			node.right.parent = node;

		pivot.left = node;
		node.parent = pivot;
		node.updateHeight();
		pivot.updateHeight();
		return pivot;
	}

	private Node<K, V> rotateRight(Node<K, V> node)
	{
		Node<K, V> pivot = node.left;
		replace(node, pivot);
		node.left = pivot.right;

		if (node.left != null)
			node.left.parent = node;

		pivot.right = node;
		node.parent = pivot;
		node.updateHeight();
		pivot.updateHeight();
		return pivot;
	}

	// Restore the AVL height bound from the changed subtree up to the root.
	private void balance(Node<K, V> node)
	{
		while (node != null)
		{
			int difference = node.difference();

			if (difference > 1)
			{
				if (node.left.difference() < 0)
					rotateLeft(node.left);

				node = rotateRight(node);
			}
			else if (difference < -1)
			{
				if (node.right.difference() > 0)
					rotateRight(node.right);

				node = rotateLeft(node);
			}
			else
				node.updateHeight();

			node = node.parent;
		}
	}

	private void removeNode(Node<K, V> node)
	{
		Node<K, V> parent = node.parent;

		if (node.left == null || node.right == null)
			replace(node, node.left == null ? node.right : node.left);
		else
		{
			// Move the successor itself so iterators keep their next entry.
			Node<K, V> successor = node.right.first();

			if (successor.parent == node)
				parent = successor;
			else
			{
				parent = successor.parent;
				replace(successor, successor.right);
				successor.right = node.right;
				node.right.parent = successor;
			}

			replace(node, successor);
			successor.left = node.left;
			node.left.parent = successor;
		}

		node.left = null;
		node.right = null;
		node.parent = null;
		size--;
		changes++;
		balance(parent);
	}

	@Override
	public V remove(Object key)
	{
		Node<K, V> node = find(key);

		if (node == null)
			return null;

		removeNode(node);
		return node.value;
	}

	@Override
	public void clear()
	{
		changes++;
		root = null;
		size = 0;
	}

	Iterator<K> descendingKeyIterator()
	{
		return new KeyIterator<K, V>(this, true);
	}

	K pollFirstKey()
	{
		if (root == null)
			return null;

		Node<K, V> node = root.first();
		removeNode(node);
		return node.key;
	}

	K pollLastKey()
	{
		if (root == null)
			return null;

		Node<K, V> node = root.last();
		removeNode(node);
		return node.key;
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
			TreeIterator<K, V> iterator = new TreeIterator<K, V>(this, false);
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
		TreeIterator<K, V> iterator = new TreeIterator<K, V>(this, false);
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

		TreeIterator<K, V> iterator = new TreeIterator<K, V>(this, false);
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

	private static class Node<K, V> implements Map.Entry<K, V>
	{
		final K key;
		V value;
		Node<K, V> left, right, parent;
		int height;

		Node(K key, V value, Node<K, V> parent)
		{
			this.key = key;
			this.value = value;
			this.parent = parent;
			height = 1;
		}

		void updateHeight()
		{
			int first = left == null ? 0 : left.height;
			int second = right == null ? 0 : right.height;
			height = (first > second ? first : second) + 1;
		}

		int difference()
		{
			return (left == null ? 0 : left.height) - (right == null ? 0 : right.height);
		}

		Node<K, V> first()
		{
			Node<K, V> node = this;
			while (node.left != null)
				node = node.left;

			return node;
		}

		Node<K, V> last()
		{
			Node<K, V> node = this;
			while (node.right != null)
				node = node.right;

			return node;
		}

		Node<K, V> next()
		{
			if (right != null)
				return right.first();

			Node<K, V> node = this;
			while (node.parent != null && node.parent.right == node)
				node = node.parent;

			return node.parent;
		}

		Node<K, V> previous()
		{
			if (left != null)
				return left.last();

			Node<K, V> node = this;
			while (node.parent != null && node.parent.left == node)
				node = node.parent;

			return node.parent;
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

	private static class TreeIterator<K, V>
	{
		private final TreeMap<K, V> map;
		private final boolean descending;
		private Node<K, V> next, current;
		private int expected;

		TreeIterator(TreeMap<K, V> map, boolean descending)
		{
			this.map = map;
			this.descending = descending;
			expected = map.changes;

			if (map.root != null)
				next = descending ? map.root.last() : map.root.first();
		}

		public boolean hasNext()
		{
			return next != null;
		}

		Node<K, V> nextNode()
		{
			if (map.changes != expected)
				throw new ConcurrentModificationException("TreeMap changed during iteration");

			if (next == null)
				throw new NoSuchElementException("End of TreeMap");

			current = next;
			next = descending ? current.previous() : current.next();
			return current;
		}

		public void remove()
		{
			if (current == null)
				throw new IllegalStateException("No current TreeMap entry");

			if (map.changes != expected)
				throw new ConcurrentModificationException("TreeMap changed during iteration");

			map.removeNode(current);
			expected = map.changes;
			current = null;
		}
	}

	private static class KeyIterator<K, V> extends TreeIterator<K, V> implements Iterator<K>
	{
		KeyIterator(TreeMap<K, V> map, boolean descending)
		{
			super(map, descending);
		}

		@Override
		public K next()
		{
			return nextNode().key;
		}
	}

	private static class ValueIterator<K, V> extends TreeIterator<K, V> implements Iterator<V>
	{
		ValueIterator(TreeMap<K, V> map)
		{
			super(map, false);
		}

		@Override
		public V next()
		{
			return nextNode().value;
		}
	}

	private static class EntryIterator<K, V> extends TreeIterator<K, V> implements Iterator<Map.Entry<K, V>>
	{
		EntryIterator(TreeMap<K, V> map)
		{
			super(map, false);
		}

		@Override
		public Map.Entry<K, V> next()
		{
			return nextNode();
		}
	}

	private static class Keys<K, V> extends AbstractSet<K>
	{
		private final TreeMap<K, V> map;

		Keys(TreeMap<K, V> map)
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
			Node<K, V> node = map.find(key);

			if (node == null)
				return false;

			map.removeNode(node);
			return true;
		}

		@Override
		public Iterator<K> iterator()
		{
			return new KeyIterator<K, V>(map, false);
		}
	}

	private static class Values<K, V> extends AbstractCollection<V>
	{
		private final TreeMap<K, V> map;

		Values(TreeMap<K, V> map)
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
		private final TreeMap<K, V> map;

		Entries(TreeMap<K, V> map)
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
			Node<K, V> node = map.find(key);

			if (node == null || !equal(entry.getValue(), node.value))
				return false;

			map.removeNode(node);
			return true;
		}

		@Override
		public Iterator<Map.Entry<K, V>> iterator()
		{
			return new EntryIterator<K, V>(map);
		}
	}
}
