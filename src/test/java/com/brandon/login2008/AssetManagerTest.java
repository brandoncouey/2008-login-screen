package com.brandon.login2008;

import static org.junit.Assert.assertEquals;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.junit.Test;

public class AssetManagerTest
{
	@Test
	public void hexMatchesStandardSha256Encoding() throws Exception
	{
		byte[] digest = MessageDigest.getInstance("SHA-256").digest("abc".getBytes(StandardCharsets.US_ASCII));
		assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", AssetManager.hex(digest));
	}

	@Test
	public void pinnedChecksumIsLowercaseSha256()
	{
		assertEquals(64, AssetManager.ASSETS_SHA256.length());
		assertEquals(AssetManager.ASSETS_SHA256.toLowerCase(), AssetManager.ASSETS_SHA256);
	}
}
