#include <hal/debug.h>
#include <hal/video.h>
#include <windows.h>
#include <stdint.h>
#include <string.h>
#define USBH_USE_EXTERNAL_CONFIG "usbh_config_xbox.h"
#include <xid_driver.h>

extern unsigned char image[];
static volatile int buttons;

static void input(UTR_T *transfer)
{
	if (transfer->status != 0 || transfer->xfer_len < sizeof(xid_gamepad_in))
		return;

	xid_gamepad_in *pad = (xid_gamepad_in *) transfer->buff;
	int keys = pad->dButtons & 63;

	if (pad->leftStickX < -12000)
		keys |= 4;
	if (pad->leftStickX > 12000)
		keys |= 8;
	if (pad->a > 30)
		keys |= 16;
	if (pad->b > 30)
		keys |= 64;

	buttons = keys;
}

int xboxInput(void)
{
	usbh_pooling_hubs();

	for (xid_dev_t *pad = usbh_xid_get_device_list(); pad != NULL; pad = pad->next)
	{
		if (pad->xid_desc.bType == XID_TYPE_GAMECONTROLLER)
		{
			usbh_xid_read(pad, 0, input);
			return buttons;
		}
	}

	buttons = 0;
	return 0;
}

void xboxPresent(const uint32_t *pixels, int width, int height, int bgr)
{
	uint32_t *frame = (uint32_t *) XVideoGetFB();
	XVideoWaitForVBlank();

	if (width == 640 && height == 480 && !bgr)
		memcpy(frame, pixels, 640 * 480 * 4);
	else
	{
		for (int y = 0; y < 480; y++)
		{
			const uint32_t *row = pixels + (y * height / 480) * width;
			for (int x = 0; x < 640; x++)
			{
				uint32_t color = row[x * width / 640];
				*frame++ = bgr ? (color & 0xFF00) | (color & 255) << 16 | (color >> 16 & 255) : color;
			}
		}
	}

	XVideoFlushFB();
}

int xboxTime(uint32_t *time, int zone)
{
	FILETIME now;
	GetSystemTimeAsFileTime(&now);
	uint64_t ticks = ((uint64_t) now.dwHighDateTime << 32 | now.dwLowDateTime) - 116444736000000000ULL;
	uint64_t seconds = ticks / 10000000;

	time[0] = seconds;
	time[1] = seconds >> 32;
	time[2] = ticks % 10000000 / 10;
	return 0;
}

uint64_t xboxNanos(void)
{
	return (uint64_t) GetTickCount() * 1000000;
}

int write(int stream, const char *text, int length)
{
	debugPrint("%.*s", length, text);
	return length;
}

int main(void)
{
	if (!XVideoSetMode(640, 480, 32, REFRESH_DEFAULT))
		return 1;

	usbh_core_init();
	usbh_xid_init();

	__asm__ volatile (
		"pushal\n"
		"movl _image+8, %%edi\n"
		"call *_image+12\n"
		"popal\n"
		: : : "memory", "cc"
	);

	return 0;
}
