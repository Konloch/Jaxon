package java.platform;

/**
 * @author Konloch
 * @date 12/22/2026
 */
class IosSurface
{
	private static final int ALPHA_NONE_SKIP_LAST = 5;
	private static long context;
	private static int width, height;

	static void close()
	{
		if (context != 0)
		{
			CGContextRelease(context);
			context = 0;
		}
	}

	private static void create(int w, int h)
	{
		long space = CGColorSpaceCreateDeviceRGB();

		try
		{
			if (space == 0)
				throw new RuntimeException("Could not create iOS color space");

			long next = CGBitmapContextCreate(0, w, h, 8, w * 4L, space, ALPHA_NONE_SKIP_LAST);

			if (next == 0)
				throw new RuntimeException("Could not create iOS framebuffer");

			close();
			context = next;
			width = w;
			height = h;
		}
		finally
		{
			if (space != 0)
				CGColorSpaceRelease(space);
		}
	}

	private static void scale(long dest, int[] pixels, int offset, int w, int h)
	{
		for (int y = 0; y < height; y++)
		{
			int start = offset + (int) ((long) y * h / height) * w;
			for (int x = 0; x < width; x++)
			{
				MAGIC.wMem32(dest, pixels[start + (int) ((long) x * w / width)]);
				dest += 4;
			}
		}
	}

	static void present(long view, int[] pixels, int offset, int w, int h, int columns, int rows)
	{
		// UIKit fits the image to the device. Match the logical canvas used for touch input.
		boolean fit = (long) w * rows == (long) h * columns;
		int targetWidth = fit ? w : columns, targetHeight = fit ? h : rows;

		if (context == 0 || width != targetWidth || height != targetHeight)
			create(targetWidth, targetHeight);

		// ABGR words are RGBA bytes on ARM64. UIKit retains the image past this frame.
		long dest = CGBitmapContextGetData(context);

		if (fit)
			memcpy(dest, MAGIC.addr(pixels[offset]), w * 4L * h);
		else
			scale(dest, pixels, offset, w, h);

		long image = CGBitmapContextCreateImage(context);

		try
		{
			if (image == 0)
				throw new RuntimeException("Could not snapshot iOS framebuffer");

			IOS.send(view, "setImage:", IOS.send(IOS.type("UIImage"), "imageWithCGImage:", image));
		}
		finally
		{
			if (image != 0)
				CGImageRelease(image);
		}
	}

	@Import("/System/Library/Frameworks/CoreGraphics.framework/CoreGraphics")
	private static native long CGColorSpaceCreateDeviceRGB();

	@Import("/System/Library/Frameworks/CoreGraphics.framework/CoreGraphics")
	private static native void CGColorSpaceRelease(long space);

	@Import("/System/Library/Frameworks/CoreGraphics.framework/CoreGraphics")
	private static native long CGBitmapContextCreate(long data, long width, long height, long bits, long stride,
			long space, int format);

	@Import("/System/Library/Frameworks/CoreGraphics.framework/CoreGraphics")
	private static native long CGBitmapContextGetData(long context);

	@Import("/System/Library/Frameworks/CoreGraphics.framework/CoreGraphics")
	private static native long CGBitmapContextCreateImage(long context);

	@Import("/System/Library/Frameworks/CoreGraphics.framework/CoreGraphics")
	private static native void CGContextRelease(long context);

	@Import("/System/Library/Frameworks/CoreGraphics.framework/CoreGraphics")
	private static native void CGImageRelease(long image);

	@Import("/usr/lib/libSystem.B.dylib")
	static native long memcpy(long destination, long source, long size);
}
