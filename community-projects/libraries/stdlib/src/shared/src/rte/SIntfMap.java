package rte;

/**
 * @author S. Frenz
 * @since 7/18/2024
 */
public class SIntfMap
{
	public SIntfDesc owner;
	public SIntfMap next;

	static SIntfMap find(Object o, SIntfDesc dest, boolean asCast)
	{
		if (o == null)
			return null;

		for (SIntfMap map = o._r_type.implementations; map != null; map = map.next)
			if (map.owner == dest)
				return map;

		if (asCast)
			throw new ClassCastException();

		return null;
	}
}
