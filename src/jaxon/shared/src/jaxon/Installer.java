package jaxon;

import java.io.*;

/**
 * @author Konloch
 * @since 12/10/2026
 */
class Installer
{
	static int run(String[] args)
	{
		String action = args[0], component = args.length > 1 ? args[1] : "all";
		boolean token = action.equals("install") && component.equals("api");

		if(action.equals("upgrade") && args.length != 1 || token && (args.length != 3 || args[2].length() == 0) ||
				!token && args.length > 1 && (args.length != 2 ||
				!(component.equals("system-path") || component.equals("jdk") || component.equals("api"))))
			return Jaxon.error("Usage: jaxon install [system-path | jdk | api <token>], jaxon uninstall [system-path | jdk | api], or jaxon upgrade");

		try
		{
			return Host.install(action, component, token ? args[2] : null);
		}
		catch (IOException e)
		{
			System.out.println(e.getMessage());
			return 1;
		}
	}
}
