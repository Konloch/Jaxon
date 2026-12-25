(context) =>
{
	const canvas = context.canvas;
	const objects = [null], remove = [null], free = [];
	const decoder = new TextDecoder("utf-16le");
	let gl = null, request = null, restored = false, running = false;

	function bytes(address, size)
	{
		return new Uint8Array(context.exports.memory.buffer, Number(address), size);
	}

	function text(address, length)
	{
		return decoder.decode(bytes(address, length * 2));
	}

	function store(object, destroy)
	{
		if (!object)
			throw new Error("WebGL object unavailable");

		const handle = free.length ? free.pop() : objects.length;
		objects[handle] = object;
		remove[handle] = destroy;
		return handle;
	}

	function release(handle)
	{
		if (!objects[handle])
			return;

		if (remove[handle])
			remove[handle].call(gl, objects[handle]);

		objects[handle] = null;
		remove[handle] = null;
		free.push(handle);
	}

	function reset()
	{
		objects.length = remove.length = 1;
		free.length = 0;
	}

	function frame(time)
	{
		request = null;

		if (!gl || gl.isContextLost())
			return;

		context.exports.webglFrame(restored ? 1 : 0);
		restored = false;

		if (gl && context.onFrame)
			context.onFrame(time);

		if (running)
			start();
	}

	function start()
	{
		running = true;

		if (gl && request === null && !gl.isContextLost())
			request = requestAnimationFrame(frame);
	}

	function cancel()
	{
		if (request !== null)
			cancelAnimationFrame(request);

		request = null;
	}

	function lost(event)
	{
		event.preventDefault();
		cancel();
		reset();
	}

	function restore()
	{
		restored = true;

		if (running)
			start();
	}

	function pageHide(event)
	{
		if (!event.persisted)
			close();
	}

	function open(title, length, width, height)
	{
		if (!canvas || gl || width <= 0 || height <= 0)
			return false;

		gl = canvas.getContext("webgl2", {alpha: false, antialias: false, depth: true});

		if (!gl)
			return false;

		canvas.width = width;
		canvas.height = height;
		context.width = width;
		context.height = height;
		canvas.hidden = false;
		document.title = text(title, length);
		canvas.addEventListener("webglcontextlost", lost);
		canvas.addEventListener("webglcontextrestored", restore);
		window.addEventListener("pagehide", pageHide);
		return true;
	}

	function close()
	{
		if (!gl)
			return;

		cancel();
		canvas.removeEventListener("webglcontextlost", lost);
		canvas.removeEventListener("webglcontextrestored", restore);
		window.removeEventListener("pagehide", pageHide);
		context.input?.stop();
		context.exports.webglClosed?.();

		gl.useProgram(null);
		for (let i = 1; i < objects.length; i++)
			release(i);

		reset();
		gl = null;
		running = restored = false;
	}

	function attach(program, type, address, length)
	{
		const shader = gl.createShader(type);

		try
		{
			gl.shaderSource(shader, text(address, length));
			gl.compileShader(shader);

			if (!gl.getShaderParameter(shader, gl.COMPILE_STATUS))
				throw new Error(gl.getShaderInfoLog(shader));

			gl.attachShader(program, shader);
		}
		finally
		{
			gl.deleteShader(shader);
		}
	}

	function program(vertex, vertexLength, fragment, fragmentLength)
	{
		const result = gl.createProgram();

		try
		{
			attach(result, gl.VERTEX_SHADER, vertex, vertexLength);
			attach(result, gl.FRAGMENT_SHADER, fragment, fragmentLength);
			gl.linkProgram(result);

			if (!gl.getProgramParameter(result, gl.LINK_STATUS))
				throw new Error(gl.getProgramInfoLog(result));

			return store(result, gl.deleteProgram);
		}
		catch (error)
		{
			gl.deleteProgram(result);
			throw error;
		}
	}

	return {
		open, start, close, program, release,
		useProgram: handle => gl.useProgram(objects[handle]),
		uniform: (handle, name, length) => store(gl.getUniformLocation(objects[handle], text(name, length)), null),
		uniformMatrix4fv: (handle, address) => gl.uniformMatrix4fv(objects[handle], false, new Float32Array(context.exports.memory.buffer, Number(address), 16)),
		uniform1i: (handle, value) => gl.uniform1i(objects[handle], value),
		createBuffer: () => store(gl.createBuffer(), gl.deleteBuffer),
		bindBuffer: (target, handle) => gl.bindBuffer(target, objects[handle]),
		bufferData: (target, address, size, usage) => gl.bufferData(target, bytes(address, size), usage),
		enableVertexAttribArray: index => gl.enableVertexAttribArray(index),
		vertexAttribPointer: (...args) => gl.vertexAttribPointer(...args),
		createTexture: () => store(gl.createTexture(), gl.deleteTexture),
		bindTexture: (target, handle) => gl.bindTexture(target, objects[handle]),
		texParameteri: (...args) => gl.texParameteri(...args),
		texImageRGBA: (width, height, address) => gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, width, height, 0, gl.RGBA, gl.UNSIGNED_BYTE, bytes(address, width * height * 4)),
		enable: capability => gl.enable(capability),
		disable: capability => gl.disable(capability),
		viewport: (...args) => gl.viewport(...args),
		clearColor: (...args) => gl.clearColor(...args),
		clear: mask => gl.clear(mask),
		drawElements: (...args) => gl.drawElements(...args),
		drawArrays: (...args) => gl.drawArrays(...args)
	};
}
