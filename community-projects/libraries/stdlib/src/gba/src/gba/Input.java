package gba;

/**
 * @author Konloch
 * @date 12/19/2026
 */
public class Input
{
	public static final int A = 1, START = 8, RIGHT = 16, LEFT = 32;

	@Link
	public static native void scanKeys();

	@Link
	public static native char keysHeld();

	@Link
	public static native char keysDown();
}
