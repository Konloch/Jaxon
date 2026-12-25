package sjc.backend;

import sjc.compbase.AccVar;

/**
 * A counted map from one or two sources to destination[i]. All accesses use the
 * same index, so even identical arrays have no loop-carried dependence.
 */
public class VectorLoop
{
	public AccVar source, source2, destination, counter, bound;
	public AccVar position;
	public int reset;
	public int boundValue, lengthOffset, dataOffset, elementSize;
	public boolean arrayLength, floating;
	public int sourceOffset = AccVar.INV_RELOFF;
	public int countOffset = AccVar.INV_RELOFF;
	public VectorOp result;
}
