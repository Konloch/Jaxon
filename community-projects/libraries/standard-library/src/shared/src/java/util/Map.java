package java.util;

/**
 * @author Konloch
 * @since 12/11/2026
 */
public interface Map<K, V>
{
	interface Entry<K, V>
	{
		K getKey();

		V getValue();

		V setValue(V value);
	}

	int size();

	boolean isEmpty();

	boolean containsKey(Object key);

	boolean containsValue(Object value);

	V get(Object key);

	V getOrDefault(Object key, V defaultValue);

	V put(K key, V value);

	V putIfAbsent(K key, V value);

	V remove(Object key);

	void putAll(Map<? extends K, ? extends V> map);

	void clear();

	Set<K> keySet();

	Collection<V> values();

	Set<Map.Entry<K, V>> entrySet();
}
