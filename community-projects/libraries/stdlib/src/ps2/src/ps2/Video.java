package ps2;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public final class Video
{
	public static final int WIDTH = 640, HEIGHT = 448;
	private static final int PIXELS = WIDTH * HEIGHT, GIF = 2, PSM_32 = 0;
	private static final int[] pixels = new int[PIXELS + 16];
	private static final int[] packet = new int[128];
	private static int source, chain, page;

	@Link
	private static native int graph_initialize(int address, int width, int height, int format, int x, int y);

	@Link
	private static native void graph_set_framebuffer_filtered(int address, int width, int format, int x, int y);

	@Link
	private static native void graph_disable_output();

	@Link("graph_wait_vsync")
	public static native void waitForVBlank();

	@Link
	private static native int dma_channel_initialize(int channel, int handler, int flags);

	@Link
	private static native int dma_channel_send_chain(int channel, int data, int count, int flags, int scratchpad);

	@Link
	private static native int dma_channel_wait(int channel, int timeout);

	@Link
	private static native int dma_channel_shutdown(int channel, int flags);

	@Link
	private static native int draw_texture_transfer(int packet, int data, int width, int height, int format, int address, int stride);

	@Link
	private static native int draw_texture_flush(int packet);

	@Link
	private static native void SyncDCache(int start, int end);

	public static void init()
	{
		// Keep both DMA ranges on whole EE cache lines.
		source = (MAGIC.addr(pixels[0]) + 63) & ~63;
		chain = (MAGIC.addr(packet[0]) + 63) & ~63;
		page = PIXELS;

		if (dma_channel_initialize(GIF, 0, 0) < 0 || graph_initialize(0, WIDTH, HEIGHT, PSM_32, 0, 0) < 0)
			rte.DynamicRuntime.rtError();
	}

	public static int backBuffer()
	{
		return source;
	}

	public static void swap()
	{
		// The chain references the pixel data, so flush it separately from the tags.
		int end = draw_texture_transfer(chain, source, WIDTH, HEIGHT, PSM_32, page, WIDTH);
		end = draw_texture_flush(end);
		SyncDCache(source, source + PIXELS * 4);

		if (dma_channel_send_chain(GIF, chain, (end - chain) >> 4, 0, 0) < 0 || dma_channel_wait(GIF, 0) < 0)
			rte.DynamicRuntime.rtError();

		// PS2SDK takes GS framebuffer addresses in 32-bit words.
		waitForVBlank();
		graph_set_framebuffer_filtered(page, WIDTH, PSM_32, 0, 0);
		page = PIXELS - page;
	}

	public static void close()
	{
		graph_disable_output();
		dma_channel_shutdown(GIF, 0);
	}
}
