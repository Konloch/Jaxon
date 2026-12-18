package jaxon;

import java.io.File;
import java.io.IOException;
import yaml.Yaml;

/**
 * @author Konloch
 * @date 12/17/2026
 */
class WebPage
{
	private static final String[] FIELDS = {"template", "title", "width", "height", "fullscreen", "pointer-lock"};
	private static final String[] TOKENS = {"%jaxon%", "%name%", "%title%", "%width%", "%height%", "%fullscreen%", "%pointer-lock%"};
	final File template;
	private final String source;
	private final String[] values = new String[TOKENS.length];

	WebPage(Yaml html, String projectName) throws IOException
	{
		if (html != null)
			ProjectBuild.fields(html, FIELDS);

		String path = ProjectBuild.option(html, "template");
		String title = ProjectBuild.option(html, "title");

		if (path == null)
		{
			template = null;
			source = WebRuntime.text("js/templates/index.html");
			if (source == null)
				throw new IOException("Missing default HTML template in Jaxon");
		}
		else
		{
			template = ProjectBuild.projectPath(null, path, "HTML template");
			if (!template.isFile())
				throw new IOException("Missing HTML template: " + path);

			source = ProjectBuild.read(template.getPath());
		}

		int start = source.indexOf("%jaxon%");
		if (start < 0 || source.indexOf("%jaxon%", start + 1) >= 0)
			throw new IOException("HTML template must contain exactly one %jaxon% placeholder");

		values[1] = WebEncoding.attribute(projectName == null ? "Jaxon" : projectName);
		values[2] = title == null ? values[1] : WebEncoding.attribute(title);
		values[3] = dimension(html, "width", "800");
		values[4] = dimension(html, "height", "600");
		values[5] = flag(html, "fullscreen");
		values[6] = flag(html, "pointer-lock");
	}

	private static String dimension(Yaml html, String key, String fallback) throws IOException
	{
		String value = ProjectBuild.option(html, key);
		if (value == null)
			return fallback;

		int size = 0;
		for (int i = 0; i < value.length(); i++)
		{
			int digit = value.charAt(i) - '0';
			if (digit < 0 || digit > 9 || size > (Integer.MAX_VALUE - digit) / 10)
				throw new IOException("html." + key + " must be a positive integer");
			size = size * 10 + digit;
		}

		if (size == 0)
			throw new IOException("html." + key + " must be a positive integer");

		return String.valueOf(size);
	}

	private static String flag(Yaml html, String key) throws IOException
	{
		Yaml option = html == null ? null : html.get(key);
		if (option != null && option.type() != Yaml.BOOLEAN)
			throw new IOException("html." + key + " must be true or false");

		return option != null && option.booleanValue() ? "true" : "false";
	}

	String render(String script) throws IOException
	{
		//Only scan the template. Inserted titles and scripts can contain literal tokens.
		StringBuilder page = new StringBuilder();
		int start = 0;
		for (int i = 0; i < source.length(); i++)
		{
			if (source.charAt(i) != '%')
				continue;

			for (int j = 0; j < TOKENS.length; j++)
			{
				if (!source.startsWith(TOKENS[j], i))
					continue;

				page.append(source, start, i);
				page.append(j == 0 ? script : values[j]);
				start = i + TOKENS[j].length();
				i = start - 1;
				break;
			}
		}

		page.append(source, start, source.length());
		return page.toString();
	}
}
