(context) =>
{
	const sockets = new Map();
	let next = 1;

	function close(socket)
	{
		if (socket && socket.readyState < 2)
			socket.close();
	}

	function message(handle)
	{
		const entry = sockets.get(handle);
		return entry && entry.messages[entry.head];
	}

	return {
		create()
		{
			while (sockets.has(next))
				next = next === 2147483647 ? 1 : next + 1;

			const handle = next;
			next = next === 2147483647 ? 1 : next + 1;
			sockets.set(handle, { socket: null, text: "", messages: [], head: 0, error: 0, code: 0 });
			return handle;
		},

		append(handle, unit)
		{
			const entry = sockets.get(handle);
			if (entry)
				entry.text += String.fromCharCode(unit);
		},

		connect(handle)
		{
			const entry = sockets.get(handle);
			if (!entry || entry.socket)
				return 0;

			const address = entry.text;
			entry.text = "";

			try
			{
				entry.socket = new WebSocket(address);
			}
			catch
			{
				entry.error = 1;
				return 0;
			}

			entry.socket.onmessage = event =>
			{
				if (typeof event.data === "string")
					entry.messages.push(event.data);
				else
				{
					entry.error = 1;
					close(entry.socket);
				}
			};

			entry.socket.onerror = () => entry.error = 1;
			entry.socket.onclose = event => entry.code = event.code;
			return 1;
		},

		send(handle)
		{
			const entry = sockets.get(handle);
			if (!entry)
				return 0;

			const text = entry.text;
			entry.text = "";

			if (!entry.socket || entry.socket.readyState !== 1)
				return 0;

			try
			{
				entry.socket.send(text);
				return 1;
			}
			catch
			{
				entry.error = 1;
				return 0;
			}
		},

		state(handle)
		{
			const entry = sockets.get(handle);
			return entry && entry.socket ? entry.socket.readyState : 3;
		},

		error(handle)
		{
			const entry = sockets.get(handle);
			return entry ? entry.error : 1;
		},

		closeCode(handle)
		{
			const entry = sockets.get(handle);
			return entry ? entry.code : 0;
		},

		length(handle)
		{
			const text = message(handle);
			return text === undefined ? -1 : text.length;
		},

		charAt(handle, index)
		{
			const text = message(handle);
			return text !== undefined && index >= 0 && index < text.length ? text.charCodeAt(index) : -1;
		},

		remove(handle)
		{
			const entry = sockets.get(handle);
			if (!entry || entry.head === entry.messages.length)
				return;

			// Drop references immediately without shifting the queue on every read.
			entry.messages[entry.head++] = undefined;

			if (entry.head === entry.messages.length)
			{
				entry.messages.length = 0;
				entry.head = 0;
			}
			else if (entry.head >= 64 && entry.head * 2 >= entry.messages.length)
			{
				entry.messages = entry.messages.slice(entry.head);
				entry.head = 0;
			}
		},

		close(handle)
		{
			const entry = sockets.get(handle);
			if (entry)
				close(entry.socket);
		},

		release(handle)
		{
			const entry = sockets.get(handle);
			if (!entry)
				return;

			sockets.delete(handle);

			if (entry.socket)
			{
				entry.socket.onmessage = null;
				entry.socket.onerror = null;
				entry.socket.onclose = null;
				close(entry.socket);
			}
		}
	};
}
