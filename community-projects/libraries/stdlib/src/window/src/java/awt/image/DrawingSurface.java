package java.awt.image;

import java.platform.FrameBuffer;

/**
 * Owns the writable image used by a component between paints.
 *
 * @author Konloch
 * @date 12/20/2026
 */
public final class DrawingSurface
{
	public final BufferedImage image;
	public final FrameBuffer buffer;

	private DrawingSurface(int width, int height, int type, int[] pixels)
	{
		image = new BufferedImage(width, height, type, pixels, 0);
		image.getRaster().resizable = true;
		buffer = FrameBuffer.wrap(image);
	}

	public static DrawingSurface resize(DrawingSurface surface, int width, int height, int type)
	{
		if (surface != null && surface.image.getType() != type)
			throw new IllegalArgumentException("Invalid surface type");

		int[] previous = surface == null ? null : surface.image.getRaster().getDataBuffer().getData();
		int[] pixels = DataBufferInt.ensureCapacity(previous, width, height);

		if (pixels != previous)
			return new DrawingSurface(width, height, type, pixels);

		int size = width * height;
		for (int i = 0; i < size; i++)
			pixels[i] = 0;

		WritableRaster raster = surface.image.getRaster();
		raster.width = width;
		raster.height = height;
		raster.getDataBuffer().size = size;
		return surface;
	}
}
