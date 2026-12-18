function system()
{
	const lines = ["", "", ""];
	const output = typeof document === "undefined" ? null : document.getElementById("jaxon-console");
	let queued = false;

	function flush(stream)
	{
		const line = lines[stream];
		lines[stream] = "";

		if (output)
		{
			output.hidden = false;
			output.append(line + "\n");
			while (output.childNodes.length > 1000)
				output.firstChild.remove();
		}

		if (stream === 2)
			console.error(line);
		else
			console.log(line);
	}

	function drain()
	{
		queued = false;
		for (let stream = 1; stream <= 2; stream++)
			if (lines[stream].length > 0)
				flush(stream);
	}

	return {
		currentTimeMillis: () => BigInt(Date.now()),
		nanoTime: () => BigInt(Math.trunc(performance.now() * 1000000)),
		printChar(stream, value)
		{
			if (value === 10)
			{
				flush(stream);
				return;
			}

			lines[stream] += String.fromCharCode(value);
			if (!queued)
			{
				queued = true;
				queueMicrotask(drain);
			}
		}
	};
}

async function loadJaxon(source, imports)
{
	if (typeof source === "string" || typeof URL !== "undefined" && source instanceof URL)
	{
		const response = await fetch(source);
		if (!response.ok)
			throw new Error("Could not load " + source + " (HTTP " + response.status + ")");

		source = await response.arrayBuffer();
	}

	const module = source instanceof WebAssembly.Module ? source : await WebAssembly.compile(source);
	const context = {
		canvas: typeof document === "undefined" ? null : document.getElementById("screen"),
		exports: null
	};
	const factories = %modules%;
	const modules = Object.create(null);
	const required = new Set();

	for (const entry of WebAssembly.Module.imports(module))
	{
		const name = entry.module;
		if (!modules[name])
			modules[name] = Object.assign(Object.create(null), imports[name]);

		if (modules[name][entry.name] === undefined)
			required.add(name);
	}

	if (required.has("awt"))
		required.add("input");

	function provide(name)
	{
		const factory = name === "jaxon" ? system : factories[name];
		if (typeof factory !== "function")
			throw new WebAssembly.LinkError("Missing JavaScript module " + name);

		const supplied = factory(context);
		modules[name] = Object.assign(Object.create(null), supplied, modules[name] || imports[name]);
	}

	if (required.delete("input"))
	{
		provide("input");
		context.input = modules.input;
	}

	for (const name of required)
		provide(name);

	const instance = await WebAssembly.instantiate(module, modules);
	context.exports = instance.exports;
	return context;
}

function jaxonExports(context)
{
	// A callable then makes a promise adopt the exports object.
	if (typeof context.exports.then !== "function")
		return context.exports;

	const {then, ...functions} = context.exports;
	functions["then()"] = then;
	return functions;
}

async function instantiate(source, imports = {})
{
	const context = await loadJaxon(source, imports);
	return jaxonExports(context);
}

async function start(source, imports = {})
{
	const context = await loadJaxon(source, imports);

	const startup = %startup%;
	for (const initialize of startup)
		await initialize(context);

	if (typeof context.exports._start === "function")
		context.exports._start();

	if (typeof globalThis.dispatchEvent === "function" && typeof CustomEvent === "function")
		globalThis.dispatchEvent(new CustomEvent("jaxonready", { detail: context }));

	return jaxonExports(context);
}
