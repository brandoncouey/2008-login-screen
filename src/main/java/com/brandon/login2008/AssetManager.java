package com.brandon.login2008;

import java.awt.image.BufferedImage;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.imageio.ImageIO;
import net.runelite.client.util.Filepath;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Downloads the login art and interface sprites on first use into the plugin's data directory. */
final class AssetManager
{
	private static final Logger log = LoggerFactory.getLogger(AssetManager.class);

	static final String ASSETS_URL = "https://github.com/brandoncouey/2008-login-screen/releases/download/assets-v1/2008-login-assets-v1.zip";
	/** SHA-256 of the release zip; a download that does not match is discarded. */
	static final String ASSETS_SHA256 = "7d3d0e4ba09fd693aff7846706fa5b17d40acdf96d027e773a64e4bf3e616084";
	/** Written after every file is extracted, so a half-finished install is never treated as ready. */
	private static final String COMPLETE_MARKER = ".complete";

	private static volatile Filepath assetsDir;

	static void init(Filepath pluginDir)
	{
		assetsDir = pluginDir.join("assets-v1");
	}

	static boolean isReady()
	{
		Filepath dir = assetsDir;
		return dir != null && dir.join(COMPLETE_MARKER).isFile();
	}

	/** Reads one downloaded image (path relative to the asset folder), or null when it is missing. */
	static BufferedImage image(String relative)
	{
		Filepath dir = assetsDir;
		if (dir == null)
		{
			return null;
		}
		Filepath f = dir.join(relative);
		if (!f.isFile())
		{
			return null;
		}
		try (InputStream in = new BufferedInputStream(f.openInputStream()))
		{
			return ImageIO.read(in);
		}
		catch (IOException e)
		{
			log.warn("Could not read {}", relative, e);
			return null;
		}
	}

	/** Downloads and extracts the assets if they are not already present. Blocking: call off the UI and client threads. */
	static synchronized void ensureAssets(OkHttpClient http) throws IOException
	{
		if (isReady())
		{
			return;
		}
		Filepath dir = assetsDir;
		dir.createDirectories();
		Filepath tmp = dir.getParent().join("assets-download.zip.tmp");
		log.info("Downloading assets from {}", ASSETS_URL);
		Request request = new Request.Builder().url(ASSETS_URL).build();
		try (Response response = http.newCall(request).execute())
		{
			if (!response.isSuccessful())
			{
				throw new IOException("HTTP " + response.code());
			}
			ResponseBody body = response.body();
			if (body == null)
			{
				throw new IOException("Empty response");
			}
			MessageDigest sha256 = sha256();
			try (InputStream in = new DigestInputStream(body.byteStream(), sha256); OutputStream out = tmp.openOutputStream())
			{
				byte[] buf = new byte[65536];
				int n;
				while ((n = in.read(buf)) != -1)
				{
					out.write(buf, 0, n);
				}
			}
			String actual = hex(sha256.digest());
			if (!ASSETS_SHA256.equals(actual))
			{
				tmp.deleteIfExists();
				throw new IOException("Asset download checksum mismatch: " + actual);
			}
		}
		try (ZipInputStream zin = new ZipInputStream(new BufferedInputStream(tmp.openInputStream())))
		{
			ZipEntry entry;
			while ((entry = zin.getNextEntry()) != null)
			{
				if (entry.isDirectory())
				{
					continue;
				}
				// Filepath.join() enforces path containment
				Filepath target = dir.join(entry.getName());
				target.getParent().createDirectories();
				try (OutputStream out = target.openOutputStream())
				{
					byte[] buf = new byte[8192];
					int n;
					while ((n = zin.read(buf)) != -1)
					{
						out.write(buf, 0, n);
					}
				}
			}
		}
		tmp.deleteIfExists();
		dir.join(COMPLETE_MARKER).write(ASSETS_SHA256);
		log.info("Assets installed to {}", dir);
	}

	private static MessageDigest sha256() throws IOException
	{
		try
		{
			return MessageDigest.getInstance("SHA-256");
		}
		catch (NoSuchAlgorithmException e)
		{
			throw new IOException(e);
		}
	}

	static String hex(byte[] bytes)
	{
		StringBuilder sb = new StringBuilder(bytes.length * 2);
		for (byte b : bytes)
		{
			sb.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
		}
		return sb.toString();
	}
}
