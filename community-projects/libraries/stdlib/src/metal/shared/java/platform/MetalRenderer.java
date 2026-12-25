package java.platform;

/**
 * Metal triangle renderer for an Apple window. The two shader entry points
 * vertexMain and fragmentMain share the uploaded words at buffer index zero.
 *
 * @author Konloch
 * @date 12/22/2026
 */
public final class MetalRenderer
{
	private static final int DEPTH32_FLOAT = 252, LESS = 1, PRIVATE = 2, RENDER_TARGET = 4;
	private static final int BGRA8_UNORM = 80, CLEAR = 2, STORE = 1, TRIANGLE = 3, COMPLETED = 4;
	private long device, queue, pipeline, layer, buffer, depth, state;
	private long command, encoder, drawable;
	private int width, height, capacity, uploaded;
	private boolean failed, hidden;
	private final String source;
	private final boolean depthTest;
	private final double[] bounds = new double[4], frame = new double[4], size = new double[2], clear = new double[4];

	public MetalRenderer(String source, boolean depthTest)
	{
		this.source = source;
		this.depthTest = depthTest;
	}

	public boolean available()
	{
		return !failed && MetalWindow.view() != 0;
	}

	private long attachment(long descriptor)
	{
		return MetalWindow.send(MetalWindow.send(descriptor, "colorAttachments"), "objectAtIndexedSubscript:", 0);
	}

	private boolean open()
	{
		device = MTLCreateSystemDefaultDevice();

		if (device == 0)
			return false;

		queue = MetalWindow.send(device, "newCommandQueue");

		if (queue == 0)
			return false;

		long library = MetalWindow.send(device, "newLibraryWithSource:options:error:", MetalWindow.string(source), 0, 0);

		try
		{
			if (library == 0)
				return false;

			long vertex = 0, fragment = 0, descriptor = 0;

			try
			{
				vertex = MetalWindow.send(library, "newFunctionWithName:", MetalWindow.string("vertexMain"));
				fragment = MetalWindow.send(library, "newFunctionWithName:", MetalWindow.string("fragmentMain"));

				if (vertex == 0 || fragment == 0)
					return false;

				descriptor = MetalWindow.send(MetalWindow.type("MTLRenderPipelineDescriptor"), "new");
				MetalWindow.send(descriptor, "setVertexFunction:", vertex);
				MetalWindow.send(descriptor, "setFragmentFunction:", fragment);
				MetalWindow.send(attachment(descriptor), "setPixelFormat:", BGRA8_UNORM);

				if (depthTest)
					MetalWindow.send(descriptor, "setDepthAttachmentPixelFormat:", DEPTH32_FLOAT);

				pipeline = MetalWindow.send(device, "newRenderPipelineStateWithDescriptor:error:", descriptor, 0);
			}
			finally
			{
				MetalWindow.send(descriptor, "release");
				MetalWindow.send(fragment, "release");
				MetalWindow.send(vertex, "release");
			}
		}
		finally
		{
			MetalWindow.send(library, "release");
		}

		if (pipeline == 0)
			return false;

		layer = MetalWindow.send(MetalWindow.type("CAMetalLayer"), "new");

		if (layer == 0)
			return false;

		MetalWindow.send(layer, "setDevice:", device);
		MetalWindow.send(layer, "setPixelFormat:", BGRA8_UNORM);
		return MetalWindow.attach(layer);
	}

	private boolean createDepth(int width, int height)
	{
		MetalWindow.send(depth, "release");
		depth = 0;

		long texture = MetalWindow.send(MetalWindow.type("MTLTextureDescriptor"), "new");

		try
		{
			MetalWindow.send(texture, "setPixelFormat:", DEPTH32_FLOAT);
			MetalWindow.send(texture, "setWidth:", width);
			MetalWindow.send(texture, "setHeight:", height);
			MetalWindow.send(texture, "setStorageMode:", PRIVATE);
			MetalWindow.send(texture, "setUsage:", RENDER_TARGET);
			depth = MetalWindow.send(device, "newTextureWithDescriptor:", texture);
		}
		finally
		{
			MetalWindow.send(texture, "release");
		}

		if (depth == 0 || state != 0)
			return depth != 0;

		long descriptor = MetalWindow.send(MetalWindow.type("MTLDepthStencilDescriptor"), "new");

		try
		{
			MetalWindow.send(descriptor, "setDepthCompareFunction:", LESS);
			MetalWindow.send(descriptor, "setDepthWriteEnabled:", 1);
			state = MetalWindow.send(device, "newDepthStencilStateWithDescriptor:", descriptor);
		}
		finally
		{
			MetalWindow.send(descriptor, "release");
		}

		return state != 0;
	}

	private boolean layout(int w, int h)
	{
		MetalWindow.bounds(bounds);

		if (bounds[2] <= 0 || bounds[3] <= 0)
			return false;

		// Aspect fit the logical window, even when present() supplies a smaller image.
		double scale = bounds[2] / MetalWindow.width();
		if (scale * MetalWindow.height() > bounds[3])
			scale = bounds[3] / MetalWindow.height();

		double columns = MetalWindow.width() * scale, rows = MetalWindow.height() * scale;
		double left = bounds[0] + (bounds[2] - columns) / 2, top = bounds[1] + (bounds[3] - rows) / 2;

		if (width == w && height == h && frame[0] == left && frame[1] == top && frame[2] == columns && frame[3] == rows)
			return true;

		frame[0] = left;
		frame[1] = top;
		frame[2] = columns;
		frame[3] = rows;
		size[0] = width = w;
		size[1] = height = h;

		long transaction = MetalWindow.type("CATransaction");
		MetalWindow.send(transaction, "begin");

		try
		{
			MetalWindow.send(transaction, "setDisableActions:", 1);
			MetalWindow.invoke(layer, "setFrame:", MAGIC.addr(frame[0]), 0);
			MetalWindow.invoke(layer, "setDrawableSize:", MAGIC.addr(size[0]), 0);
		}
		finally
		{
			MetalWindow.send(transaction, "commit");
		}

		return true;
	}

	private boolean encode(int[] data, int words, int clearColor)
	{
		if (buffer == 0 || capacity < words)
		{
			MetalWindow.send(buffer, "release");
			buffer = MetalWindow.send(device, "newBufferWithLength:options:", Math.max(data.length, 1) * 4L, 0);
			capacity = data.length;
		}

		long address = MetalWindow.send(buffer, "contents");

		if (address == 0)
			return false;

		uploaded = words;

		if (words > 0)
			MetalWindow.memcpy(address, MAGIC.addr(data[0]), words * 4L);

		long pass = MetalWindow.send(MetalWindow.type("MTLRenderPassDescriptor"), "renderPassDescriptor");
		long color = attachment(pass);
		MetalWindow.send(color, "setTexture:", MetalWindow.send(drawable, "texture"));
		MetalWindow.send(color, "setLoadAction:", CLEAR);
		MetalWindow.send(color, "setStoreAction:", STORE);

		clear[0] = (clearColor >> 16 & 255) / 255.0;
		clear[1] = (clearColor >> 8 & 255) / 255.0;
		clear[2] = (clearColor & 255) / 255.0;
		clear[3] = 1;
		MetalWindow.invoke(color, "setClearColor:", MAGIC.addr(clear[0]), 0);

		if (depthTest)
		{
			long depthAttachment = MetalWindow.send(pass, "depthAttachment");
			MetalWindow.send(depthAttachment, "setTexture:", depth);
			MetalWindow.send(depthAttachment, "setLoadAction:", CLEAR);
		}

		command = MetalWindow.send(queue, "commandBuffer");
		encoder = MetalWindow.send(command, "renderCommandEncoderWithDescriptor:", pass);

		if (encoder == 0)
			return false;

		MetalWindow.send(encoder, "setRenderPipelineState:", pipeline);
		MetalWindow.send(encoder, "setVertexBuffer:offset:atIndex:", buffer, 0, 0);
		MetalWindow.send(encoder, "setFragmentBuffer:offset:atIndex:", buffer, 0, 0);

		if (depthTest)
			MetalWindow.send(encoder, "setDepthStencilState:", state);

		return true;
	}

	public boolean begin(int[] data, int words, int w, int h, int clearColor)
	{
		if (data == null || words < 0 || words > data.length || w <= 0 || h <= 0)
			throw new IllegalArgumentException("Invalid Metal frame");

		if (encoder != 0)
			throw new IllegalStateException("Metal frame already open");

		if (!available())
			return false;

		try
		{
			if (device == 0 && !open())
				return disable();

			if (depthTest && (width != w || height != h) && !createDepth(w, h))
				return disable();

			if (!layout(w, h))
				return false;

			drawable = MetalWindow.send(layer, "nextDrawable");

			if (drawable == 0)
				return false;

			if (!encode(data, words, clearColor))
				return disable();

			return true;
		}
		catch (RuntimeException e)
		{
			return disable();
		}
	}

	public void draw(int start, int count)
	{
		draw(start, count, -1);
	}

	// An optional second vertex binding points at a draw header in the same buffer.
	public void draw(int start, int count, int header)
	{
		if (encoder == 0)
			throw new IllegalStateException("Metal frame not open");

		if (start < 0 || count < 0 || header < -1 || header >= uploaded)
			throw new IllegalArgumentException("Invalid Metal draw");

		if (header >= 0)
			MetalWindow.send(encoder, "setVertexBuffer:offset:atIndex:", buffer, header * 4L, 1);

		MetalWindow.send(encoder, "drawPrimitives:vertexStart:vertexCount:", TRIANGLE, start, count);
	}

	public boolean finish()
	{
		if (encoder == 0)
			return false;

		try
		{
			MetalWindow.send(encoder, "endEncoding");
			MetalWindow.send(command, "presentDrawable:", drawable);
			MetalWindow.send(command, "commit");

			// The upload buffer can be reused once the GPU finishes consuming it.
			MetalWindow.send(command, "waitUntilCompleted");

			if (MetalWindow.send(command, "status") != COMPLETED)
				return disable();

			if (hidden)
			{
				MetalWindow.send(layer, "setHidden:", 0);
				hidden = false;
			}

			return true;
		}
		catch (RuntimeException e)
		{
			return disable();
		}
		finally
		{
			encoder = command = drawable = 0;
		}
	}

	public void hide()
	{
		if (layer != 0 && !hidden)
		{
			MetalWindow.send(layer, "setHidden:", 1);
			hidden = true;
		}
	}

	private boolean disable()
	{
		close();
		return false;
	}

	public void close()
	{
		if (layer != 0)
		{
			MetalWindow.send(layer, "removeFromSuperlayer");
			MetalWindow.send(layer, "release");
		}

		MetalWindow.send(state, "release");
		MetalWindow.send(depth, "release");
		MetalWindow.send(buffer, "release");
		MetalWindow.send(pipeline, "release");
		MetalWindow.send(queue, "release");
		MetalWindow.send(device, "release");
		encoder = command = drawable = 0;
		state = depth = layer = buffer = pipeline = queue = device = 0;
		failed = true;
	}

	@Import("/System/Library/Frameworks/Metal.framework/Metal")
	private static native long MTLCreateSystemDefaultDevice();
}
