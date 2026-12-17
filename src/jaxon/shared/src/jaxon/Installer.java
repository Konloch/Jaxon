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
		boolean upgrade = action.equals("upgrade");

		if(upgrade && args.length > 2)
			return Jaxon.error("Usage: jaxon upgrade [local | remote]");

		if(token && (args.length != 3 || args[2].length() == 0) ||
				!upgrade && !token && args.length > 1 && (args.length != 2 ||
				!(component.equals("system-path") || component.equals("jdk") || component.equals("api"))))
			return Jaxon.error("Usage: jaxon install [system-path | jdk | api <token>] or jaxon uninstall [system-path | jdk | api]");

		try
		{
			if(upgrade)
			{
				if(args.length == 1)
				{
					System.out.print("type local for local or remote for remote ");
					component = Host.readLine();
				}

				component = Jaxon.lower(SourceCatalog.trim(component));

				if(!component.equals("local") && !component.equals("remote"))
					return Jaxon.error("Usage: jaxon upgrade [local | remote]");
			}

			return Host.install(action, component, token ? args[2] : null);
		}
		catch (IOException e)
		{
			System.out.println(e.getMessage());
			return 1;
		}
	}
}
