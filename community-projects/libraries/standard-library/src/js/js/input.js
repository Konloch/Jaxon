(context) =>
{
	const codes = {
		Backspace: 8, Tab: 9, Enter: 10, NumpadEnter: 10, ShiftLeft: 16, ShiftRight: 16,
		ControlLeft: 17, ControlRight: 17, AltLeft: 18, AltRight: 18, Pause: 19, CapsLock: 20,
		Escape: 27, Space: 32, PageUp: 33, PageDown: 34, End: 35, Home: 36,
		ArrowLeft: 37, ArrowUp: 38, ArrowRight: 39, ArrowDown: 40, Comma: 44, Minus: 45,
		Period: 46, Slash: 47, Semicolon: 59, Equal: 61, BracketLeft: 91, Backslash: 92,
		BracketRight: 93, NumpadMultiply: 106, NumpadAdd: 107, NumpadSubtract: 109,
		NumpadDecimal: 110, NumpadDivide: 111, Delete: 127, NumLock: 144, ScrollLock: 145,
		PrintScreen: 154, Insert: 155, MetaLeft: 157, MetaRight: 157, Backquote: 192, Quote: 222
	};
	const characters = { Enter: 10, NumpadEnter: 10, Backspace: 8, Tab: 9, Escape: 27, Delete: 127 };
	const pressed = new Map();
	const buttons = [1024, 2048, 4096];
	let canvas, listeners, focused, locked, mask, x, y;
	let wheelDelta, wheelTime, wheelDirection;

	function modifiers(event)
	{
		return mask | (event.shiftKey ? 64 : 0) | (event.ctrlKey ? 128 : 0) |
			(event.metaKey ? 256 : 0) | (event.altKey ? 512 : 0) |
			(event.getModifierState?.("AltGraph") ? 8192 : 0);
	}

	function keyCode(code)
	{
		if (/^Key[A-Z]$/.test(code))
			return code.charCodeAt(3);

		if (/^Digit[0-9]$/.test(code))
			return code.charCodeAt(5);

		if (/^Numpad[0-9]$/.test(code))
			return 96 + Number(code[6]);

		if (/^F([1-9]|1[0-2])$/.test(code))
			return 111 + Number(code.slice(1));

		return codes[code] || 0;
	}

	function key(event)
	{
		const code = keyCode(event.code);
		const character = event.key.length === 1 ? event.key.charCodeAt(0) : characters[event.code] ?? 65535;
		const flags = modifiers(event);

		if (code >= 32 && code <= 40)
			event.preventDefault();

		if (event.type === "keyup")
		{
			if (pressed.delete(event.code))
				context.exports.awtKey(402, code, character, flags);

			return;
		}

		pressed.set(event.code, code);
		const consumed = context.exports.awtKey(401, code, character, flags);

		if (consumed)
			event.preventDefault();

		const shortcut = (event.ctrlKey || event.metaKey) && !(flags & 8192);
		if (listeners && pressed.has(event.code) && character !== 65535 && !shortcut)
		{
			if (context.exports.awtKey(400, 0, character, flags))
				event.preventDefault();
		}
	}

	function release()
	{
		for (const code of pressed.values())
			context.exports.awtKey(402, code, 65535, 0);

		pressed.clear();

		for (let i = 0; i < buttons.length; i++)
		{
			if ((mask & buttons[i]) === 0)
				continue;

			mask &= ~buttons[i];
			context.exports.awtMouse(502, x, y, i + 1, mask, 0, 0);
		}
	}

	function focus()
	{
		const active = document.activeElement === canvas && !document.hidden && document.hasFocus();
		if (active === focused)
			return;

		focused = active;

		if (!active)
			release();

		context.exports.awtFocus(active);
	}

	function mouse(event)
	{
		if (event.target !== canvas && !locked && !mask)
			return;

		if (!locked)
		{
			const bounds = canvas.getBoundingClientRect();

			if (bounds.width && bounds.height)
			{
				x = Math.floor((event.clientX - bounds.left) * context.width / bounds.width);
				y = Math.floor((event.clientY - bounds.top) * context.height / bounds.height);
			}
		}

		if (event.type === "wheel")
		{
			if (event.ctrlKey || !event.deltaY || !context.exports.awtWheel)
				return;

			// Respond immediately, then accumulate small trackpad deltas within a gesture.
			const delta = event.deltaMode === 1 ? event.deltaY : event.deltaMode === 2 ? event.deltaY * 8 : event.deltaY / 100;
			const direction = Math.sign(delta);
			if (event.timeStamp - wheelTime > 200 || wheelDirection !== direction)
			{
				wheelDirection = direction;
				wheelDelta = Math.abs(delta) < 1 ? direction : delta;
			}
			else
				wheelDelta += delta;

			wheelTime = event.timeStamp;
			const steps = Math.trunc(wheelDelta);
			wheelDelta -= steps;

			if (!steps || context.exports.awtWheel(x, y, steps))
				event.preventDefault();
			else
				wheelDirection = 0;

			return;
		}

		if (event.type === "mousemove")
		{
			context.exports.awtMouse(mask ? 506 : 503, x, y, 0, modifiers(event), event.movementX, event.movementY);
			return;
		}

		if (event.type === "mouseenter" || event.type === "mouseleave")
		{
			context.exports.awtMouse(event.type === "mouseenter" ? 504 : 505, x, y, 0, modifiers(event), 0, 0);
			return;
		}

		const bit = buttons[event.button];
		if (!bit)
			return;

		const button = event.button + 1;

		if (event.type === "mousedown")
		{
			requestFocus();
			mask |= bit;
			context.exports.awtMouse(501, x, y, button, modifiers(event), 0, 0);
		}
		else if (mask & bit)
		{
			mask &= ~bit;
			context.exports.awtMouse(502, x, y, button, modifiers(event), 0, 0);

			if (listeners && (event.target === canvas || locked))
				context.exports.awtMouse(500, x, y, button, modifiers(event), 0, 0);
		}
	}

	function requestFocus()
	{
		canvas.focus({ preventScroll: true });
		focus();
	}

	function setPointerLock(enabled)
	{
		if (enabled)
		{
			if (document.pointerLockElement !== canvas)
			{
				// Browsers may decline capture when called outside a user gesture.
				const request = canvas.requestPointerLock?.();
				if (request)
					request.catch(() => {});
			}
		}
		else if (document.pointerLockElement === canvas)
			document.exitPointerLock();
	}

	function pointerLockChanged()
	{
		const previous = locked;
		locked = document.pointerLockElement === canvas;

		if (previous && !locked)
			release();
	}

	function start()
	{
		if (listeners)
			return;

		canvas = context.canvas;
		canvas.tabIndex = 0;
		listeners = new AbortController();
		focused = false;
		locked = document.pointerLockElement === canvas;
		mask = x = y = 0;
		wheelDelta = wheelTime = wheelDirection = 0;

		const options = { signal: listeners.signal };
		canvas.addEventListener("keydown", key, options);
		canvas.addEventListener("keyup", key, options);
		canvas.addEventListener("mousedown", mouse, options);
		canvas.addEventListener("wheel", mouse, { signal: listeners.signal, passive: false });
		canvas.addEventListener("mouseenter", mouse, options);
		canvas.addEventListener("mouseleave", mouse, options);
		canvas.addEventListener("contextmenu", event => event.preventDefault(), options);
		window.addEventListener("mousemove", mouse, options);
		window.addEventListener("mouseup", mouse, options);
		window.addEventListener("focus", focus, options);
		window.addEventListener("blur", focus, options);
		canvas.addEventListener("focus", focus, options);
		canvas.addEventListener("blur", focus, options);
		document.addEventListener("visibilitychange", focus, options);
		document.addEventListener("pointerlockchange", pointerLockChanged, options);
	}

	function stop()
	{
		if (!listeners)
			return;

		listeners.abort();
		listeners = null;
		pressed.clear();
		setPointerLock(false);
	}

	context.input = { start, stop, requestFocus, setPointerLock };
	return context.input;
}
