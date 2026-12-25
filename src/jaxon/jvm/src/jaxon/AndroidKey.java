package jaxon;

import java.io.*;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.*;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.spec.*;

/**
 * @author Konloch
 * @date 12/21/2026
 */
class AndroidKey implements Closeable
{
	private PrivateKey key;
	byte[] certificate;

	byte[] create() throws IOException
	{
		try
		{
			KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
			generator.initialize(3072);
			KeyPair pair = generator.generateKeyPair();
			key = pair.getPrivate();
			return pair.getPublic().getEncoded();
		}
		catch (GeneralSecurityException e)
		{
			throw new IOException("Could not generate Android release key", e);
		}
	}

	void save(File file, String password, byte[] encoded) throws IOException
	{
		char[] secret = password.toCharArray();

		try
		{
			java.security.cert.CertificateFactory factory = java.security.cert.CertificateFactory.getInstance("X.509");
			java.security.cert.Certificate cert = factory.generateCertificate(new ByteArrayInputStream(encoded));
			KeyStore store = KeyStore.getInstance("PKCS12");
			store.load(null, secret);
			store.setKeyEntry("release", key, secret, new java.security.cert.Certificate[]{cert});

			if (File.separatorChar == '/')
				Files.createFile(file.toPath(), PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
			else
				Files.createFile(file.toPath());

			FileOutputStream out = new FileOutputStream(file);

			try
			{
				store.store(out, secret);
			}
			finally
			{
				out.close();
			}
		}
		catch (GeneralSecurityException e)
		{
			throw new IOException("Could not create Android keystore", e);
		}
		finally
		{
			java.util.Arrays.fill(secret, '\0');
		}
	}

	byte[] open(AndroidSigning signing) throws IOException
	{
		File file = signing.file();
		String password = signing.password(signing.storePassword);
		String secret = signing.keyPassword == null ? password : signing.password(signing.keyPassword);

		try
		{
			KeyStore store = KeyStore.getInstance("PKCS12");
			FileInputStream in = new FileInputStream(file);

			try
			{
				store.load(in, password.toCharArray());
			}
			finally
			{
				in.close();
			}

			Key entry = store.getKey(signing.alias, secret.toCharArray());
			if (!(entry instanceof RSAPrivateCrtKey))
				throw new IOException("Expected an RSA private key for Android alias " + signing.alias);

			RSAPrivateCrtKey rsa = (RSAPrivateCrtKey) entry;
			int bits = rsa.getModulus().bitLength();
			if (bits < 2048 || bits > 16384)
				throw new IOException("Unsupported Android RSA key size");

			java.security.cert.Certificate cert = store.getCertificate(signing.alias);
			KeyFactory factory = KeyFactory.getInstance("RSA");
			PublicKey expected = factory.generatePublic(new RSAPublicKeySpec(rsa.getModulus(), rsa.getPublicExponent()));
			if (cert == null || !cert.getPublicKey().equals(expected))
				throw new IOException("Android signing certificate does not match the private key");

			key = rsa;
			certificate = cert.getEncoded();
			return cert.getPublicKey().getEncoded();
		}
		catch (GeneralSecurityException e)
		{
			throw new IOException("Could not load the Android release key", e);
		}
	}

	byte[] open() throws IOException
	{
		Path directory = Paths.get(Host.home(), ".jaxon");
		Files.createDirectories(directory);
		Path file = directory.resolve("android-debug.pk8");

		try
		{
			KeyFactory factory = KeyFactory.getInstance("RSA");

			if (!Files.exists(file))
			{
				KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
				generator.initialize(2048);
				key = generator.generateKeyPair().getPrivate();

				if (File.separatorChar == '/')
					Files.createFile(file, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
				else
					Files.createFile(file);

				Files.write(file, key.getEncoded());
			}

			key = factory.generatePrivate(new PKCS8EncodedKeySpec(Files.readAllBytes(file)));
			RSAPrivateCrtKey rsa = (RSAPrivateCrtKey) key;
			return factory.generatePublic(new RSAPublicKeySpec(rsa.getModulus(), rsa.getPublicExponent())).getEncoded();
		}
		catch (GeneralSecurityException e)
		{
			throw new IOException("Could not load the Android debug key", e);
		}
	}

	byte[] sign(byte[] data) throws IOException
	{
		try
		{
			Signature signature = Signature.getInstance("SHA256withRSA");
			signature.initSign(key);
			signature.update(data);
			return signature.sign();
		}
		catch (GeneralSecurityException e)
		{
			throw new IOException("Could not sign Android application", e);
		}
	}

	@Override
	public void close()
	{
		key = null;
	}
}
