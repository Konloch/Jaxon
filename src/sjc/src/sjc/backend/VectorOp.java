package sjc.backend;

/**
 * Lane operations use Ops arithmetic and shift codes. C_GT produces an
 * all-ones mask for true and zero for false.
 */
public class VectorOp
{
	// LOAD selects source 0 or 1. Floating constants retain their raw bits.
	public final static int LOAD = 1, CONST = 2, MIN = 3, MAX = 4;

	public int op, value;
	public VectorOp left, right;

	public VectorOp(int op, VectorOp left, VectorOp right)
	{
		this.op = op;
		this.left = left;
		this.right = right;
	}
}
