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
	const touches = new Map();
	const buttons = [1024, 2048, 4096];
	let dispatch, primary;
	let canvas, listeners, focused, locked, mask, x, y;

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
		cancelTouches();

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

		if (dispatch === context.exports.awtTouch)
			context.exports.awtFocus(active);
	}

	function cancelTouches()
	{
		primary = null;
		for (const [pointer, point] of touches)
		{
			touches.delete(pointer);
			dispatch(1503, pointer, point.x, point.y);
		}
	}

	function touch(event)
	{
		event.preventDefault();

		const id = event.type === "touchstart" ? 1500 : event.type === "touchmove" ? 1501 : event.type === "touchend" ? 1502 : 1503;
		const bounds = canvas.getBoundingClientRect();
		const current = listeners;

		if (id === 1500)
			requestFocus();

		for (const contact of event.changedTouches)
		{
			if (listeners !== current)
				return;

			const pointer = contact.identifier;
			let point = touches.get(pointer);

			if (id === 1500)
			{
				if (point || !bounds.width || !bounds.height)
					continue;

				if (!touches.size && dispatch === context.exports.awtTouch && !(mask & buttons[0]))
					primary = pointer;

				point = { x: 0, y: 0 };
				touches.set(pointer, point);
			}
			else if (!point)
				continue;

			const lastX = point.x, lastY = point.y;
			if (bounds.width && bounds.height)
			{
				point.x = Math.floor((contact.clientX - bounds.left) * context.width / bounds.width);
				point.y = Math.floor((contact.clientY - bounds.top) * context.height / bounds.height);
			}

			if (id >= 1502)
				touches.delete(pointer);

			dispatch(id, pointer, point.x, point.y);

			if (listeners !== current || pointer !== primary)
				continue;

			// Only the first contact drives legacy mouse listeners.
			x = point.x;
			y = point.y;

			if (id === 1500)
			{
				mask |= buttons[0];
				context.exports.awtMouse(501, x, y, 1, modifiers(event), 0, 0);
			}
			else if (id === 1501)
				context.exports.awtMouse(506, x, y, 0, modifiers(event), x - lastX, y - lastY);
			else
			{
				primary = null;
				mask &= ~buttons[0];
				context.exports.awtMouse(502, x, y, 1, modifiers(event), 0, 0);

				if (id === 1502 && listeners === current && x >= 0 && y >= 0 && x < context.width && y < context.height)
					context.exports.awtMouse(500, x, y, 1, modifiers(event), 0, 0);
			}
		}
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
			if (event.ctrlKey || !event.deltaY || !context.exports.awtWheelDelta)
				return;

			const delta = event.deltaMode === 1 ? event.deltaY : event.deltaMode === 2 ? event.deltaY * 8 : event.deltaY / 100;
			const units = Math.round(delta * 120);

			if (context.exports.awtWheelDelta(x, y, units, modifiers(event)) || Math.abs(units) < 120)
				event.preventDefault();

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

	function startTouch()
	{
		if (listeners)
			return;

		canvas = context.canvas;
		canvas.tabIndex = 0;
		listeners = new AbortController();
		focused = false;
		locked = document.pointerLockElement === canvas;
		mask = x = y = 0;
		primary = null;
		dispatch = context.exports.webglTouch;

		const options = { signal: listeners.signal, passive: false };
		canvas.addEventListener("touchstart", touch, options);
		canvas.addEventListener("touchmove", touch, options);
		canvas.addEventListener("touchend", touch, options);
		canvas.addEventListener("touchcancel", touch, options);
		window.addEventListener("blur", focus, options);
		canvas.addEventListener("blur", focus, options);
		document.addEventListener("visibilitychange", focus, options);
	}

	function start()
	{
		if (listeners)
			return;

		startTouch();
		dispatch = context.exports.awtTouch;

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
		canvas.addEventListener("focus", focus, options);
		document.addEventListener("pointerlockchange", pointerLockChanged, options);
	}

	function stop()
	{
		if (!listeners)
			return;

		listeners.abort();
		listeners = null;
		cancelTouches();
		pressed.clear();
		setPointerLock(false);
	}

	function gamepads()
	{
		if (typeof navigator === "undefined" || !navigator.getGamepads)
			return [];

		try
		{
			return navigator.getGamepads();
		}
		catch (error)
		{
			// Embedded documents can have gamepad access disabled.
			if (error.name != "SecurityError")
				throw error;

			return [];
		}
	}

	context.input = { start, startTouch, stop, requestFocus, setPointerLock, gamepads };
	return context.input;
}
