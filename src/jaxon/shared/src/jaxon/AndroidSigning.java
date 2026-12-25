package jaxon;

import java.io.*;
import yaml.Yaml;

/**
 * @author Konloch
 * @date 12/21/2026
 */
class AndroidSigning
{
	private static final String[] FIELDS = {"keystore", "alias", "storePassword", "keyPassword"};
	final File keystore;
	final String alias, storePassword, keyPassword;

	AndroidSigning(Yaml options) throws IOException
	{
		ProjectBuild.fields(options, FIELDS);
		String path = ProjectBuild.option(options, "keystore");
		alias = ProjectBuild.option(options, "alias");
		storePassword = ProjectBuild.option(options, "storePassword");
		keyPassword = ProjectBuild.option(options, "keyPassword");

		if (path == null || alias == null || storePassword == null)
			throw new IOException("Android release signing requires keystore, alias and storePassword");

		keystore = new File(path);
	}

	File file() throws IOException
	{
		Host.checkPath(keystore);

		if (!keystore.isFile() || keystore.length() <= 0 || keystore.length() > 16777216)
			throw new IOException("Missing or invalid Android keystore " + keystore.getPath());

		return keystore;
	}

	String password(String value) throws IOException
	{
		if (!value.startsWith("${") || !value.endsWith("}") || value.length() < 4)
			throw new IOException("Android signing passwords must use ${ENVIRONMENT_VARIABLE}");

		String variable = value.substring(2, value.length() - 1);
		String password = System.getenv(variable);
		if (password == null || password.length() == 0)
			throw new IOException("Missing Android signing environment variable " + variable);

		return password;
	}

	static int run(String[] args)
	{
		if (args.length != 4 || !args[1].equals("new") || !args[2].equals("android"))
			return Jaxon.error("Usage: jaxon key new android <file.p12>");

		try
		{
			File file = new File(args[3]);
			Host.checkPath(file);

			if (file.exists())
				throw new IOException("Refusing to overwrite " + file.getPath());

			String password = System.getenv("ANDROID_STORE_PASSWORD");
			if (password == null || password.length() < 6)
				throw new IOException("Set ANDROID_STORE_PASSWORD to at least six characters");

			File stage = new File(file.getParentFile(), ".jaxon-key-" + Host.processId());
			File generated = new File(stage, "release.p12");
			if (!stage.mkdir())
				throw new IOException("Could not create " + stage.getPath());

			try
			{
				generate(generated, password);

				if (!Host.move(generated, file, false))
					throw new IOException("Could not create " + file.getPath());
			}
			finally
			{
				if (generated.isFile())
					generated.delete();

				stage.delete();
			}

			System.out.println("Created " + file.getPath() + " with alias release");
			return 0;
		}
		catch (IOException e)
		{
			return Jaxon.error(e.getMessage());
		}
	}

	private static void generate(File file, String password) throws IOException
	{
		AndroidKey key = new AndroidKey();

		try
		{
			byte[] publicKey = key.create();
			byte[] certificate = AndroidSigner.certificate(key, publicKey, true);
			key.save(file, password, certificate);
		}
		finally
		{
			key.close();
		}
	}
}
