package jaxon.project;

import java.io.*;
import jaxon.DesktopContext;
import jaxon.HostIO;
import jaxon.IosIpa;
import sjc.backend.ImageReferences;
import sjc.compbase.Context;
import sjc.memory.ImageContainer;
import sjc.osio.OsIO;
import sjc.osio.TextPrinter;
import sjc.output.OutputFormat;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public class NativeMac extends OutputFormat
{
	public static int compile(String[] roots, String profile, HostIO host, boolean symbols) throws IOException
	{
		boolean ios = profile.equals("ios-arm64");
		boolean arm = profile.endsWith("-arm64");
		Context compiler = new DesktopContext(host);
		String[] args = new String[roots.length + (arm ? 13 : 11)];
		int n = 0;

		if (arm)
		{
			args[n++] = "-t";
			args[n++] = "arm64";
		}
		else
			compiler.arch = new MacAMD64();

		args[n++] = "-T";
		args[n++] = arm ? "macho" : "nsop";
		args[n++] = "-l";
		args[n++] = "-s";
		args[n++] = host.imageSize == null ? "16m" : host.imageSize;
		args[n++] = "-a";
		args[n++] = String.valueOf(MacMachO.IMAGE);
		args[n++] = "-Z";
		args[n++] = "4";
		args[n++] = "-K";
		args[n++] = String.valueOf(MacMachO.PAGE - 1);

		for (String root : roots)
			args[n++] = root;

		compiler.imgOut = new NativeMac();
		int status = compiler.compile(args, ios ? profile : arm ? "macos-arm64" : "macos-amd64");
		if (status != 0)
			return status;

		if (host.analysis != null)
			host.analysis.measure(compiler, host);

		ImageReferences layout = arm ? (ImageReferences) compiler.arch : null;
		byte[] image = MacMachO.executable(compiler.bootMem, compiler.codeImageOffset, layout, ios);

		if (ios)
			IosIpa.write(host, image);
		else
		{
			FileOutputStream out = new FileOutputStream(new File(host.output, "build"));

			try
			{
				out.write(image, 0, image.length);
			}
			finally
			{
				out.close();
			}
		}

		if(symbols)
			compiler.writeSymInfo();

		return host.failed ? 1 : 0;
	}

	public boolean setParameter(String value, TextPrinter out)
	{
		return false;
	}

	public boolean checkParameter(OsIO io, TextPrinter out)
	{
		return true;
	}

	public boolean writeOutput(ImageContainer image, ImageContainer compressed, int length)
	{
		return compressed == null;
	}
}
