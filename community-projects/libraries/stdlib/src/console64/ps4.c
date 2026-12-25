#include <stdio.h>
#include <stdlib.h>
#include <sys/time.h>
#include <orbis/libkernel.h>
#include <orbis/Pad.h>
#include <orbis/UserService.h>
#include <orbis/VideoOut.h>
#include "awt.h"

extern void jaxonMain(void);

int consoleTime(OrbisKernelTimeval *time, long zone)
{
	return sceKernelGettimeofday(time);
}

uint64_t consoleNanos(void)
{
	return sceKernelGetProcessTime() * 1000;
}

int consoleInput(void)
{
	static int pad = -1;

	if (pad < 0)
	{
		int user;
		sceUserServiceInitialize(NULL);
		scePadInit();

		if (sceUserServiceGetInitialUser(&user) == 0)
			pad = scePadOpen(user, 0, 0, NULL);
	}

	OrbisPadData state;
	if (pad < 0 || scePadReadState(pad, &state) < 0)
		return 0;

	int keys = 0;

	if (state.buttons & ORBIS_PAD_BUTTON_UP)
		keys |= 1;
	if (state.buttons & ORBIS_PAD_BUTTON_DOWN)
		keys |= 2;
	if ((state.buttons & ORBIS_PAD_BUTTON_LEFT) || state.leftStick.x < 72)
		keys |= 4;
	if ((state.buttons & ORBIS_PAD_BUTTON_RIGHT) || state.leftStick.x > 184)
		keys |= 8;
	if (state.buttons & ORBIS_PAD_BUTTON_CROSS)
		keys |= 16;
	if (state.buttons & ORBIS_PAD_BUTTON_OPTIONS)
		keys |= 32;
	if (state.buttons & ORBIS_PAD_BUTTON_CIRCLE)
		keys |= 64;

	return keys;
}

int main(void)
{
	setvbuf(stdout, NULL, _IONBF, 0);
	jaxonMain();
	return 0;
}
