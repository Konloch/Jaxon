package rte;

/**
 * @author S. Frenz
 * @since 7/18/2024
 */
public class SArray implements Cloneable
{
	public int length, _r_dim, _r_stdType;
	public Object _r_unitType;

	@Override
	public String toString()
	{
		// Primitive array descriptors follow the compiler's StdTypes order.
		String types = "BSCIJFDZ";

		if (_r_unitType != null || _r_stdType < 1 || _r_stdType > types.length())
			return super.toString();

		StringBuilder name = new StringBuilder(_r_dim + 10);
		for (int i = 0; i < _r_dim; i++)
			name.append('[');

		name.append(types.charAt(_r_stdType - 1));
		name.append('@');
		name.append(Integer.toHexString(hashCode()));
		return name.toString();
	}

	static boolean check(SArray o, int stdType, Object unitType, int arrDim, boolean asCast)
	{
		if (o == null)
			return asCast;

		//The compiler passes any object here, including instances that are not arrays.
		if (o._r_type == MAGIC.clssDesc("SArray") && matches(o, stdType, unitType, arrDim))
			return true;

		if (asCast)
			throw new ClassCastException();

		return false;
	}

	static void checkStore(SArray dest, SArray newEntry)
	{
		//The compiler also passes ordinary objects as newEntry.
		if (newEntry == null)
			return;

		boolean valid;

		if (dest._r_dim > 1)
			valid = check(newEntry, dest._r_stdType, dest._r_unitType, dest._r_dim - 1, false);
		else if (dest._r_unitType == null)
			valid = false;
		else if (dest._r_unitType._r_type == MAGIC.clssDesc("SClassDesc"))
			valid = SClassDesc.check(newEntry, (SClassDesc) dest._r_unitType, false);
		else
			valid = SIntfMap.find(newEntry, (SIntfDesc) dest._r_unitType, false) != null;

		if (!valid)
			throw new ArrayStoreException();
	}

	private static boolean matches(SArray o, int stdType, Object unitType, int arrDim)
	{
		if (o._r_dim < arrDim)
			return false;

		//A deeper array contains arrays at the requested dimension.
		if (o._r_dim > arrDim)
			return unitType == MAGIC.clssDesc("Object") || unitType == MAGIC.clssDesc("SArray") ||
					unitType != null && unitType._r_type == MAGIC.clssDesc("SIntfDesc") && SIntfMap.find(o, (SIntfDesc) unitType, false) != null;

		if (unitType == null)
			return o._r_unitType == null && o._r_stdType == stdType;

		//Reference arrays use the component descriptor for both new and constant arrays.
		if (o._r_unitType == null)
			return false;

		if (o._r_unitType == unitType || unitType == MAGIC.clssDesc("Object"))
			return true;

		if (o._r_unitType._r_type == MAGIC.clssDesc("SIntfDesc"))
		{
			SIntfDesc[] parents = ((SIntfDesc) o._r_unitType).parents;

			if (parents == null)
				return false;

			for (int i = 0; i < parents.length; i++)
				if (parents[i] == unitType)
					return true;

			return false;
		}

		SClassDesc clss = (SClassDesc) o._r_unitType;
		for (SIntfMap map = clss.implementations; map != null; map = map.next)
			if (map.owner == unitType)
				return true;

		for (clss = clss.parent; clss != null; clss = clss.parent)
			if (clss == unitType)
				return true;

		return false;
	}
}
