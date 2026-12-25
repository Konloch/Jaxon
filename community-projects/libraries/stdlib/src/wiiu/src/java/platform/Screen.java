package java.platform;

import java.awt.Frame;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import wiiu.GamePad;
import wiiu.Video;

/**
 * @author Konloch
 * @date 12/18/2026
 */
final class Screen
{
	static final boolean HAS_POINTER = true, RETAINS_FRAME = false;

	private static boolean opened, touching;
	private static int lastX, lastY;
	private static int sourceWidth, sourceHeight, width, height, offset;
	private static int[] columns;

	@Link
	private static native int memcpy(int dest, int source, int size);

	public static void open(int width, int height)
	{
		if (opened || width <= 0 || height <= 0)
			rte.DynamicRuntime.rtError();

		Video.init();
		sourceWidth = 0;
		opened = true;
	}

	public static void close()
	{
		if (!opened)
			return;

		Video.close();
		touching = false;
		opened = false;
	}

	public static void run(Frame frame)
	{
		frame.dispatchFocus(true);

		int previous = 0, status = -1;
		while (frame.isVisible() && Video.running())
		{
			int keys = GamePad.read();
			if ((keys & GamePad.MINUS) != 0)
				break;

			button(frame, previous, keys, GamePad.LEFT, KeyEvent.VK_LEFT);
			button(frame, previous, keys, GamePad.RIGHT, KeyEvent.VK_RIGHT);
			button(frame, previous, keys, GamePad.UP, KeyEvent.VK_UP);
			button(frame, previous, keys, GamePad.DOWN, KeyEvent.VK_DOWN);
			button(frame, previous, keys, GamePad.A | GamePad.PLUS, KeyEvent.VK_SPACE);
			button(frame, previous, keys, GamePad.B, KeyEvent.VK_ESCAPE);
			previous = keys;

			pointer(frame, GamePad.isTouched());
			if (!frame.isVisible())
				break;

			int current = keys & (GamePad.LEFT | GamePad.RIGHT | GamePad.A | GamePad.PLUS);
			if (touching)
				current |= 1;

			if (opened && current != status)
			{
				controls(current);
				status = current;
			}

			frame.dispatchFrame();
		}

		if (frame.isVisible())
			frame.dispatchClose();
	}

	private static void controls(int keys)
	{
		Video.clear(Video.GAMEPAD, 0x102038FF);
		Video.print(Video.GAMEPAD, 4, 2, "JAXON     /     GAMEPAD");
		Video.print(Video.GAMEPAD, 4, 5, "D-pad or left stick    Arrow keys");
		Video.print(Video.GAMEPAD, 4, 7, "A or Plus              Space");
		Video.print(Video.GAMEPAD, 4, 9, "Touch or drag          Mouse");
		Video.print(Video.GAMEPAD, 4, 11, "Minus                  Exit");
		Video.print(Video.GAMEPAD, 4, 15, (keys & GamePad.LEFT) != 0 ? "[ LEFT ]" : "  LEFT");
		Video.print(Video.GAMEPAD, 15, 15, (keys & GamePad.RIGHT) != 0 ? "[ RIGHT ]" : "  RIGHT");
		Video.print(Video.GAMEPAD, 27, 15, (keys & (GamePad.A | GamePad.PLUS)) != 0 ? "[ A ]" : "  A");
		Video.print(Video.GAMEPAD, 36, 15, touching ? "[ TOUCH ]" : "  TOUCH");
		Video.flip(Video.GAMEPAD);
	}

	private static void button(Frame frame, int previous, int keys, int mask, int code)
	{
		boolean pressed = (keys & mask) != 0;
		if (pressed != ((previous & mask) != 0))
			frame.dispatchKey(pressed ? KeyEvent.KEY_PRESSED : KeyEvent.KEY_RELEASED, code, KeyEvent.CHAR_UNDEFINED, 0);
	}

	private static void pointer(Frame frame, boolean pressed)
	{
		if (pressed)
		{
			int x = GamePad.getX() * frame.getWidth() / GamePad.WIDTH;
			int y = GamePad.getY() * frame.getHeight() / GamePad.HEIGHT;

			if (!touching)
				frame.dispatchMouse(MouseEvent.MOUSE_PRESSED, x, y, MouseEvent.BUTTON1, InputEvent.BUTTON1_DOWN_MASK);
			else if (x != lastX || y != lastY)
				frame.dispatchMouse(MouseEvent.MOUSE_DRAGGED, x, y, MouseEvent.NOBUTTON, InputEvent.BUTTON1_DOWN_MASK, x - lastX, y - lastY);

			lastX = x;
			lastY = y;
		}
		else if (touching)
			frame.dispatchMouse(MouseEvent.MOUSE_RELEASED, lastX, lastY, MouseEvent.BUTTON1, 0);

		touching = pressed;
	}

	private static void resize(int imageWidth, int imageHeight)
	{
		sourceWidth = imageWidth;
		sourceHeight = imageHeight;
		int screenWidth = Video.getWidth(), screenHeight = Video.getHeight();
		width = Math.min(screenWidth, screenHeight * imageWidth / imageHeight);
		height = Math.min(screenHeight, screenWidth * imageHeight / imageWidth);
		offset = (screenHeight - height) / 2 * Video.getStride() + (screenWidth - width) / 2 * 4;

		if (columns == null || columns.length < screenWidth)
			columns = new int[screenWidth];

		for (int x = 0; x < width; x++)
			columns[x] = x * imageWidth / width;
	}

	public static void present(BufferedImage image)
	{
		if (!opened)
			return;

		if (sourceWidth != image.getWidth() || sourceHeight != image.getHeight())
			resize(image.getWidth(), image.getHeight());

		DataBufferInt buffer = image.getRaster().getDataBuffer();
		int[] pixels = buffer.getData();
		int start = buffer.getOffset();
		boolean rgb = image.getType() == BufferedImage.TYPE_INT_ARGB || image.getType() == BufferedImage.TYPE_INT_RGB;

		Video.clear(Video.TV, 0x000000FF);
		int dest = Video.getBuffer() + offset, pitch = Video.getStride();
		int previous = -1;
		for (int y = 0; y < height; y++)
		{
			int line = y * sourceHeight / height;
			if (line == previous)
				memcpy(dest, dest - pitch, width * 4);
			else if (rgb)
			{
				int row = start + line * sourceWidth;
				for (int x = 0; x < width; x++)
					MAGIC.wMem32(dest + x * 4, pixels[row + columns[x]] << 8 | 255);
			}
			else
			{
				for (int x = 0; x < width; x++)
					MAGIC.wMem32(dest + x * 4, image.getRGB(columns[x], line) << 8 | 255);
			}

			previous = line;
			dest += pitch;
		}

		Video.flip(Video.TV);
	}
}
