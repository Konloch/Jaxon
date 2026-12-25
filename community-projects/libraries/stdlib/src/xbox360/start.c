#include <stdint.h>
#include <reent.h>
#include <time.h>
#include "gpu_private.h"
#include "microcode_private.h"
#include "tiled_index.h"
#include "xsdk/kernel.h"
#include "xsdk/thread.h"

extern int main(void);

static volatile uint32_t *buffers[2];
static int current;
int xboxWidth = 640, xboxHeight = 480;

// The console runtime runs all Java allocation on the main thread.
static unsigned char heap[64 * 1024 * 1024] __attribute__((aligned(16)));
static int used;

struct _reent *__getreent(void)
{
	static struct _reent state = _REENT_INIT(state);
	return &state;
}

void __malloc_lock(struct _reent *state)
{
}

void __malloc_unlock(struct _reent *state)
{
}

void *_sbrk_r(struct _reent *state, ptrdiff_t size)
{
	if (size < -used || size > (int) sizeof(heap) - used)
		return (void *) -1;

	void *address = heap + used;
	used += size;
	return address;
}

uint64_t xboxNanos(void)
{
	uint32_t high, low, check;
	do
	{
		__asm__ volatile("mftbu %0\nmftb %1\nmftbu %2" : "=r"(high), "=r"(low), "=r"(check));
	}
	while (high != check);

	return ((uint64_t) high << 32 | low) * 20;
}

int xboxTime(uint32_t *time, int zone)
{
	uint64_t ticks;
	KeQuerySystemTime(&ticks);
	ticks -= 116444736000000000ULL;
	uint64_t seconds = ticks / 10000000;
	time[0] = seconds >> 32;
	time[1] = seconds;
	time[2] = ticks % 10000000 / 10;
	return 0;
}

int clock_gettime(clockid_t clock, struct timespec *time)
{
	uint64_t nanos = xboxNanos();
	time->tv_sec = nanos / 1000000000;
	time->tv_nsec = nanos % 1000000000;
	return 0;
}

NTSTATUS xsdk_thread_sleep(uint32_t milliseconds)
{
	int64_t interval = -10000LL * milliseconds;
	return KeDelayExecutionThread(0, 0, &interval);
}

void xsdk_log_write(const char *format, ...)
{
	DbgPrint("%s\n", format);
}

int write(int stream, const void *text, size_t length)
{
	DbgPrint("%.*s", length, text);
	return length;
}

int xboxInput(void)
{
	INPUT_STATE state;
	if (XamInputGetState(0, 0, &state) != ERROR_SUCCESS)
		return 0;

	INPUT_GAMEPAD *pad = &state.gamepad;
	int keys = pad->buttons & 47;
	if (pad->thumb_ly > 12000)
		keys |= 1;
	if (pad->thumb_ly < -12000)
		keys |= 2;
	if (pad->thumb_lx < -12000)
		keys |= 4;
	if (pad->thumb_lx > 12000)
		keys |= 8;
	if (pad->buttons & (INPUT_GAMEPAD_A | INPUT_GAMEPAD_START))
		keys |= 16;
	if (pad->buttons & INPUT_GAMEPAD_B)
		keys |= 64;

	return keys;
}

void exit(int status)
{
	ExTerminateThread(status);
	__builtin_unreachable();
}

int xboxSetDisplay(int width, int height)
{
	if (buffers[current] != NULL)
		return width == xboxWidth && height == xboxHeight;

	if ((width != 640 || height != 480) && (width != 1280 || height != 720))
		return 0;

	xboxWidth = width;
	xboxHeight = height;
	return 1;
}

volatile uint32_t *xboxBuffer(void)
{
	if (buffers[current] != NULL)
		return buffers[current];

	if (!NT_SUCCESS(xsdk_gpu_open()))
		exit(1);

	for (int i = 0; i < 2; i++)
	{
		buffers[i] = xsdk_gpu_alloc(xsdk_gpu_resolve_bytes(xboxWidth, xboxHeight));
		if (buffers[i] == NULL)
			exit(1);
	}

	return buffers[current];
}

void xboxSwap(void)
{
	static int frames;
	GpuSurface system;
	xsdk_gpu_swap(buffers[current], xboxWidth, xboxHeight, &system);
	current ^= 1;

	if (!NT_SUCCESS(xsdk_gpu_wait(xsdk_gpu_fence(), 2000)))
	{
		DbgPrint("Xenos frame timeout\n");
		exit(1);
	}

	if (frames < 60 && ++frames == 60)
		DbgPrint("Xenos presented 60 frames\n");

#ifdef JAXON_READBACK
	if (frames == 10 || frames == 40)
	{
		volatile uint32_t *frame = buffers[current ^ 1];
		int y = xboxHeight / 2;
		DbgPrint("Xenos pixels %08X %08X %08X\n", __builtin_bswap32(frame[tiled_index(xboxWidth * 13 / 16, y, xboxWidth)]),
				__builtin_bswap32(frame[tiled_index(xboxWidth / 2, y, xboxWidth)]), __builtin_bswap32(frame[tiled_index(xboxWidth / 4, y, xboxWidth)]));
	}
#endif
}

extern int xenosImage(const uint32_t *pixels, int width, int height, int bgr);

void xboxPresent(const uint32_t *pixels, int width, int height, int bgr)
{
	volatile uint32_t *frame = xboxBuffer();
	if (xenosImage(pixels, width, height, bgr))
		return;

	for (int y = 0; y < xboxHeight; y++)
	{
		const uint32_t *row = pixels + y * height / xboxHeight * width;
		for (int x = 0; x < xboxWidth; x++)
		{
			uint32_t color = row[x * width / xboxWidth];
			if (bgr)
				color = (color & 0xFF00) | (color & 255) << 16 | (color >> 16 & 255);

			frame[tiled_index(x, y, xboxWidth)] = __builtin_bswap32(color | 0xFF000000);
		}
	}

	xsdk_gpu_invalidate(xsdk_gpu_address(frame), xsdk_gpu_resolve_bytes(xboxWidth, xboxHeight));
	xboxSwap();
}

void xsdk_start(void)
{
	DbgPrint("Jaxon Xbox 360\n");
	xsdk_microcode_init();

	int status = main();
	DbgPrint("Jaxon returned\n");
	exit(status);
}
