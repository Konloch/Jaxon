package jaxon;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.*;
import java.nio.file.Files;
import sjc.backend.ArchFactory;
import sjc.compbase.Context;
import sjc.compbase.StringList;
import sjc.frontend.SScanner;
import sjc.frontend.SScanSym;
import sjc.osio.*;
import sjc.output.SharedLibrary;
import sjc.real.EmulReal;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public class HostIO extends OsIO
{
	public boolean failed;
	public File environment;
	public File output;
	public BinaryAnalysis analysis;
	String mainClass, projectVersion, libraryName, targetPlatform, firmwareEntry;
	SharedLibrary libraryOutput;
	NativeDependencies libraries;
	RuntimeSources runtime;
	String sdkRoot;
	sjc.backend.wasm.WASM wasm;
	File bindings;
	boolean wasi;
	private String kernelPath;
	private byte[] kernelSource;

	void library(File kernel, String name)
	{
		libraryName = name;
		kernelPath = kernel.getPath();
		kernelSource = "package kernel; public class Kernel { public static void main() { MAGIC.doStaticInit(); } }".getBytes(StandardCharsets.UTF_8);
	}

	private SScanner scanner(File input, byte[] source, boolean javaSource)
	{
		TextReader reader = new TextReader();
		reader.initData(source, javaSource);
		Context context = new Context(this);
		context.arch = ArchFactory.getArchitecture(null, null, context.out);
		context.arch.real = new EmulReal();
		StringList file = new StringList(input.getPath());
		context.addFile(file);

		SScanner scanner = new SScanner();
		scanner.init(reader, file.tablePos, context);
		return scanner;
	}

	String singleMain(File source, String name) throws IOException
	{
		SScanner scanner = scanner(source, Files.readAllBytes(source.toPath()), true);
		if (scanner.nxtSym.type != SScanner.S_OKE || scanner.nxtSym.par != SScanner.O_PACK)
			return name;

		StringBuilder pack = new StringBuilder();
		while (scanner.next() && scanner.nxtSym.type == SScanner.S_ID)
		{
			pack.append(scanner.nxtSym.strBuf).append('.');
			scanner.next();

			if (scanner.nxtSym.type != SScanner.S_DEL || scanner.nxtSym.par != SScanner.D_DOT)
				break;
		}

		return pack.append(name).toString();
	}

	void entrypoint(File kernel, String mainClass) throws IOException
	{
		byte[] source = Files.readAllBytes(kernel.toPath());
		SScanner scanner = scanner(kernel, source, false);

		String target = mainClass == null ? "app.AppEntry.start" : mainClass + ".main";
		String error = "Cannot bind " + target + " in " + kernel.getPath()
				+ ": expected one application startup call";
		String imported = null;
		int call = -1, arguments = -1, close = -1, depth = 0;
		boolean empty = false;
		String[] words = new String[5];
		int[] starts = new int[5];
		for (; scanner.nxtSym.type != SScanner.S_EOF; scanner.next())
		{
			if (scanner.nxtSym.type == SScanner.S_ERR)
				throw new IOException(error);

			if (depth > 0 && scanner.nxtSym.type == SScanner.S_ENC)
			{
				if (scanner.nxtSym.par == SScanner.E_RO)
					depth++;
				else if (scanner.nxtSym.par == SScanner.E_RC && --depth == 0)
					close = scanner.nxtSym.sypos;
			}

			for (int i = 1; i < words.length; i++)
			{
				words[i - 1] = words[i];
				starts[i - 1] = starts[i];
			}

			words[4] = bindingToken(scanner.nxtSym);
			starts[4] = scanner.nxtSym.sypos;
			if (words[0] == null)
				continue;

			int first, end;
			if (words[0].equals("import") && words[1].equals("app") && words[2].equals(".") &&
					(words[3].equals("Main") || (mainClass != null && words[3].equals("AppEntry"))) && words[4].equals(";"))
			{
				if (imported != null)
					throw new IOException(error);

				imported = words[3];
				first = 0;
				end = 5;
			}
			else if (!words[0].equals(".") && words[1].equals(imported) && words[2].equals(".") &&
					(words[3].equals("main") || (words[1].equals("AppEntry") && words[3].equals("start"))) && words[4].equals("("))
			{
				if (call >= 0)
					throw new IOException(error);

				call = starts[1];
				arguments = scanner.nxtSym.syposE;
				depth = 1;
				empty = scanner.lahSym.type == SScanner.S_ENC && scanner.lahSym.par == SScanner.E_RC;
				first = 1;
				end = 4;
			}
			else
				continue;

			for (int i = first; i < end; i++)
				for (int j = 0; j < words[i].length(); j++)
					source[starts[i] + j] = ' ';
		}

		if (mainClass == null && call < 0)
			return;

		if (close < 0)
			throw new IOException(error);

		ByteArrayOutputStream bound = new ByteArrayOutputStream();
		bound.write(source, 0, call);
		bound.write(target.getBytes(StandardCharsets.UTF_8));
		bound.write(source, call, arguments - call);

		if (empty)
			bound.write("new java.lang.String[0]".getBytes(StandardCharsets.UTF_8));
		else
			bound.write("(java.lang.String[])(".getBytes(StandardCharsets.UTF_8));

		bound.write(source, arguments, close - arguments);
		if (!empty)
			bound.write(')');

		bound.write(source, close, source.length - close);
		kernelSource = bound.toByteArray();
		kernelPath = kernel.getPath();
		this.mainClass = mainClass;
	}

	private static String bindingToken(SScanSym token)
	{
		if (token.type == SScanner.S_ID)
			return token.strBuf;
		if (token.type == SScanner.S_OKE && token.par == SScanner.O_IMPT)
			return "import";
		if (token.type == SScanner.S_DEL && token.par == SScanner.D_DOT)
			return ".";
		if (token.type == SScanner.S_DEL && token.par == SScanner.D_SEM)
			return ";";
		if (token.type == SScanner.S_ENC && token.par == SScanner.E_RO)
			return "(";

		return "";
	}

	public byte[] readFile(String name)
	{
		if (name.startsWith(DevkitARM.PREFIX))
			return DevkitARM.read(name, mainClass);

		if (name.startsWith(WebRuntime.PREFIX))
			return WebRuntime.read(name);

		if (name.startsWith(WasmLang.PREFIX))
			return WasmLang.read(name);

		if (wasm != null && name.startsWith(WasmRuntime.PREFIX))
			return WasmRuntime.read(name, mainClass, wasi);

		File file = new File(name);
		if (file.getPath().equals(kernelPath))
			return kernelSource;

		if (environment != null && file.getName().equals(name))
		{
			File resource = new File(environment, name);
			if (resource.isFile())
				file = resource;
		}

		try
		{
			return Files.readAllBytes(file.toPath());
		}
		catch (IOException e)
		{
			return null;
		}
	}

	static String decodeUTF8(byte[] data)
	{
		try
		{
			return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(data)).toString();
		}
		catch (CharacterCodingException e)
		{
			throw new IllegalArgumentException("Invalid UTF-8");
		}
	}

	public boolean isDir(String name)
	{
		return new File(name).isDirectory();
	}

	public StringList listDir(String name, boolean recurse)
	{
		return list(new File(name), recurse, null);
	}

	private StringList list(File directory, boolean recurse, StringList head)
	{
		File[] entries = directory.listFiles();
		if (entries == null)
		{
			failed = true;
			return head;
		}

		for (File file : entries)
		{
			if (file.getName().startsWith("."))
				continue;

			if (file.isDirectory())
			{
				if (recurse)
					head = list(file, true, head);
			}
			else
			{
				StringList next = new StringList(file.getPath());
				next.next = head;
				head = next;
			}
		}

		return head;
	}

	public BinWriter getNewBinWriter()
	{
		return new HostWriter(this);
	}

	public TextPrinter getNewFilePrinter(String name)
	{
		if (output != null && name != null && name.equals("syminfo.txt"))
			name = new File(output, name).getPath();

		return new HostPrinter(this, name);
	}

	public long getTimeInfo()
	{
		return System.currentTimeMillis() * 1000000L;
	}
}
