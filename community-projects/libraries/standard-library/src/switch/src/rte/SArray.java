package rte;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public class SArray
{
	public int length, _r_dim, _r_stdType;
	// Keep the first scalar element aligned for AAPCS64 long and pointer accesses.
	private int padding;
	public Object _r_unitType;
}
