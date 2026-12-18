package psp;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public final class Kernel
{
	@Link("sceKernelExitGame")
	public static native void exit();
}
