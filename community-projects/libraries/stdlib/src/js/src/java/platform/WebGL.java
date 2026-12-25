package java.platform;

import java.awt.Canvas;
import rte.WasmHost;

/**
 * WebGL 2 on the JavaScript platform. Buffer offsets and sizes are in bytes.
 * Object handles belong to one context and expire on context loss.
 *
 * @author Konloch
 * @date 12/21/2026
 */
public final class WebGL
{
	private static Canvas target;

	private WebGL()
	{
	}

	public static long address(Object array)
	{
		long address = WasmHost.__jaxon_data(array);

		if (MAGIC.ptrSize == 4)
			address &= 0xFFFFFFFFL;

		return address;
	}

	private static char[] chars(String value)
	{
		char[] text = new char[value.length() + 1];
		for (int i = 0; i < value.length(); i++)
			text[i] = value.charAt(i);

		return text;
	}

	public static boolean open(String title, int width, int height)
	{
		char[] text = chars(title);
		return open(address(text), title.length(), width, height);
	}

	public static boolean open(String title, int width, int height, Canvas canvas)
	{
		if (canvas == null)
			throw new NullPointerException("Missing WebGL canvas");

		if (!open(title, width, height))
			return false;

		canvas.setSize(width, height);
		target = canvas;
		startTouch();
		return true;
	}

	@Import("input")
	private static native void startTouch();

	@Export
	public static void webglTouch(int id, int pointerId, int x, int y)
	{
		if (target != null)
			target.dispatchTouch(id, pointerId, x, y);
	}

	@Export
	public static void webglClosed()
	{
		target = null;
	}

	public static int program(String vertex, String fragment)
	{
		char[] v = chars(vertex), f = chars(fragment);
		return program(address(v), vertex.length(), address(f), fragment.length());
	}

	public static int uniform(int program, String name)
	{
		char[] text = chars(name);
		return uniform(program, address(text), name.length());
	}

	@Import("webgl")
	private static native boolean open(long title, int length, int width, int height);

	@Import("webgl")
	private static native int program(long vertex, int vertexLength, long fragment, int fragmentLength);

	@Import("webgl")
	private static native int uniform(int program, long name, int length);

	@Import("webgl")
	public static native void start();

	@Import("webgl")
	public static native void close();

	@Import("webgl")
	public static native void useProgram(int program);

	@Import("webgl")
	public static native void uniformMatrix4fv(int location, long address);

	@Import("webgl")
	public static native void uniform1i(int location, int value);

	@Import("webgl")
	public static native int createBuffer();

	@Import("webgl")
	public static native void bindBuffer(int target, int buffer);

	@Import("webgl")
	public static native void bufferData(int target, long address, int size, int usage);

	@Import("webgl")
	public static native void enableVertexAttribArray(int index);

	@Import("webgl")
	public static native void vertexAttribPointer(int index, int size, int type, boolean normalized, int stride, int offset);

	@Import("webgl")
	public static native int createTexture();

	@Import("webgl")
	public static native void bindTexture(int target, int texture);

	@Import("webgl")
	public static native void texParameteri(int target, int name, int value);

	@Import("webgl")
	public static native void texImageRGBA(int width, int height, long address);

	@Import("webgl")
	public static native void enable(int capability);

	@Import("webgl")
	public static native void disable(int capability);

	@Import("webgl")
	public static native void viewport(int x, int y, int width, int height);

	@Import("webgl")
	public static native void clearColor(float red, float green, float blue, float alpha);

	@Import("webgl")
	public static native void clear(int mask);

	@Import("webgl")
	public static native void drawElements(int mode, int count, int type, int offset);

	@Import("webgl")
	public static native void drawArrays(int mode, int first, int count);

	@Import("webgl")
	public static native void release(int handle);
}
