package jaxon;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.platform.Platform;
import jaxon.project.Sha256;

/**
 * @author Konloch
 * @date 12/21/2026
 */
class AndroidKey implements Closeable
{
	private static final byte[] RSA = {48, 13, 6, 9, 42, -122, 72, -122, -9, 13, 1, 1, 1, 5, 0};
	private static final byte[] EXPONENT = {2, 3, 1, 0, 1};
	private final boolean windows = Host.separator().equals("\\");
	private NativeLibrary library;
	private long handle;
	private int keySpec = 2, size = 256;
	private byte[] temporary;
	byte[] certificate;

	private void crypto() throws IOException
	{
		if (Host.macOS())
			library = NativeLibrary.load("/usr/lib/libcrypto.dylib");
		else
		{
			try
			{
				library = NativeLibrary.load("libcrypto.so.3");
			}
			catch (IOException e)
			{
				library = NativeLibrary.load("libcrypto.so.1.1");
			}
		}
	}

	byte[] create() throws IOException
	{
		size = 384;

		if (windows)
		{
			library = NativeLibrary.load("advapi32.dll");
			long[] provider = new long[1];
			byte[] name = "release\0".getBytes(StandardCharsets.UTF_8);
			if ((int) library.function("CryptAcquireContextA").call(MAGIC.addr(provider[0]), MAGIC.addr(name[0]), 0, 24, 8) == 0)
				throw new IOException("Could not create a new Windows key container named release");

			handle = provider[0];
			temporary = name;
			return windowsPublicKey(true, 1);
		}

		crypto();
		generate();
		return encode("i2d_RSA_PUBKEY", handle);
	}

	void save(File file, String password, byte[] encoded) throws IOException
	{
		byte[] data = windows ? windowsStore(password, encoded) : unixStore(password, encoded);

		if (windows ? !file.createNewFile() : !Platform.permissions().create(file, 0600))
			throw new IOException("Could not create " + file.getPath());

		FileOutputStream out = new FileOutputStream(file);

		try
		{
			out.write(data);
		}
		finally
		{
			out.close();
		}
	}

	byte[] open(AndroidSigning signing) throws IOException
	{
		File file = signing.file();
		String password = signing.password(signing.storePassword);

		if (signing.keyPassword != null && !signing.password(signing.keyPassword).equals(password))
			throw new IOException("Native PKCS12 signing requires matching key and store passwords");

		byte[] encoded = Files.readAllBytes(file.toPath());

		if (windows)
			return windowsRelease(encoded, password, signing.alias);

		crypto();
		long[] key = new long[1], cert = new long[1];
		long address = MAGIC.addr(encoded[0]);
		long store = library.function("d2i_PKCS12").call(0, MAGIC.addr(address), encoded.length);
		if (store == 0)
			throw new IOException("Invalid Android PKCS12 keystore");

		try
		{
			byte[] secret = (password + "\0").getBytes(StandardCharsets.UTF_8);
			if ((int) library.function("PKCS12_parse").call(store, MAGIC.addr(secret[0]), MAGIC.addr(key[0]), MAGIC.addr(cert[0]), 0) != 1 ||
					key[0] == 0 || cert[0] == 0)
				throw new IOException("Could not load the Android release key from the keystore");

			int[] length = new int[1];
			long name = library.function("X509_alias_get0").call(cert[0], MAGIC.addr(length[0]));
			// Windows includes the terminating zero in the certificate's friendly name.
			if (name != 0 && length[0] > 0 && NativeMemory.readByte(name + length[0] - 1) == 0)
				length[0]--;

			byte[] expected = signing.alias.getBytes(StandardCharsets.UTF_8);
			if (name == 0 || length[0] != expected.length)
				throw new IOException("Unknown Android signing alias " + signing.alias);

			for (int i = 0; i < expected.length; i++)
				if (NativeMemory.readByte(name + i) != expected[i])
					throw new IOException("Unknown Android signing alias " + signing.alias);

			handle = library.function("EVP_PKEY_get1_RSA").call(key[0]);
			if (handle == 0)
				throw new IOException("Expected an RSA private key for Android signing");

			size = (int) library.function("RSA_size").call(handle);
			certificate = encode("i2d_X509", cert[0]);
			return encode("i2d_RSA_PUBKEY", handle);
		}
		finally
		{
			library.function("X509_free").call(cert[0]);
			library.function("EVP_PKEY_free").call(key[0]);
			library.function("PKCS12_free").call(store);
		}
	}

	byte[] open() throws IOException
	{
		if (windows)
			return windowsKey();

		crypto();
		File directory = new File(Host.home(), ".jaxon");
		if (!directory.isDirectory() && !directory.mkdirs())
			throw new IOException("Could not create " + directory.getPath());

		File file = new File(directory, "android-debug.rsa");
		Host.checkPath(file);

		if (file.exists())
		{
			if (file.length() <= 0 || file.length() > 4096)
				throw new IOException("Invalid Android debug key size");

			byte[] encoded = Files.readAllBytes(file.toPath());
			long address = MAGIC.addr(encoded[0]);
			handle = library.function("d2i_RSAPrivateKey").call(0, MAGIC.addr(address), encoded.length);

			if (handle == 0 || (int) library.function("RSA_size").call(handle) != 256)
				throw new IOException("Invalid Android debug key");
		}
		else
		{
			generate();
			byte[] encoded = encode("i2d_RSAPrivateKey", handle);

			if (!Platform.permissions().create(file, 0600))
				throw new IOException("Could not create " + file.getPath());

			FileOutputStream out = new FileOutputStream(file);

			try
			{
				out.write(encoded);
			}
			finally
			{
				out.close();
			}
		}

		return encode("i2d_RSA_PUBKEY", handle);
	}

	private void generate() throws IOException
	{
		handle = library.function("RSA_new").call();
		if (handle == 0)
			throw new IOException("Could not allocate Android key");

		long exponent = library.function("BN_new").call();

		try
		{
			if (exponent == 0 || (int) library.function("BN_set_word").call(exponent, 65537) != 1 ||
					(int) library.function("RSA_generate_key_ex").call(handle, size * 8, exponent, 0) != 1)
				throw new IOException("Could not generate Android key");
		}
		finally
		{
			library.function("BN_free").call(exponent);
		}
	}

	private byte[] encode(String name, long object) throws IOException
	{
		NativeFunction encode = library.function(name);
		int length = (int) encode.call(object, 0);
		if (length <= 0 || length > 65536)
			throw new IOException("Invalid Android key length");

		byte[] data = new byte[length];
		long address = MAGIC.addr(data[0]);

		if ((int) encode.call(object, MAGIC.addr(address)) != length)
			throw new IOException("Could not encode Android key");

		return data;
	}

	private byte[] unixStore(String password, byte[] encoded) throws IOException
	{
		long address = MAGIC.addr(encoded[0]);
		long cert = library.function("d2i_X509").call(0, MAGIC.addr(address), encoded.length);
		if (cert == 0)
			throw new IOException("Could not read Android certificate");

		try
		{
			long key = library.function("EVP_PKEY_new").call();

			try
			{
				if (key == 0 || (int) library.function("EVP_PKEY_set1_RSA").call(key, handle) != 1)
					throw new IOException("Could not prepare Android release key");

				return pack(key, cert, password);
			}
			finally
			{
				library.function("EVP_PKEY_free").call(key);
			}
		}
		finally
		{
			library.function("X509_free").call(cert);
		}
	}

	private byte[] pack(long key, long cert, String password) throws IOException
	{
		byte[] secret = (password + "\0").getBytes(StandardCharsets.UTF_8);
		long pass = MAGIC.addr(secret[0]);
		long[] bags = new long[1], safes = new long[1];

		try
		{
			// The key bag uses PBES2 with AES-256-CBC. Both bags share the same local key ID.
			long certBag = library.function("PKCS12_add_cert").call(MAGIC.addr(bags[0]), cert);
			long keyBag = library.function("PKCS12_add_key").call(MAGIC.addr(bags[0]), key, 0, 100000, 427, pass);
			byte[] alias = "release\0".getBytes(StandardCharsets.UTF_8);
			NativeFunction name = library.function("PKCS12_add_friendlyname_asc");
			NativeFunction id = library.function("PKCS12_add_localkeyid");
			if (certBag == 0 || keyBag == 0 || (int) name.call(certBag, MAGIC.addr(alias[0]), 7) != 1 ||
					(int) name.call(keyBag, MAGIC.addr(alias[0]), 7) != 1 || (int) id.call(certBag, MAGIC.addr(alias[0]), 7) != 1 ||
					(int) id.call(keyBag, MAGIC.addr(alias[0]), 7) != 1)
				throw new IOException("Could not create Android PKCS12 key bags");

			if ((int) library.function("PKCS12_add_safe").call(MAGIC.addr(safes[0]), bags[0], -1, 0, 0) != 1)
				throw new IOException("Could not package Android signing key");

			long store = library.function("PKCS12_add_safes").call(safes[0], 0);
			if (store == 0)
				throw new IOException("Could not create Android keystore");

			try
			{
				mac(store, pass);
				return encode("i2d_PKCS12", store);
			}
			finally
			{
				library.function("PKCS12_free").call(store);
			}
		}
		finally
		{
			for (int i = 0; i < secret.length; i++)
				secret[i] = 0;

			freeStack(safes[0], "PKCS7_free");
			freeStack(bags[0], "PKCS12_SAFEBAG_free");
		}
	}

	private void mac(long store, long pass) throws IOException
	{
		long digest = library.function("EVP_sha256").call();
		if (digest == 0 || (int) library.function("PKCS12_setup_mac").call(store, 100000, 0, 16, digest) != 1)
			throw new IOException("Could not set Android keystore MAC parameters");

		long[] mac = new long[1];
		library.function("PKCS12_get0_mac").call(MAGIC.addr(mac[0]), 0, 0, 0, store);

		byte[] data = new byte[64];
		int[] length = new int[1];
		if (mac[0] == 0 || (int) library.function("PKCS12_gen_mac").call(store, pass, -1, MAGIC.addr(data[0]), MAGIC.addr(length[0])) != 1 ||
				(int) library.function("ASN1_OCTET_STRING_set").call(mac[0], MAGIC.addr(data[0]), length[0]) != 1)
			throw new IOException("Could not authenticate Android keystore");
	}

	private void freeStack(long stack, String function) throws IOException
	{
		if (stack == 0)
			return;

		NativeFunction pop = library.function("OPENSSL_sk_pop"), free = library.function(function);
		long item;
		while ((item = pop.call(stack)) != 0)
			free.call(item);

		library.function("OPENSSL_sk_free").call(stack);
	}

	private static long pointer(long address)
	{
		long value = NativeMemory.readInt(address) & 0xFFFFFFFFL;
		if (MAGIC.ptrSize == 8)
			value |= (long) NativeMemory.readInt(address + 4) << 32;

		return value;
	}

	private byte[] windowsStore(String password, byte[] encoded) throws IOException
	{
		NativeLibrary crypt = NativeLibrary.load("crypt32.dll");

		try
		{
			long[] cert = new long[1];
			long store = crypt.function("CertOpenStore").call(2, 0, 0, 0, 0);
			if (store == 0)
				throw new IOException("Could not create Android certificate store");

			try
			{
				check(crypt.function("CertAddEncodedCertificateToStore").call(store, 1, MAGIC.addr(encoded[0]), encoded.length, 1, MAGIC.addr(cert[0])));
				NativeFunction property = crypt.function("CertSetCertificateContextProperty");
				char[] alias = "release\0".value;
				long[] name = blob(MAGIC.addr(alias[0]), alias.length * 2);
				check(property.call(cert[0], 11, 0, MAGIC.addr(name[0])));

				// The PKCS12 exporter uses the provider's container name as the private key alias.
				long[] context = blob(handle, 3 * MAGIC.ptrSize);
				if (MAGIC.ptrSize == 8)
					context[2] = keySpec;
				else
					context[1] = keySpec;

				check(property.call(cert[0], 5, 1, MAGIC.addr(context[0])));
				return exportStore(crypt, store, password);
			}
			finally
			{
				if (cert[0] != 0)
					crypt.function("CertFreeCertificateContext").call(cert[0]);

				crypt.function("CertCloseStore").call(store, 0);
			}
		}
		finally
		{
			crypt.close();
		}
	}

	private static long[] blob(long address, int length)
	{
		long[] data = new long[3];
		data[0] = length;

		if (MAGIC.ptrSize == 4)
			data[0] |= address << 32;
		else
			data[1] = address;

		return data;
	}

	private static byte[] exportStore(NativeLibrary crypt, long store, String password) throws IOException
	{
		char[] secret = (password + "\0").value;
		char[] algorithm = "AES256-SHA256\0".value;
		long[] params = new long[2], output = new long[2];
		params[0] = 8 + MAGIC.ptrSize;
		params[1] = MAGIC.addr(algorithm[0]);
		NativeFunction export = crypt.function("PFXExportCertStoreEx");

		try
		{
			check(export.call(store, MAGIC.addr(output[0]), MAGIC.addr(secret[0]), MAGIC.addr(params[0]), 0x87));
			byte[] result = new byte[(int) output[0]];
			output = blob(MAGIC.addr(result[0]), result.length);
			check(export.call(store, MAGIC.addr(output[0]), MAGIC.addr(secret[0]), MAGIC.addr(params[0]), 0x87));
			return result;
		}
		finally
		{
			for (int i = 0; i < secret.length; i++)
				secret[i] = 0;
		}
	}

	private byte[] windowsRelease(byte[] encoded, String password, String alias) throws IOException
	{
		library = NativeLibrary.load("advapi32.dll");
		NativeLibrary crypt = NativeLibrary.load("crypt32.dll");

		try
		{
			long[] blob = blob(MAGIC.addr(encoded[0]), encoded.length);
			char[] secret = (password + "\0").value;
			long cert = 0;

			// PKCS12_NO_PERSIST_KEY keeps the imported key out of the user's key store.
			long store = crypt.function("PFXImportCertStore").call(MAGIC.addr(blob[0]), MAGIC.addr(secret[0]), 0x8001);
			if (store == 0)
				throw new IOException("Could not open the Android PKCS12 keystore");

			try
			{
				char[] name = new char[alias.length() + 1];
				int[] length = new int[1];
				NativeFunction property = crypt.function("CertGetCertificateContextProperty");
				while ((cert = crypt.function("CertEnumCertificatesInStore").call(store, cert)) != 0)
				{
					length[0] = name.length * 2;
					if ((int) property.call(cert, 11, MAGIC.addr(name[0]), MAGIC.addr(length[0])) == 0 ||
							length[0] != name.length * 2 || !alias.equals(new String(name, 0, alias.length())))
						continue;

					return windowsCertificate(crypt, cert);
				}

				throw new IOException("Unknown Android signing alias " + alias);
			}
			finally
			{
				if (cert != 0)
					crypt.function("CertFreeCertificateContext").call(cert);

				crypt.function("CertCloseStore").call(store, 0);
			}
		}
		finally
		{
			crypt.close();
		}
	}

	private byte[] windowsCertificate(NativeLibrary crypt, long cert) throws IOException
	{
		long[] context = new long[3], key = new long[1];
		int[] length = new int[1], bits = new int[1];
		length[0] = 24;
		long address = MAGIC.addr(context[0]);
		if ((int) crypt.function("CertGetCertificateContextProperty").call(cert, 5, address, MAGIC.addr(length[0])) == 0)
			throw new IOException("Cannot acquire Android signing key");

		long provider = pointer(address + MAGIC.ptrSize);
		keySpec = NativeMemory.readInt(address + 2 * MAGIC.ptrSize);

		if (keySpec != 1 && keySpec != 2)
			throw new IOException("Expected an RSA key for Android signing");

		check(library.function("CryptGetUserKey").call(provider, keySpec, MAGIC.addr(key[0])));

		try
		{
			length[0] = 4;
			check(library.function("CryptGetKeyParam").call(key[0], 9, MAGIC.addr(bits[0]), MAGIC.addr(length[0]), 0));
			size = bits[0] / 8;
			importKey(key[0]);
		}
		finally
		{
			library.function("CryptDestroyKey").call(key[0]);
		}

		// CERT_CONTEXT contains the original DER certificate and a pointer to CERT_INFO.
		long data = pointer(cert + MAGIC.ptrSize);
		int count = NativeMemory.readInt(cert + 2 * MAGIC.ptrSize);
		certificate = new byte[count];
		for (int i = 0; i < count; i++)
			certificate[i] = NativeMemory.readByte(data + i);

		long info = pointer(cert + 3 * MAGIC.ptrSize);
		long publicKey = info + (MAGIC.ptrSize == 8 ? 96 : 56);
		NativeFunction encode = crypt.function("CryptEncodeObject");
		check(encode.call(1, 8, publicKey, 0, MAGIC.addr(length[0])));

		byte[] result = new byte[length[0]];
		check(encode.call(1, 8, publicKey, MAGIC.addr(result[0]), MAGIC.addr(length[0])));
		return result;
	}

	// PKCS12 may select PROV_RSA_FULL. Use an ephemeral PROV_RSA_AES provider for SHA-256.
	private void importKey(long key) throws IOException
	{
		NativeFunction export = library.function("CryptExportKey");
		int[] length = new int[1];
		check(export.call(key, 0, 7, 0, 0, MAGIC.addr(length[0])));

		byte[] blob = new byte[length[0]];

		try
		{
			check(export.call(key, 0, 7, 0, MAGIC.addr(blob[0]), MAGIC.addr(length[0])));

			long[] provider = new long[1], imported = new long[1];
			check(library.function("CryptAcquireContextA").call(MAGIC.addr(provider[0]), 0, 0, 24, 0xF0000000));
			handle = provider[0];
			check(library.function("CryptImportKey").call(handle, MAGIC.addr(blob[0]), blob.length, 0, 0, MAGIC.addr(imported[0])));
			library.function("CryptDestroyKey").call(imported[0]);
		}
		finally
		{
			for (int i = 0; i < blob.length; i++)
				blob[i] = 0;
		}
	}

	// The Windows RSA provider persists the private key in the user's key container.
	private byte[] windowsKey() throws IOException
	{
		library = NativeLibrary.load("advapi32.dll");
		NativeFunction acquire = library.function("CryptAcquireContextA");
		byte[] name = "Jaxon Android Debug\0".getBytes(StandardCharsets.UTF_8);
		long[] provider = new long[1];
		boolean create = (int) acquire.call(MAGIC.addr(provider[0]), MAGIC.addr(name[0]), 0, 24, 0) == 0;

		if (create && (int) acquire.call(MAGIC.addr(provider[0]), MAGIC.addr(name[0]), 0, 24, 8) == 0)
			throw new IOException("Could not open Android debug key container");

		handle = provider[0];
		return windowsPublicKey(create, 0);
	}

	private byte[] windowsPublicKey(boolean create, int flags) throws IOException
	{
		long[] key = new long[1];

		if (create)
			check(library.function("CryptGenKey").call(handle, 2, size * 8 << 16 | flags, MAGIC.addr(key[0])));
		else
			check(library.function("CryptGetUserKey").call(handle, 2, MAGIC.addr(key[0])));

		try
		{
			byte[] blob = new byte[20 + size];
			int[] length = new int[1];
			length[0] = blob.length;
			check(library.function("CryptExportKey").call(key[0], 0, 6, 0, MAGIC.addr(blob[0]), MAGIC.addr(length[0])));

			if (length[0] != blob.length || MAGIC.rMem32(MAGIC.addr(blob[16])) != 65537)
				throw new IOException("Unsupported Android key");

			byte[] modulus = new byte[size + 1];
			for (int i = 1; i < modulus.length; i++)
				modulus[i] = blob[blob.length - i];

			ByteArrayOutputStream values = new ByteArrayOutputStream();
			values.write(AndroidSigner.field(2, modulus));
			values.write(EXPONENT);

			ByteArrayOutputStream info = new ByteArrayOutputStream();
			info.write(RSA);
			info.write(AndroidSigner.field(3, AndroidSigner.field(48, values.toByteArray())));
			return AndroidSigner.field(48, info.toByteArray());
		}
		finally
		{
			library.function("CryptDestroyKey").call(key[0]);
		}
	}

	private static void check(long result) throws IOException
	{
		if ((int) result == 0)
			throw new IOException("Windows Android signing failed");
	}

	byte[] sign(byte[] data) throws IOException
	{
		if (size < 256 || size > 2048)
			throw new IOException("Unsupported Android RSA key size");

		byte[] signature = new byte[size];
		int[] length = new int[1];
		length[0] = signature.length;

		if (windows)
		{
			long[] hash = new long[1];
			check(library.function("CryptCreateHash").call(handle, 0x800C, 0, 0, MAGIC.addr(hash[0])));

			try
			{
				check(library.function("CryptHashData").call(hash[0], MAGIC.addr(data[0]), data.length, 0));
				check(library.function("CryptSignHashA").call(hash[0], keySpec, 0, 0, MAGIC.addr(signature[0]), MAGIC.addr(length[0])));
			}
			finally
			{
				library.function("CryptDestroyHash").call(hash[0]);
			}

			for (int i = 0; i < signature.length / 2; i++)
			{
				int j = signature.length - i - 1;
				byte value = signature[i];
				signature[i] = signature[j];
				signature[j] = value;
			}
		}
		else
		{
			Sha256 sha = new Sha256();
			sha.update(data, 0, data.length);
			byte[] digest = sha.digest();

			if ((int) library.function("RSA_sign").call(672, MAGIC.addr(digest[0]), digest.length,
					MAGIC.addr(signature[0]), MAGIC.addr(length[0]), handle) != 1)
				throw new IOException("Could not sign Android application");
		}

		if (length[0] != signature.length)
			throw new IOException("Invalid Android signature length");

		return signature;
	}

	@Override
	public void close() throws IOException
	{
		if (library == null)
			return;

		try
		{
			if (handle != 0)
			{
				if (windows)
					library.function("CryptReleaseContext").call(handle, 0);
				else
					library.function("RSA_free").call(handle);

				handle = 0;

				if (temporary != null)
				{
					long[] provider = new long[1];
					check(library.function("CryptAcquireContextA").call(MAGIC.addr(provider[0]), MAGIC.addr(temporary[0]), 0, 24, 16));
				}
			}
		}
		finally
		{
			library.close();
		}
	}
}
