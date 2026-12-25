(context) =>
{
	let canvas = null, graphics = null, image = null, request = null;
	let width = 0, height = 0, title = "";
	let originalStyle = null;

	function restoreStyle()
	{
		if (originalStyle)
		{
			Object.assign(canvas.style, originalStyle);
			originalStyle = null;
		}
	}

	function resolution(w, h)
	{
		if (canvas.width !== w)
			canvas.width = w;

		if (canvas.height !== h)
			canvas.height = h;

		// A low-resolution surface can fill a larger logical window.
		if (canvas.style && (context.width !== w || context.height !== h))
		{
			if (!originalStyle)
			{
				const { width, height, imageRendering } = canvas.style;
				originalStyle = { width, height, imageRendering };
			}

			canvas.style.width = context.width + "px";
			canvas.style.height = context.height + "px";
			canvas.style.imageRendering = "pixelated";
		}
		else
			restoreStyle();

		width = w;
		height = h;
	}

	function resize(w, h)
	{
		context.width = w;
		context.height = h;
		resolution(w, h);
	}

	function present(address, w, h)
	{
		if (!graphics)
			return;

		const buffer = context.exports.memory.buffer;
		const offset = Number(address);

		// Java can replace the framebuffer and memory.grow can detach the previous view.
		if (!image || image.data.buffer !== buffer || image.data.byteOffset !== offset || image.width !== w || image.height !== h)
		{
			const pixels = new Uint8ClampedArray(buffer, offset, w * h * 4);
			image = new ImageData(pixels, w, h);
		}

		// The framebuffer resolution can change independently of the logical window size.
		if (width !== w || height !== h)
			resolution(w, h);

		graphics.putImageData(image, 0, 0);
	}

	function start()
	{
		if (graphics && request === null)
			request = requestAnimationFrame(frame);
	}

	function frame(time)
	{
		request = null;

		if (canvas.width !== width || canvas.height !== height)
		{
			resize(canvas.width, canvas.height);
			context.exports.awtResize(width, height);
		}

		if (graphics)
			context.exports.awtFrame();

		if (graphics && context.onFrame)
			context.onFrame(time);

		start();
	}

	function close()
	{
		if (!graphics)
			return;

		if (request !== null)
			cancelAnimationFrame(request);

		request = null;
		image = null;
		graphics = null;
		title = "";
		canvas.hidden = true;
		restoreStyle();
		window.removeEventListener("pagehide", pageHide);
		context.input.stop();
	}

	function pageHide(event)
	{
		if (event.persisted)
			return;

		try
		{
			context.exports.awtClose();
		}
		finally
		{
			close();
		}
	}

	function open(w, h)
	{
		if (!context.canvas || graphics)
			return false;

		canvas = context.canvas;
		graphics = canvas.getContext("2d", {alpha: false});
		if (!graphics)
			return false;

		resize(w, h);
		canvas.hidden = false;
		context.input.start();
		window.addEventListener("pagehide", pageHide);
		return true;
	}

	function titleChar(value)
	{
		if (value < 0)
		{
			document.title = title;
			title = "";
		}
		else
			title += String.fromCharCode(value);
	}

	return { open, close, resize, titleChar, present, start };
}
