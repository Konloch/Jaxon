package rte;

import java.io.File;
import java.io.IOException;
import kernel.android.Android;

/**
 * @author Konloch
 * @date 12/21/2026
 */
public class AndroidServices extends LinServices
{
	private static final int CHDIR = 9, MKDIR = 10;
	private String home;

	public AndroidServices()
	{
		Android.lock();

		try
		{
			long state = Android.state();
			if (MAGIC.rMem64(state + 32) != 0)
				return;

			long activity = MAGIC.rMem64(state);
			long path = MAGIC.rMem64(activity + 32); //ANativeActivity.internalDataPath

			if (path != 0)
			{
				Android.call(Android.slot(MKDIR), path, 0700, 0, 0, 0, 0);
				if ((int) Android.call(Android.slot(CHDIR), path, 0, 0, 0, 0, 0) == 0)
					home = LinuxPath.string(path);
			}
		}
		finally
		{
			Android.unlock();
		}
	}

	@Override
	public String platform()
	{
		return "Android";
	}

	@Override
	public String getenv(String name)
	{
		return name != null && name.equals("HOME") ? home : null;
	}

	@Override
	public int run(File executable, String[] arguments) throws IOException
	{
		throw new IOException("Cannot launch executables on Android");
	}
}
