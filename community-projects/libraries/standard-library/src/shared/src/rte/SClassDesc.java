package rte;

/**
 * @author S. Frenz
 * @since 7/18/2024
 */
public class SClassDesc
{
	public SClassDesc parent;
	public SIntfMap implementations;
	public int genericOffset;

	static boolean check(Object o, SClassDesc dest, boolean asCast)
	{
		if (o == null)
			return asCast;

		for (SClassDesc check = o._r_type; check != null; check = check.parent)
			if (check == dest)
				return true;

		if (asCast)
			throw new ClassCastException();

		return false;
	}

	public static int genericType(Object value)
	{
		if (value == null)
			return 0;

		if (value._r_type == MAGIC.clssDesc("SArray"))
			return ((SArray) value)._r_stdType;

		int offset = value._r_type.genericOffset;

		if (offset == 0)
			return 0;

		return MAGIC.rMem32(MAGIC.cast2Ref(value) + offset - 1);
	}

	public static boolean genericCheck(Object value, Object unit, int baseType, int dim, int[] types, boolean asCast)
	{
		if (value == null)
			return asCast;

		if (types != null)
		{
			int type = genericType(value);

			if (type > 0)
			{
				for (int i = 0; i < types.length; i++)
					if (type == types[i])
						return true;
			}
		}
		else if (dim > 0)
		{
			if (value._r_type == MAGIC.clssDesc("SArray"))
				return DynamicRuntime.isArray((SArray) value, baseType, unit, dim, asCast);
		}
		else if (unit._r_type == MAGIC.clssDesc("SClassDesc"))
			return DynamicRuntime.isInstance(value, (SClassDesc) unit, asCast);
		else
			return DynamicRuntime.isImplementation(value, (SIntfDesc) unit, asCast) != null;

		if (asCast)
			throw new ClassCastException();

		return false;
	}
}
