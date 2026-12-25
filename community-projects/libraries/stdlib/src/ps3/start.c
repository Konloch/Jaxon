#include <stdint.h>

typedef struct
{
	uint32_t *begin, *end, *current, callback;
} Context;

extern uint8_t ioBuffer[];
extern void exit(int status);
extern int gcmInitBody(Context **context, int size, int bytes, void *io);
extern void gcmGetConfiguration(uint32_t *config);
extern int gcmSetDisplayBuffer(int id, int offset, int pitch, int width, int height);
extern volatile uint32_t *gcmGetControlRegister(void);
extern int gcmGetFlipStatus(void);
extern void gcmResetFlipStatus(void);
extern int gcmSetFlip(Context *context, int id);
extern int videoConfigure(int output, uint32_t *config, int option, int wait);
extern int ioPadInit(int ports);
extern int ioPadGetData(int port, uint16_t *data);

static Context *context;
static volatile uint32_t *control;
static uint32_t *local, *first;
static int back, buttons, pad;
static uint8_t heap[64 * 1024 * 1024] __attribute__((aligned(16)));
static uint32_t used;

void abort(void)
{
	exit(1);
}

void *calloc(uint32_t count, uint32_t size)
{
	if (count == 0 || size == 0 || size > (sizeof(heap) - used) / count)
		return 0;

	// The PPU loader clears BSS and the console runtime never reuses an allocation.
	void *data = heap + used;
	used += (count * size + 15) & ~15;
	return data;
}

int ps3Input(void)
{
	if (!pad)
		pad = ioPadInit(1) == 0;

	uint16_t data[66];

	if (!pad || ioPadGetData(0, data) != 0)
		return 0;

	if (data[0] == 0 && data[1] == 0)
		return buttons;

	int a = data[4], b = data[5];
	buttons = (a >> 4 & 1) | (a >> 5 & 2) | (a >> 5 & 4) | (a >> 2 & 8);

	if (b & 64)
		buttons |= 16;
	if (a & 1)
		buttons |= 32;
	if (b & 32)
		buttons |= 64;

	return buttons;
}

int ps3Open(void)
{
	if (local != 0)
		return 1;

	uint32_t video[] = {0x02000000, 0, 0, 1280 * 4};
	uint32_t config[6];

	if (gcmInitBody(&context, 1024 * 1024, 2 * 1024 * 1024, ioBuffer) != 0)
		return 0;

	gcmGetConfiguration(config);

	if (videoConfigure(0, video, 0, 1) != 0)
		return 0;

	for (int i = 0; i < 2; i++)
		if (gcmSetDisplayBuffer(i, i * 1280 * 720 * 4, 1280 * 4, 1280, 720) != 0)
			return 0;

	control = gcmGetControlRegister();
	first = context->current;
	local = (uint32_t *) config[0];
	return 1;
}

uint32_t *ps3Buffer(void)
{
	return local + back * 1280 * 720;
}

static void flush(void)
{
	__asm__ volatile("sync" ::: "memory");
	control[0] = (uint8_t *) context->current - ioBuffer;
}

static void wait(void)
{
	__asm__ volatile("li 3, 1000; li 11, 141; sc" ::: "r3", "r11", "memory");
}

uint32_t *ps3Reserve(int words)
{
	if (words <= 0 || words >= context->end - first - 16)
		exit(2);

	if (words + 16 >= context->end - context->current)
	{
		// Drain the tail before publishing a jump back to the same GET offset.
		flush();

		while (control[1] != control[0])
			wait();

		*context->current++ = 0x20000000 | ((uint8_t *) first - ioBuffer);
		context->current = first;
		flush();

		while (control[1] != control[0])
			wait();
	}

	uint32_t *data = context->current;
	context->current += words;
	return data;
}

int ps3Flip(void)
{
	gcmResetFlipStatus();

	if (gcmSetFlip(context, back) != 0)
		return 0;

	flush();

	while (gcmGetFlipStatus() != 0)
		wait();

	back ^= 1;
	return 1;
}

void ps3Present(const uint32_t *pixels, int width, int height, int bgr)
{
	if (!ps3Open())
		exit(3);

	uint32_t *frame = ps3Buffer();
	for (int y = 0; y < 720; y++)
	{
		const uint32_t *row = pixels + y * height / 720 * width;
		for (int x = 0; x < 1280; x++)
		{
			uint32_t color = row[x * width / 1280];
			*frame++ = bgr ? (color & 0xFF00) | (color & 255) << 16 | (color >> 16 & 255) : color;
		}
	}

	if (!ps3Flip())
		exit(4);
}
