package jaxon;

import java.io.*;
import java.util.HashSet;
import java.util.Set;
import yaml.Yaml;

/**
 * @author Konloch
 * @date 12/17/2026
 */
class WebModules
{
	private final WebResources resources;
	private final Set<String> names = new HashSet<>();
	private final StringBuilder modules = new StringBuilder();
	private final StringBuilder initializers = new StringBuilder();

	WebModules(WebResources resources)
	{
		this.resources = resources;
		names.add("jaxon");
		names.add("__proto__");
		builtin("awt");
		builtin("input");
		builtin("jaxonHttp");
		builtin("webgl");
		builtin("websocket");
	}

	private void builtin(String name)
	{
		String source = WebRuntime.text("js/js/" + name + ".js");
		if (source == null)
			throw new IllegalArgumentException("Missing built-in JavaScript module: " + name);

		names.add(name);
		append(modules, name, source);
	}

	void add(File root, Yaml manifest) throws IOException
	{
		resources.add(root, manifest);

		Yaml javascript = manifest.get("javascript");
		if (javascript == null)
			return;

		if (javascript.type() != Yaml.MAPPING)
			throw new IOException("javascript must be a mapping in jaxon.yaml");

		for (Yaml field : javascript)
			if (!field.key().equals("imports") && !field.key().equals("startup"))
				throw new IOException("Unknown javascript field in jaxon.yaml: " + field.key());

		Yaml imports = javascript.get("imports"), startup = javascript.get("startup");
		File initializer = startup == null ? null : source(root, startup);

		if (imports != null)
		{
			if (imports.type() != Yaml.MAPPING)
				throw new IOException("javascript.imports must map module names to JavaScript files");

			for (Yaml entry : imports)
			{
				String name = entry.key();
				checkName(name);

				if (!names.add(name))
					throw new IOException("Duplicate JavaScript import: " + name);

				File file = source(root, entry);
				if (file.equals(initializer))
					throw new IOException("Use separate files for javascript.startup and javascript.imports: " + file.getPath());

				append(modules, name, ProjectBuild.read(file.getPath()));
			}
		}

		if (initializer != null)
			append(initializers, null, ProjectBuild.read(initializer.getPath()));
	}

	private static void checkName(String name) throws IOException
	{
		if (name.length() == 0)
			throw new IOException("Empty JavaScript import name");

		for (int i = 0; i < name.length(); i++)
		{
			char c = name.charAt(i);
			if (c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9' || "_.$-".indexOf(c) >= 0)
				continue;

			throw new IOException("Invalid JavaScript import name: " + name);
		}
	}

	private File source(File root, Yaml entry) throws IOException
	{
		if (entry.type() != Yaml.STRING)
			throw new IOException("Expected a JavaScript file for " + entry.key());

		File file = ProjectBuild.projectPath(root, entry.stringValue(), "JavaScript module");
		if (!file.isFile())
			throw new IOException("Missing JavaScript module: " + file.getPath());

		resources.input(file);
		return file;
	}

	private static void append(StringBuilder out, String name, String source)
	{
		String text = source.trim();
		if (text.endsWith(";"))
			text = text.substring(0, text.length() - 1).trim();

		if (text.length() == 0)
			throw new IllegalArgumentException("Empty JavaScript factory");

		if (out.length() > 0)
			out.append(",\n");

		if (name != null)
			out.append('"').append(name).append("\": ");

		//Keep the closing parenthesis outside a trailing line comment.
		out.append('(').append(text).append("\n)");
	}

	String factories()
	{
		return "{\n" + modules.toString() + "\n}";
	}

	String startup()
	{
		return "[\n" + initializers.toString() + "\n]";
	}
}
