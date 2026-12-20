package jaxon;

import java.io.IOException;
import java.platform.Platform;
import java.platform.WindowsServices;

/**
 * @author Konloch
 * @date 12/19/2026
 */
class WindowsPath
{
	private static String without(String path, String bin, boolean literal)
	{
		StringBuilder result = new StringBuilder();
		boolean first = true, found = false;

		int start = 0;
		for (int i = 0; i <= path.length(); i++)
			if (i == path.length() || path.charAt(i) == ';')
			{
				String entry = path.substring(start, i);
				if ((!literal || entry.indexOf('%') < 0) && Platform.windows().matchesDirectory(entry, bin))
					found = true;
				else
				{
					if (!first)
						result.append(';');

					result.append(entry);
					first = false;
				}

				start = i + 1;
			}

		return found ? result.toString() : path;
	}

	static void update(String bin, boolean install) throws IOException
	{
		WindowsServices windows = Platform.windows();
		String user = windows.searchPath(false), machine = windows.searchPath(true);
		String remaining = without(user, bin, false);

		if (install)
		{
			if (!remaining.equals(user) || !without(machine, bin, false).equals(machine))
				return;

			windows.setSearchPath(false, user, user.length() == 0 ? bin : user + ';' + bin);
		}
		else
		{
			String system = without(machine, bin, true);
			boolean changed = !system.equals(machine);
			if (changed)
				windows.setSearchPath(true, machine, system);

			try
			{
				if (!remaining.equals(user))
					windows.setSearchPath(false, user, remaining);
			}
			catch (IOException e)
			{
				if (changed)
					windows.setSearchPath(true, system, machine);

				throw e;
			}
		}

		windows.notifyEnvironmentChanged();
	}
}
