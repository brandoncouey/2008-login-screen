package com.brandon.login2008;

import java.awt.image.BufferedImage;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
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

	private static volatile Filepath assetsDir;

	static void init(Filepath pluginDir)
	{
		assetsDir = pluginDir.join("assets-v1");
	}

	static boolean isReady()
	{
		Filepath dir = assetsDir;
		return dir != null && dir.join("ui").join("scroll_cap.png").isFile() && dir.join("login_knight.jpg").isFile();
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
	static void ensureAssets(OkHttpClient http) throws IOException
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
			try (InputStream in = body.byteStream(); OutputStream out = tmp.openOutputStream())
			{
				byte[] buf = new byte[65536];
				int n;
				while ((n = in.read(buf)) != -1)
				{
					out.write(buf, 0, n);
				}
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
		log.info("Assets installed to {}", dir);
	}
}
