#include <windows.h>
#include <winrt/Windows.ApplicationModel.Activation.h>
#include <winrt/Windows.ApplicationModel.Core.h>
#include <winrt/Windows.Foundation.Collections.h>
#include <winrt/Windows.Gaming.Input.h>
#include <winrt/Windows.Storage.h>
#include <winrt/Windows.UI.Core.h>
#include <winrt/Windows.UI.Popups.h>
#include <cstdio>
#include <string>

using namespace winrt;
using namespace Windows::ApplicationModel::Core;
using namespace Windows::Gaming::Input;
using namespace Windows::Storage;
using namespace Windows::UI::Core;
using namespace Windows::UI::Popups;

extern "C" void jaxonMain();

static bool closed;
static std::string output;
static FILE *logFile;

static void trace(const char *text)
{
	if (logFile != nullptr)
	{
		fputs(text, logFile);
		fflush(logFile);
	}
}

#include "awt.h"

extern "C" long long consoleWrite(int stream, const char *data, long long length) asm("write");

extern "C" long long consoleWrite(int stream, const char *data, long long length)
{
	if (output.size() < 4096)
		output.append(data, length);

	if (logFile != nullptr)
	{
		fwrite(data, 1, length, logFile);
		if (length > 0 && data[length - 1] == '\n')
			fflush(logFile);
	}

	return length;
}

extern "C" int consoleTime(int64_t *time, long long zone)
{
	FILETIME now;
	GetSystemTimeAsFileTime(&now);
	uint64_t ticks = ((uint64_t) now.dwHighDateTime << 32 | now.dwLowDateTime) - 116444736000000000ULL;
	time[0] = ticks / 10000000;
	time[1] = ticks % 10000000 / 10;
	return 0;
}

extern "C" int64_t consoleNanos()
{
	LARGE_INTEGER now, frequency;
	QueryPerformanceCounter(&now);
	QueryPerformanceFrequency(&frequency);
	return now.QuadPart / frequency.QuadPart * 1000000000LL + now.QuadPart % frequency.QuadPart * 1000000000LL / frequency.QuadPart;
}

extern "C" int consoleInput()
{
	CoreWindow window = CoreWindow::GetForCurrentThread();
	window.Dispatcher().ProcessEvents(CoreProcessEventsOption::ProcessAllIfPresent);

	if (closed)
		return 32;

	int keys = 0;
	const int codes[] = {VK_UP, VK_DOWN, VK_LEFT, VK_RIGHT, VK_SPACE, VK_BACK, VK_ESCAPE};
	for (int i = 0; i < 7; i++)
	{
		if ((int) window.GetKeyState((Windows::System::VirtualKey) codes[i]) & 1)
			keys |= 1 << i;
	}

	for (auto const& pad : Gamepad::Gamepads())
	{
		GamepadReading state = pad.GetCurrentReading();
		int buttons = (int) state.Buttons;
		keys |= buttons >> 6 & 15;

		if (state.LeftThumbstickX < -0.4)
			keys |= 4;
		if (state.LeftThumbstickX > 0.4)
			keys |= 8;
		if (buttons & (int) GamepadButtons::A)
			keys |= 16;
		if (buttons & (int) GamepadButtons::Menu)
			keys |= 32;
		if (buttons & (int) GamepadButtons::B)
			keys |= 64;
	}

	return keys;
}

struct App : implements<App, IFrameworkViewSource, IFrameworkView>
{
	IFrameworkView CreateView()
	{
		return *this;
	}

	void Initialize(CoreApplicationView const& view)
	{
		view.Activated([](auto const&, auto const&)
		{
			CoreWindow::GetForCurrentThread().Activate();
		});
	}

	void SetWindow(CoreWindow const& window)
	{
		window.Closed([](auto const&, auto const&)
		{
			closed = true;
		});
	}

	void Load(hstring const&)
	{
	}

	void Uninitialize()
	{
		if (logFile != nullptr)
			fclose(logFile);
	}

	void Run()
	{
		CoreWindow window = CoreWindow::GetForCurrentThread();
		window.Dispatcher().ProcessEvents(CoreProcessEventsOption::ProcessOneAndAllPending);

		std::wstring file = ApplicationData::Current().LocalFolder().Path().c_str();
		logFile = _wfopen((file + L"\\jaxon.log").c_str(), L"wb");
		trace("Jaxon started\n");
		jaxonMain();
		trace("Jaxon returned\n");

		if (!closed && !output.empty())
		{
			MessageDialog dialog(to_hstring(output), L"Jaxon");
			dialog.ShowAsync().Completed([](auto const&, auto)
			{
				CoreApplication::Exit();
			});
			window.Dispatcher().ProcessEvents(CoreProcessEventsOption::ProcessUntilQuit);
		}
	}
};

int main()
{
	init_apartment();
	CoreApplication::Run(make<App>());
	return 0;
}
