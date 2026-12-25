package rte;

/**
 * @author Konloch
 * @date 12/16/2026
 */
public final class WasmSystem
{
	@Import("jaxon")
	public static native long currentTimeMillis();

	@Import("jaxon")
	public static native long nanoTime();

	@Import("jaxon")
	public static native void printChar(int stream, int value);
}
