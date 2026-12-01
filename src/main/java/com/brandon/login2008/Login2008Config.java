package com.brandon.login2008;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;

@ConfigGroup("login2008")
public interface Login2008Config extends Config
{
	enum Background
	{
		KNIGHT("login_knight.jpg"),
		MAGE("login_mage.png");

		final String resource;

		Background(String resource)
		{
			this.resource = resource;
		}
	}

	@ConfigItem(keyName = "backgroundArt", name = "Login background", description = "Which login art to show", position = 1)
	default Background background()
	{
		return Background.KNIGHT;
	}

	@ConfigItem(keyName = "hideFire", name = "Hide login fire", description = "Stop the client drawing the rune fire over the background", position = 2)
	default boolean hideFire()
	{
		return true;
	}
}
