package app;

/**
 * @author Konloch
 * @date 12/17/2026
 */
class Game
{
	static final int WIDTH = 640, HEIGHT = 480;
	@CompileTime
	private static final boolean GBA = MAGIC.getPlatform().equals("gba");
	static final int IMAGE_WIDTH = GBA ? 240 : WIDTH, IMAGE_HEIGHT = GBA ? 160 : HEIGHT;
	private static final int LEFT = 41, RIGHT = 599, TOP = 105;
	private static final int COLUMNS = 18, ROWS = 6, BRICK_WIDTH = 31, BRICK_HEIGHT = 12, BRICK_TOP = 152;
	private static final int PADDLE_Y = 408, PADDLE_HALF_WIDTH = 31, BALL_RADIUS = 4;
	private static final int READY = 0, PLAYING = 1, PAUSED = 2, LOST = 3, WON = 4;
	private static final int GREY = 0xFFA4A4A4, RED = 0xFFD65361;
	private final int[] colors = {RED, 0xFFDF7746, 0xFFE49C3D, 0xFFE2CD45, 0xFF75BA53, 0xFF6068CA};
	private final boolean[] bricks = new boolean[COLUMNS * ROWS];
	private final int[] pixels;
	private int state, score, lives, remaining, paddle;
	private int x, y, dx, dy;
	boolean left, right;

	Game(int[] pixels)
	{
		this.pixels = pixels;
		reset();
	}

	private void reset()
	{
		score = 0;
		lives = 3;
		remaining = bricks.length;

		for (int i = 0; i < bricks.length; i++)
			bricks[i] = true;

		state = READY;
		move(WIDTH / 2);
	}

	void move(int center)
	{
		if (state != READY && state != PLAYING)
			return;

		paddle = center;

		if (paddle < LEFT + PADDLE_HALF_WIDTH)
			paddle = LEFT + PADDLE_HALF_WIDTH;
		else if (paddle > RIGHT - PADDLE_HALF_WIDTH)
			paddle = RIGHT - PADDLE_HALF_WIDTH;

		if (state == READY)
		{
			x = paddle * 8;
			y = (PADDLE_Y - 20) * 8;
		}
	}

	void action()
	{
		if (state == PLAYING)
		{
			pause();
			return;
		}

		if (state == LOST || state == WON)
			reset();

		if (state == READY)
		{
			dx = paddle > WIDTH / 2 ? -4 : 4;
			dy = -7;
		}

		state = PLAYING;
	}

	void pause()
	{
		left = right = false;

		if (state == PLAYING)
			state = PAUSED;
	}

	void step()
	{
		if (left != right)
			move(paddle + (left ? -7 : 7));

		if (state != PLAYING)
			return;

		// A substep moves at most one pixel. Positions are in eighths of a pixel.
		int speed = 4 + (bricks.length - remaining) / 20;
		for (int i = 0; i < speed; i++)
		{
			int oldX = x, oldY = y;
			x += dx;
			y += dy;

			if (x < (LEFT + BALL_RADIUS) * 8 || x > (RIGHT - BALL_RADIUS) * 8)
			{
				x = oldX;
				dx = -dx;
			}

			if (y < (TOP + BALL_RADIUS) * 8)
			{
				y = oldY;
				dy = -dy;
			}

			if (y >= (PADDLE_Y - BALL_RADIUS) * 8 && oldY < (PADDLE_Y - BALL_RADIUS) * 8)
			{
				int offset = x / 8 - paddle;

				if (offset > -PADDLE_HALF_WIDTH - BALL_RADIUS && offset < PADDLE_HALF_WIDTH + BALL_RADIUS)
				{
					y = (PADDLE_Y - BALL_RADIUS) * 8;
					dx = offset / 5;
					if (dx == 0)
						dx = offset < 0 ? -1 : 1;

					if (dx <= -5 || dx >= 5)
						dy = -5;
					else if (dx <= -3 || dx >= 3)
						dy = -7;
					else
						dy = -8;
				}
			}

			if (y >= (HEIGHT + BALL_RADIUS) * 8)
			{
				lives--;
				state = lives == 0 ? LOST : READY;
				move(WIDTH / 2);
				return;
			}

			if (y > (BRICK_TOP - BALL_RADIUS) * 8 && y < (BRICK_TOP + ROWS * BRICK_HEIGHT + BALL_RADIUS) * 8)
			{
				hit(oldX, oldY);

				if (state == WON)
					return;
			}
		}
	}

	private void hit(int oldX, int oldY)
	{
		int first = (y / 8 - BALL_RADIUS - BRICK_TOP) / BRICK_HEIGHT;
		int last = (y / 8 + BALL_RADIUS - BRICK_TOP) / BRICK_HEIGHT;
		int column = (x / 8 - BALL_RADIUS - LEFT) / BRICK_WIDTH;
		for (int row = first; row <= last && row < ROWS; row++)
		{
			for (int col = column; col <= column + 1 && col < COLUMNS; col++)
			{
				int index = row * COLUMNS + col;

				if (!bricks[index])
					continue;

				int leftEdge = (LEFT + col * BRICK_WIDTH - BALL_RADIUS) * 8;
				int rightEdge = leftEdge + (BRICK_WIDTH + BALL_RADIUS * 2) * 8;
				int top = (BRICK_TOP + row * BRICK_HEIGHT - BALL_RADIUS) * 8;
				int bottom = top + (BRICK_HEIGHT + BALL_RADIUS * 2) * 8;

				if (x <= leftEdge || x >= rightEdge || y <= top || y >= bottom)
					continue;

				if (oldY <= top || oldY >= bottom)
					dy = -dy;
				else
					dx = -dx;

				x = oldX;
				y = oldY;

				bricks[index] = false;
				score += ROWS - row;
				remaining--;

				if (remaining == 0)
					state = WON;

				return;
			}
		}
	}

	void draw()
	{
		rect(0, 0, WIDTH, HEIGHT, 0xFF000000);
		rect(10, 75, 620, 30, GREY);
		rect(10, TOP, 31, PADDLE_Y - TOP, GREY);
		rect(RIGHT, TOP, 31, PADDLE_Y - TOP, GREY);
		rect(10, PADDLE_Y, 31, 14, 0xFF57A885);
		rect(RIGHT, PADDLE_Y, 31, 14, RED);

		for (int i = 0; i < bricks.length; i++)
			if (bricks[i])
				rect(LEFT + i % COLUMNS * BRICK_WIDTH, BRICK_TOP + i / COLUMNS * BRICK_HEIGHT, BRICK_WIDTH, BRICK_HEIGHT, colors[i / COLUMNS]);

		digit(149, score / 100);
		digit(211, score / 10 % 10);
		digit(273, score % 10);
		digit(397, 1);
		digit(521, lives);

		rect(paddle - PADDLE_HALF_WIDTH, PADDLE_Y, PADDLE_HALF_WIDTH * 2, 8, RED);

		if (state == WON)
			message("YOU WIN");
		else if (state == LOST)
			message("GAME OVER");
		else
		{
			rect(x / 8 - BALL_RADIUS, y / 8 - BALL_RADIUS, 8, 8, RED);

			if (state == PAUSED)
				message("PAUSED");
		}

		if (state == READY || state == WON || state == LOST)
			text("SPACE OR CLICK", 441, 2);
	}

	private void message(String value)
	{
		rect(196, 282, 248, 44, 0xFF000000);
		text(value, 289, 6);
	}

	private void digit(int start, int value)
	{
		glyph(start, 51, Glyph.get((char) ('0' + value)), 15, 4);
	}

	private void text(String value, int top, int size)
	{
		int start = (WIDTH - (value.length() * 4 - 1) * size) / 2;
		for (int i = 0; i < value.length(); i++)
			glyph(start + i * size * 4, top, Glyph.get(value.charAt(i)), size, size);
	}

	private void glyph(int start, int top, Glyph glyph, int width, int height)
	{
		for (int row = 0; row < 5; row++)
			for (int col = 0; col < 3; col++)
				if ((glyph.bits & (0x40000 >> (row * 4 + col))) != 0)
					rect(start + col * width, top + row * height, width, height, GREY);
	}

	private void rect(int start, int top, int width, int height, int color)
	{
		if (IMAGE_WIDTH != WIDTH || IMAGE_HEIGHT != HEIGHT)
		{
			int end = (start + width) * IMAGE_WIDTH / WIDTH;
			int bottom = (top + height) * IMAGE_HEIGHT / HEIGHT;
			start = start * IMAGE_WIDTH / WIDTH;
			top = top * IMAGE_HEIGHT / HEIGHT;
			width = end > start ? end - start : 1;
			height = bottom > top ? bottom - top : 1;
		}

		for (int row = top; row < top + height && row < IMAGE_HEIGHT; row++)
		{
			int index = row * IMAGE_WIDTH + start;
			for (int col = 0; col < width; col++)
				pixels[index++] = color;
		}
	}
}
