package java.platform;

import java.awt.Frame;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import ogc.Input;
import ogc.Video;

/**
 * @author Konloch
 * @date 12/18/2026
 */
final class Screen
{
	static final boolean HAS_POINTER = Input.HAS_POINTER, RETAINS_FRAME = false;

	private static boolean opened;
	private static int[] columns;
	private static int sourceWidth;
	private static BufferedImage previousImage;
	private static int previousTop, previousBottom;

	public static void open(int width, int height)
	{
		if (opened || width <= 0 || height <= 0)
			rte.DynamicRuntime.rtError();

		Video.init();
		Input.init(true);
		opened = true;
	}

	public static void close()
	{
		if (!opened)
			return;

		Input.close();
		previousImage = null;
		opened = false;
	}

	public static void run(Frame frame)
	{
		frame.dispatchFocus(true);

		int previous = 0, lastX = 0, lastY = 0;
		while (frame.isVisible())
		{
			int keys = Input.read();
			if ((keys & Input.Z) != 0)
				break;

			button(frame, previous, keys, Input.LEFT, KeyEvent.VK_LEFT);
			button(frame, previous, keys, Input.RIGHT, KeyEvent.VK_RIGHT);
			button(frame, previous, keys, Input.UP, KeyEvent.VK_UP);
			button(frame, previous, keys, Input.DOWN, KeyEvent.VK_DOWN);
			button(frame, previous, keys, Input.A | Input.START, KeyEvent.VK_SPACE);
			button(frame, previous, keys, Input.B, KeyEvent.VK_ESCAPE);

			boolean pressed = (keys & Input.CLICK) != 0;
			boolean held = (previous & Input.CLICK) != 0;

			if ((keys & Input.POINTER) != 0)
			{
				int x = Math.min(frame.getWidth() - 1, Input.x * frame.getWidth() / Video.getWidth());
				int y = Math.min(frame.getHeight() - 1, Input.y * frame.getHeight() / Video.getHeight());

				if (pressed && !held)
					frame.dispatchMouse(MouseEvent.MOUSE_PRESSED, x, y, MouseEvent.BUTTON1, InputEvent.BUTTON1_DOWN_MASK);
				else if (x != lastX || y != lastY)
					frame.dispatchMouse(pressed ? MouseEvent.MOUSE_DRAGGED : MouseEvent.MOUSE_MOVED, x, y,
							MouseEvent.NOBUTTON, pressed ? InputEvent.BUTTON1_DOWN_MASK : 0, x - lastX, y - lastY);

				lastX = x;
				lastY = y;
			}

			if (!pressed && held)
				frame.dispatchMouse(MouseEvent.MOUSE_RELEASED, lastX, lastY, MouseEvent.BUTTON1, 0);

			previous = keys;

			if (frame.isVisible())
				frame.dispatchFrame();
		}

		if (frame.isVisible())
			frame.dispatchClose();
	}

	private static void button(Frame frame, int previous, int keys, int mask, int code)
	{
		boolean pressed = (keys & mask) != 0;
		if (pressed != ((previous & mask) != 0))
			frame.dispatchKey(pressed ? KeyEvent.KEY_PRESSED : KeyEvent.KEY_RELEASED, code, KeyEvent.CHAR_UNDEFINED, 0);
	}

	// One big-endian XFB word contains Y0, Cb, Y1, Cr. Reuse it for repeated pairs.
	// The caller's argument pointer is saved at 4(r29), last argument first.
	private static void convert(int source, int map, int dest, int pairs, int bgr)
	{
		MAGIC.inline32(0x819D0004); //lwz r12,4(r29)
		MAGIC.inline32(0x806C0010); //lwz r3,16(r12)
		MAGIC.inline32(0x808C000C); //lwz r4,12(r12)
		MAGIC.inline32(0x80AC0008); //lwz r5,8(r12)
		MAGIC.inline32(0x80CC0004); //lwz r6,4(r12)
		MAGIC.inline32(0x80EC0000); //lwz r7,0(r12)
		MAGIC.inline32(0x7CC903A6); //mtctr r6
		MAGIC.inline32(0x2F870000); //cmpwi cr7,r7,0
		MAGIC.inline32(0x39000000); //li r8,0
		MAGIC.inline32(0x39200000); //li r9,0
		MAGIC.inline32(0x3D401080); //lis r10,0x1080
		MAGIC.inline32(0x614A1080); //ori r10,r10,0x1080

		// pair:
		MAGIC.inline32(0x80C40000); //lwz r6,0(r4)
		MAGIC.inline32(0x80E40004); //lwz r7,4(r4)
		MAGIC.inline32(0x38840008); //addi r4,r4,8
		MAGIC.inline32(0x7CC3302E); //lwzx r6,r3,r6
		MAGIC.inline32(0x7CE3382E); //lwzx r7,r3,r7
		MAGIC.inline32(0x419E001C); //beq cr7,rgb
		MAGIC.inline32(0x54C0803E); //rotlwi r0,r6,16
		MAGIC.inline32(0x5006021E); //rlwimi r6,r0,0,8,15
		MAGIC.inline32(0x5006063E); //rlwimi r6,r0,0,24,31
		MAGIC.inline32(0x54E0803E); //rotlwi r0,r7,16
		MAGIC.inline32(0x5007021E); //rlwimi r7,r0,0,8,15
		MAGIC.inline32(0x5007063E); //rlwimi r7,r0,0,24,31

		// rgb:
		MAGIC.inline32(0x7C064000); //cmpw r6,r8
		MAGIC.inline32(0x7C874800); //cmpw cr1,r7,r9
		MAGIC.inline32(0x4C423202); //crand 2,2,6
		MAGIC.inline32(0x418200B0); //beq store
		MAGIC.inline32(0x7CC83378); //mr r8,r6
		MAGIC.inline32(0x7CE93B78); //mr r9,r7

		// Y = (66R + 129G + 25B + 4224) >> 8
		MAGIC.inline32(0x5506863E); //rlwinm r6,r8,16,24,31
		MAGIC.inline32(0x5527863E); //rlwinm r7,r9,16,24,31
		MAGIC.inline32(0x1D460042); //mulli r10,r6,66
		MAGIC.inline32(0x1D670042); //mulli r11,r7,66
		MAGIC.inline32(0x7CC63A14); //add r6,r6,r7
		MAGIC.inline32(0x5507C63E); //rlwinm r7,r8,24,24,31
		MAGIC.inline32(0x552CC63E); //rlwinm r12,r9,24,24,31
		MAGIC.inline32(0x1C070081); //mulli r0,r7,129
		MAGIC.inline32(0x7D4A0214); //add r10,r10,r0
		MAGIC.inline32(0x1C0C0081); //mulli r0,r12,129
		MAGIC.inline32(0x7D6B0214); //add r11,r11,r0
		MAGIC.inline32(0x7CE76214); //add r7,r7,r12
		MAGIC.inline32(0x550C063E); //clrlwi r12,r8,24
		MAGIC.inline32(0x5520063E); //clrlwi r0,r9,24
		MAGIC.inline32(0x1D8C0019); //mulli r12,r12,25
		MAGIC.inline32(0x1C000019); //mulli r0,r0,25
		MAGIC.inline32(0x7D4A6214); //add r10,r10,r12
		MAGIC.inline32(0x7D6B0214); //add r11,r11,r0
		MAGIC.inline32(0x394A1080); //addi r10,r10,4224
		MAGIC.inline32(0x396B1080); //addi r11,r11,4224
		MAGIC.inline32(0x554A800E); //rlwinm r10,r10,16,0,7
		MAGIC.inline32(0x516A042E); //rlwimi r10,r11,0,16,23

		// r6, r7 and r11 hold the sums of red, green and blue across both pixels.
		MAGIC.inline32(0x550B063E); //clrlwi r11,r8,24
		MAGIC.inline32(0x5520063E); //clrlwi r0,r9,24
		MAGIC.inline32(0x7D6B0214); //add r11,r11,r0

		// Cb = (112B - 38R - 74G + 65792) >> 9
		MAGIC.inline32(0x1D8B0070); //mulli r12,r11,112
		MAGIC.inline32(0x1C06FFDA); //mulli r0,r6,-38
		MAGIC.inline32(0x7D8C0214); //add r12,r12,r0
		MAGIC.inline32(0x1C07FFB6); //mulli r0,r7,-74
		MAGIC.inline32(0x7D8C0214); //add r12,r12,r0
		MAGIC.inline32(0x3D8C0001); //addis r12,r12,1
		MAGIC.inline32(0x398C0100); //addi r12,r12,256
		MAGIC.inline32(0x518A3A1E); //rlwimi r10,r12,7,8,15

		// Cr = (112R - 94G - 18B + 65792) >> 9
		MAGIC.inline32(0x1D860070); //mulli r12,r6,112
		MAGIC.inline32(0x1C07FFA2); //mulli r0,r7,-94
		MAGIC.inline32(0x7D8C0214); //add r12,r12,r0
		MAGIC.inline32(0x1C0BFFEE); //mulli r0,r11,-18
		MAGIC.inline32(0x7D8C0214); //add r12,r12,r0
		MAGIC.inline32(0x3D8C0001); //addis r12,r12,1
		MAGIC.inline32(0x398C0100); //addi r12,r12,256
		MAGIC.inline32(0x518ABE3E); //rlwimi r10,r12,23,24,31

		// store:
		MAGIC.inline32(0x91450000); //stw r10,0(r5)
		MAGIC.inline32(0x38A50004); //addi r5,r5,4
		MAGIC.inline32(0x4200FF0C); //bdnz pair
	}

	public static void present(BufferedImage image)
	{
		if (opened)
			present(image, 0, image.getHeight());
	}

	static void present(BufferedImage image, int top, int bottom)
	{
		if (!opened)
			return;

		int imageWidth = image.getWidth(), imageHeight = image.getHeight();

		if (previousImage != image)
		{
			previousImage = image;
			top = 0;
			bottom = imageHeight;
			previousTop = top;
			previousBottom = bottom;
		}
		else if (top >= bottom)
		{
			Video.waitForVBlank();
			return;
		}

		// The back buffer missed the last swap. Include those rows in this pass.
		int first = top < previousTop ? top : previousTop;
		int end = bottom > previousBottom ? bottom : previousBottom;
		previousTop = top;
		previousBottom = bottom;

		int width = Video.getWidth(), height = Video.getHeight();
		int stride = Video.getStride(), dest = Video.getBackBuffer();
		DataBufferInt buffer = image.getRaster().getDataBuffer();
		int[] pixels = buffer.getData();
		int offset = buffer.getOffset();
		int bgr = image.getType() == BufferedImage.TYPE_INT_BGR || image.getType() == BufferedImage.TYPE_INT_ABGR ? 1 : 0;

		if (columns == null)
			columns = new int[width];

		if (sourceWidth != imageWidth)
		{
			for (int x = 0; x < width; x++)
				columns[x] = x * imageWidth / width * 4;

			sourceWidth = imageWidth;
		}

		// Round both edges up to invert the nearest-neighbor row selection.
		first = (first * height + imageHeight - 1) / imageHeight;
		end = (end * height + imageHeight - 1) / imageHeight;
		dest += first * stride;

		int map = MAGIC.addr(columns[0]);
		for (int y = first; y < end; y++)
		{
			int line = y * imageHeight / height;
			int row = offset + line * imageWidth;
			convert(MAGIC.addr(pixels[row]), map, dest, width >> 1, bgr);
			dest += stride;
		}

		Video.swap();
	}
}
