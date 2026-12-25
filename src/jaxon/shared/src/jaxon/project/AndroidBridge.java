package jaxon.project;

import java.nio.ByteBuffer;
import sjc.memory.ImageContainer;

/**
 * @author Konloch
 * @date 12/21/2026
 */
class AndroidBridge
{
	static final String[] IMPORTS = {
			"dlopen", "dlsym", "dlclose", "pthread_create", "pthread_detach", "ANativeActivity_finish", "usleep",
			"_exit", "__android_log_write", "chdir", "mkdir", "ANativeWindow_setBuffersGeometry", "ANativeWindow_lock",
			"ANativeWindow_unlockAndPost", "AInputQueue_getEvent", "AInputQueue_preDispatchEvent", "AInputQueue_finishEvent",
			"AInputEvent_getType", "AMotionEvent_getAction", "AMotionEvent_getX", "AMotionEvent_getY",
			"AKeyEvent_getAction", "AKeyEvent_getKeyCode", "AKeyEvent_getMetaState", "ANativeWindow_getWidth",
			"ANativeWindow_getHeight", "pthread_exit", "AMotionEvent_getPointerCount", "AMotionEvent_getPointerId",
			"ANativeActivity_showSoftInput", "ANativeActivity_hideSoftInput", "AInputEvent_getSource"
	};
	private static final int GOT = AndroidElf.PAGE, STATE = GOT + 4096, THREAD = 4608;

	static void write(ByteBuffer out, ImageContainer image, int bias)
	{
		//ANativeActivity_onCreate runs on the framework thread.
		out.putInt(0xA9BF7BF3); //stp x19,x30,[sp,#-16]!
		address(out, 19, STATE);
		out.putInt(0xF9000260); //str x0,[x19]
		out.putInt(0xF9400009); //ldr x9,[x0]

		callback(out, 1, 24, 1); //resume
		callback(out, 3, 24, 0); //pause
		callback(out, 5, 32, 1); //destroy
		callback(out, 7, 8, -1); //window created
		callback(out, 10, 8, 0);
		callback(out, 11, 16, -1); //input queue created
		callback(out, 12, 16, 0);

		out.putInt(0x9100C260); //add x0,x19,#48
		out.putInt(0xAA1F03E1);
		address(out, 2, THREAD);
		out.putInt(0xAA1303E3);
		call(out, 3);
		out.putInt(0x350000A0); //cbnz w0,failed
		out.putInt(0xF9401A60);
		call(out, 4);
		out.putInt(0x14000004);
		out.putInt(0xF9400260);
		call(out, 5);
		out.putInt(0xA8C17BF3);
		out.putInt(0xD65F03C0);

		//Keep the Java event loop off the framework thread.
		out.position(THREAD);
		for (int reg = 19; reg <= 29; reg += 2)
			out.putInt(0xA9BF03E0 | (reg + 1) << 10 | reg);

		for (int reg = 8; reg <= 14; reg += 2)
			out.putInt(0x6DBF03E0 | (reg + 1) << 10 | reg);

		address(out, 21, GOT);
		address(out, 19, image.startUnit);

		int code = image.startCode + bias;
		int distance = code - out.position();
		if (distance >= -0x08000000 && distance < 0x08000000)
			out.putInt(0x94000000 | (distance >> 2 & 0x03FFFFFF));
		else
		{
			address(out, 16, code);
			out.putInt(0xD63F0200); //blr x16
		}

		address(out, 9, STATE);
		out.putInt(0xF9400120);
		call(out, 5);
		out.putInt(0xAA1F03E0);

		for (int reg = 14; reg >= 8; reg -= 2)
			out.putInt(0x6CC103E0 | (reg + 1) << 10 | reg);

		for (int reg = 29; reg >= 19; reg -= 2)
			out.putInt(0xA8C103E0 | (reg + 1) << 10 | reg);

		out.putInt(0xD65F03C0);
		out.position(THREAD + 256 + 13 * 64);
	}

	private static void callback(ByteBuffer out, int slot, int field, int value)
	{
		int code = THREAD + 256 + slot * 64;
		address(out, 10, code);
		out.putInt(0xF900012A | slot << 10);
		int next = out.position();

		out.position(code);
		address(out, 8, STATE);
		out.putInt(0x9100A109); //add x9,x8,#40
		out.putInt(0x885FFD2A); //ldaxr w10,[x9]
		out.putInt(0x35FFFFEA);
		out.putInt(0x5280002A);
		out.putInt(0x880B7D2A); //stxr w11,w10,[x9]
		out.putInt(0x35FFFF8B);

		if (value >= 0)
			out.putInt(0xD2800001 | value << 5);

		out.putInt(0xF9000101 | field << 7);

		if (slot == 7)
		{
			//A replacement native window can reuse the previous address.
			out.putInt(0xF9401D0A); //ldr x10,[x8,#56]
			out.putInt(0x9100054A); //add x10,x10,#1
			out.putInt(0xF9001D0A); //str x10,[x8,#56]
		}

		out.putInt(0x889FFD3F); //stlr wzr,[x9]

		if (slot == 5)
		{
			//The activity owns the process and its single static SJC runtime.
			out.putInt(0x52800000);
			call(out, 7);
		}

		out.putInt(0xD65F03C0);
		out.position(next);
	}

	private static void address(ByteBuffer out, int reg, int target)
	{
		int pages = (target >> 12) - (out.position() >> 12);
		out.putInt(0x90000000 | (pages & 3) << 29 | (pages >> 2 & 0x7FFFF) << 5 | reg);
		out.putInt(0x91000000 | (target & 4095) << 10 | reg << 5 | reg);
	}

	private static void call(ByteBuffer out, int index)
	{
		int distance = GOT + index * 8 - out.position();
		out.putInt(0x58000010 | (distance >> 2 & 0x7FFFF) << 5);
		out.putInt(0xD63F0200);
	}
}
