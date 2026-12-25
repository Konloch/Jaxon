package java.awt.image;

/**
 * @author Konloch
 * @date 12/17/2026
 */
public class WritableRaster extends Raster
{
	WritableRaster(int width, int height, DataBufferInt data)
	{
		super(width, height, data);
	}
}
