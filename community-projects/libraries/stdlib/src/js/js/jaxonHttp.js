(context) =>
{
	const requests = new Map();
	let next = 1;

	function abort(entry)
	{
		clearTimeout(entry.timer);
		entry.status = -1;
		entry.controller.abort();
	}

	async function receive(entry, options)
	{
		try
		{
			const response = await fetch(entry.url, options);

			// Enforce the limit on decoded bytes, including streamed and compressed responses.
			if (response.body)
			{
				const reader = response.body.getReader();

				try
				{
					while (entry.status === 0)
					{
						const chunk = await reader.read();

						if (chunk.done)
							break;

						if (chunk.value.length > entry.data.length - entry.size)
						{
							abort(entry);
							return;
						}

						entry.data.set(chunk.value, entry.size);
						entry.size += chunk.value.length;
					}
				}
				finally
				{
					reader.releaseLock();
				}
			}

			if (entry.status === 0)
				entry.status = response.status || -1;
		}
		catch
		{
			entry.status = -1;
		}
		finally
		{
			clearTimeout(entry.timer);
		}
	}

	return {
		create(capacity)
		{
			while (requests.has(next))
				next = next === 2147483647 ? 1 : next + 1;

			const handle = next;
			next = next === 2147483647 ? 1 : next + 1;

			try
			{
				requests.set(handle, {
					url: "", controller: new AbortController(), data: new Uint8Array(capacity),
					size: 0, status: 0, timer: null
				});
				return handle;
			}
			catch
			{
				return -1;
			}
		},

		append(handle, unit)
		{
			const entry = requests.get(handle);

			if (entry)
				entry.url += String.fromCharCode(unit);
		},

		send(handle, address, length, timeout)
		{
			const entry = requests.get(handle);

			if (!entry || entry.timer !== null)
				return 0;

			const options = {
				signal: entry.controller.signal, cache: "no-store", redirect: "error", credentials: "omit"
			};

			try
			{
				if (length >= 0)
				{
					options.method = "POST";
					options.headers = { "Content-Type": "application/octet-stream" };
					options.body = new Uint8Array(context.exports.memory.buffer, Number(address), length).slice();
				}

				entry.timer = setTimeout(() => abort(entry), timeout);
				receive(entry, options);
				return 1;
			}
			catch
			{
				return 0;
			}
		},

		poll(handle, address, capacity)
		{
			const entry = requests.get(handle);

			if (!entry || entry.size > capacity)
				return -1;

			// Memory may have grown since send. Only touch the current view on a synchronous poll.
			if (entry.status > 0)
				new Uint8Array(context.exports.memory.buffer, Number(address), entry.size).set(entry.data.subarray(0, entry.size));

			return entry.status;
		},

		length(handle)
		{
			const entry = requests.get(handle);
			return entry && entry.status > 0 ? entry.size : 0;
		},

		release(handle)
		{
			const entry = requests.get(handle);

			if (!entry)
				return;

			requests.delete(handle);

			if (entry.status === 0)
				abort(entry);
		}
	};
}
