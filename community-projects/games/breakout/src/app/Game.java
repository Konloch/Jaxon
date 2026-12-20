package app;

import java.platform.GameCanvas;

/**
 * @author Konloch
 * @date 12/18/2026
 */
class Game extends GameCanvas
{
	static final int WIDTH = 640, HEIGHT = 480;
	private static final int LEFT_WALL = 41, RIGHT_WALL = 599, TOP = 105;
	private static final int COLUMNS = 18, ROWS = 6, BRICK_WIDTH = 31, BRICK_HEIGHT = 12, BRICK_TOP = 152;
	private static final int PADDLE_Y = 408, PADDLE_HALF_WIDTH = 31, BALL_RADIUS = 4;
	private static final int READY = 0, PLAYING = 1, PAUSED = 2, LOST = 3, WON = 4;
	private static final int BLACK = 0xFF000000, GREY = 0xFFA4A4A4, RED = 0xFFD65361;
	private static final int[] colors = {RED, 0xFFDF7746, 0xFFE49C3D, 0xFFE2CD45, 0xFF75BA53, 0xFF6068CA};
	private static final int[] bricks = {0, 0, 0, 0, 0, 0};
	private int state, score, lives, remaining, paddle;
	private int x, y, dx, dy;
	private boolean left, right;
	private int lastState, lastScore, lastLives, lastPaddle, lastX, lastY, changedRows;

	Game()
	{
		separatePointer = true;
		reset();
	}

	private void reset()
	{
		score = 0;
		lives = 3;
		remaining = COLUMNS * ROWS;
		lastState = -1;
		changedRows = (1 << ROWS) - 1;

		for (int row = 0; row < ROWS; row++)
			bricks[row] = (1 << COLUMNS) - 1;

		state = READY;
		move(WIDTH / 2);
	}

	@Override
	protected void keyChanged(int key, boolean pressed)
	{
		if (key == LEFT)
			left = pressed;
		else if (key == RIGHT)
			right = pressed;
		else if (!pressed)
			return;
		else if (key == ACTION)
			action();
		else if (key == ESCAPE && (state == PLAYING || state == PAUSED))
			action();
		else if (key == POINTER_BUTTON && (state == READY || state == LOST || state == WON))
			action();
	}

	@Override
	protected void pointerMoved(int x, int y)
	{
		move(x);
	}

	private void move(int center)
	{
		if (state != READY && state != PLAYING)
			return;

		paddle = center;

		if (paddle < LEFT_WALL + PADDLE_HALF_WIDTH)
			paddle = LEFT_WALL + PADDLE_HALF_WIDTH;
		else if (paddle > RIGHT_WALL - PADDLE_HALF_WIDTH)
			paddle = RIGHT_WALL - PADDLE_HALF_WIDTH;

		if (state == READY)
		{
			x = paddle * 8;
			y = (PADDLE_Y - 20) * 8;
		}
	}

	private void action()
	{
		if (state == PLAYING)
		{
			state = PAUSED;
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

	@Override
	protected void lostFocus()
	{
		left = right = false;
	}

	@Override
	protected void step()
	{
		if (left != right)
			move(paddle + (left ? -7 : 7));

		if (state != PLAYING)
			return;

		// A substep moves at most one pixel. Positions are in eighths of a pixel.
		int speed = 4 + (COLUMNS * ROWS - remaining) / 20;
		for (int i = 0; i < speed; i++)
		{
			int oldX = x, oldY = y;
			x += dx;
			y += dy;

			if (x < (LEFT_WALL + BALL_RADIUS) * 8 || x > (RIGHT_WALL - BALL_RADIUS) * 8)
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
		int column = (x / 8 - BALL_RADIUS - LEFT_WALL) / BRICK_WIDTH;
		for (int row = first; row <= last && row < ROWS; row++)
		{
			for (int col = column; col <= column + 1 && col < COLUMNS; col++)
			{
				if ((bricks[row] & 1 << col) == 0)
					continue;

				int leftEdge = (LEFT_WALL + col * BRICK_WIDTH - BALL_RADIUS) * 8;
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

				bricks[row] &= ~(1 << col);
				changedRows |= 1 << row;
				score += ROWS - row;
				remaining--;

				if (remaining == 0)
					state = WON;

				return;
			}
		}
	}

	@Override
	protected void draw()
	{
		int ballX = x / 8 - BALL_RADIUS, ballY = y / 8 - BALL_RADIUS;

		if (state == lastState && paddle == lastPaddle && ballX == lastX && ballY == lastY && changedRows == 0)
			return;

		if (lastState == -1)
		{
			fillRect(0, 0, WIDTH, HEIGHT, BLACK);
			fillRect(10, 75, 620, 30, GREY);
			fillRect(10, TOP, 31, PADDLE_Y - TOP, GREY);
			fillRect(RIGHT_WALL, TOP, 31, PADDLE_Y - TOP, GREY);
			fillRect(10, PADDLE_Y, 31, 14, 0xFF57A885);
			fillRect(RIGHT_WALL, PADDLE_Y, 31, 14, RED);
		}
		else
		{
			fillRect(lastX, lastY, 8, 8, BLACK);

			if (paddle != lastPaddle)
				fillRect(lastPaddle - PADDLE_HALF_WIDTH, PADDLE_Y, PADDLE_HALF_WIDTH * 2, 8, BLACK);

			if (state != lastState)
			{
				fillRect(196, 282, 248, 44, BLACK);
				fillRect(260, 441, 120, 15, BLACK);
			}
		}

		if (changedRows != 0)
			drawBricks();

		if (lastState == -1 || score != lastScore || lives != lastLives)
		{
			fillRect(149, 51, 417, 20, BLACK);
			digit(149, score / 100);
			digit(211, score / 10 % 10);
			digit(273, score % 10);
			digit(397, 1);
			digit(521, lives);
		}

		fillRect(paddle - PADDLE_HALF_WIDTH, PADDLE_Y, PADDLE_HALF_WIDTH * 2, 8, RED);

		if (state == WON)
			message("YOU WIN");
		else if (state == LOST)
			message("GAME OVER");
		else
		{
			fillRect(ballX, ballY, 8, 8, RED);

			if (state == PAUSED)
				message("PAUSED");
		}

		if (state != lastState && (state == READY || state == WON || state == LOST))
		{
			if (hasPointer())
				text("SPACE OR CLICK", 441, 2);
			else
				text("A OR START", 441, 3);
		}

		lastState = state;
		lastScore = score;
		lastLives = lives;
		lastPaddle = paddle;
		lastX = ballX;
		lastY = ballY;
	}

	private void drawBricks()
	{
		for (int row = 0; row < ROWS; row++)
		{
			if ((changedRows & 1 << row) == 0)
				continue;

			int top = BRICK_TOP + row * BRICK_HEIGHT;
			for (int col = 0; col < COLUMNS; col++)
			{
				int color = (bricks[row] & 1 << col) == 0 ? BLACK : colors[row];
				fillRect(LEFT_WALL + col * BRICK_WIDTH, top, BRICK_WIDTH, BRICK_HEIGHT, color);
			}
		}

		changedRows = 0;
	}

	private void message(String value)
	{
		fillRect(196, 282, 248, 44, BLACK);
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
					fillRect(start + col * width, top + row * height, width, height, GREY);
	}
}
