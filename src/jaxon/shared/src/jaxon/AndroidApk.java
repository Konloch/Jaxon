package jaxon;

import jaxon.project.AndroidElf;
import jaxon.project.Sha256;
import sjc.backend.ImageReferences;
import sjc.compbase.Mthd;
import sjc.compbase.StringList;
import sjc.compbase.Unit;
import sjc.memory.ImageContainer;
import sjc.osio.OsIO;
import sjc.osio.TextPrinter;
import sjc.output.OutputFormat;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/**
 * @author Konloch
 * @date 12/21/2026
 */
class AndroidApk extends OutputFormat
{
	private static final int CHUNK = 1048576, RSA_SHA256 = 0x0103;
	private static final String MANIFEST = "AndroidManifest.xml", LIBRARY = "lib/arm64-v8a/libjaxon.so";

	static int compile(String[] options, HostIO host, File binary, boolean symbols) throws IOException
	{
		DesktopContext compiler = new DesktopContext(host);
		compiler.imgOut = new AndroidApk();
		int status = compiler.compile(options, "android-arm64");
		if (status != 0)
			return status;

		if (host.analysis != null)
			host.analysis.measure(compiler, host);

		byte[] library = AndroidElf.library(compiler.bootMem, compiler.codeImageOffset, (ImageReferences) compiler.arch);
		write(binary, library, host, usesInternet(compiler));

		if (symbols)
			compiler.writeSymInfo();

		return host.failed ? 1 : 0;
	}

	@Override
	public boolean setParameter(String value, TextPrinter out)
	{
		return false;
	}

	@Override
	public boolean checkParameter(OsIO io, TextPrinter out)
	{
		return true;
	}

	@Override
	public boolean writeOutput(ImageContainer image, ImageContainer compressed, int length)
	{
		return compressed == null;
	}

	static String packageName(String name, String value) throws IOException
	{
		if (value == null)
		{
			name = Jaxon.lower(name);

			StringBuilder id = new StringBuilder("com.konloch.jaxon.");
			for (int i = 0; i < name.length(); i++)
			{
				char c = name.charAt(i);
				boolean letter = c >= 'a' && c <= 'z';

				if (i == 0 && !letter)
					id.append('a');

				id.append(letter || c >= '0' && c <= '9' ? c : '_');
			}

			value = id.toString();
		}

		boolean start = true;
		for (int i = 0; i < value.length(); i++)
		{
			char c = value.charAt(i);
			boolean letter = c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z';

			if (!letter && (start || c != '.' && c != '_' && (c < '0' || c > '9')))
				throw new IOException("Invalid Android package " + value);

			start = c == '.';
		}

		if (start || value.indexOf('.') < 0 || value.length() > 255)
			throw new IOException("Invalid Android package " + value);

		return value;
	}

	private static boolean usesInternet(DesktopContext compiler)
	{
		Unit handle = compiler.root.searchUnit(StringList.buildStringList("java.platform.HttpRequestHandle"));

		if (handle == null)
			return false;

		for (Mthd method = handle.mthds; method != null; method = method.nextMthd)
			if (method.reached && method.name.equals("start"))
				return true;

		return false;
	}

	private static void write(File dest, byte[] library, HostIO host, boolean internet) throws IOException
	{
		byte[] manifest = AndroidManifest.create(host.applicationName, host.packageName, host.projectVersion, host.versionCode, internet);
		ByteBuffer files = buffer(manifest.length + library.length + 16640);
		ByteBuffer directory = buffer(92 + MANIFEST.length() + LIBRARY.length());
		ZipEntry.write(files, directory, MANIFEST, manifest, 4, 0);
		ZipEntry.write(files, directory, LIBRARY, library, 16384, 0);

		//The v2 digest sees the directory at the start of the signing block.
		ByteBuffer end = buffer(22);
		end.putInt(0x06054B50).putInt(0).putInt(0x00020002);
		end.putInt(directory.position()).putInt(files.position()).putShort((short) 0);

		Sha256 hash = new Sha256();
		int count = (files.position() + CHUNK - 1) / CHUNK + 2;
		hash.update(buffer(5).put((byte) 0x5A).putInt(count).array(), 0, 5);
		digest(hash, files);
		digest(hash, directory);
		digest(hash, end);

		byte[] block = signature(host.signing, hash.digest());
		end.putInt(16, files.position() + block.length);

		FileOutputStream out = new FileOutputStream(dest);

		try
		{
			out.write(files.array(), 0, files.position());
			out.write(block);
			out.write(directory.array());
			out.write(end.array());
		}
		finally
		{
			out.close();
		}
	}

	private static ByteBuffer buffer(int size)
	{
		return ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
	}

	private static void digest(Sha256 hash, ByteBuffer section)
	{
		Sha256 chunk = new Sha256();
		for (int offset = 0; offset < section.position(); offset += CHUNK)
		{
			int length = Math.min(CHUNK, section.position() - offset);
			chunk.update(buffer(5).put((byte) 0xA5).putInt(length).array(), 0, 5);
			chunk.update(section.array(), offset, length);
			hash.update(chunk.digest(), 0, 32);
		}
	}

	private static byte[] signature(AndroidSigning signing, byte[] digest) throws IOException
	{
		AndroidSigner signer = new AndroidSigner(signing);

		try
		{
			return signature(signer, digest);
		}
		finally
		{
			signer.close();
		}
	}

	private static byte[] signature(AndroidSigner signer, byte[] digest) throws IOException
	{
		byte[] certificate = signer.certificate, key = signer.publicKey;
		ByteBuffer data = buffer(60 + certificate.length);
		record(data, digest);
		data.putInt(certificate.length + 4).putInt(certificate.length).put(certificate);
		data.putInt(0);

		byte[] signature = signer.sign(data.array());
		int length = 24 + data.position() + signature.length + key.length;
		ByteBuffer block = buffer(length + 52);
		block.putLong(length + 44).putLong(length + 12).putInt(0x7109871A);
		block.putInt(length + 4).putInt(length);
		block.putInt(data.position()).put(data.array());
		record(block, signature);
		block.putInt(key.length).put(key);
		block.putLong(length + 44).put("APK Sig Block 42".getBytes(StandardCharsets.UTF_8));
		return block.array();
	}

	private static void record(ByteBuffer out, byte[] bytes)
	{
		out.putInt(bytes.length + 12).putInt(bytes.length + 8).putInt(RSA_SHA256);
		out.putInt(bytes.length).put(bytes);
	}
}
