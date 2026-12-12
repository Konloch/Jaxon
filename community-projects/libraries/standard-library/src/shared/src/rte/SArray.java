package rte;

/**
 * @author S. Frenz
 * @since 7/18/2024
 */
public class SArray
{
	public int length, _r_dim, _r_stdType;
	public Object _r_unitType;

	static boolean check(SArray o, int stdType, Object unitType, int arrDim, boolean asCast)
	{
		if (o == null)
			return asCast;

		//The compiler passes any object here, including instances that are not arrays.
		if (o._r_type == MAGIC.clssDesc("SArray") && matches(o, stdType, unitType, arrDim))
			return true;

		if (asCast)
			DynamicRuntime.rtError();

		return false;
	}

	private static boolean matches(SArray o, int stdType, Object unitType, int arrDim)
	{
		if (o._r_dim < arrDim)
			return false;

		//A deeper array contains arrays at the requested dimension.
		if (o._r_dim > arrDim)
			return unitType == MAGIC.clssDesc("Object") || unitType == MAGIC.clssDesc("SArray");

		if (unitType == null)
			return o._r_unitType == null && o._r_stdType == stdType;

		//Reference arrays use the component descriptor for both new and constant arrays.
		if (o._r_unitType == null)
			return false;

		if (o._r_unitType == unitType || unitType == MAGIC.clssDesc("Object"))
			return true;

		if (o._r_unitType._r_type != MAGIC.clssDesc("SClassDesc"))
			return false;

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
