package com.bankmaxxing;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;

@ConfigGroup(BankMaxxingBridgeConfig.GROUP)
public interface BankMaxxingBridgeConfig extends Config
{
	String GROUP = "bankmaxxingbridge";
	String DEFAULT_STUDIO_URL = "https://07bank.app";

	@ConfigItem(
		keyName = "pairCode",
		name = "Connection code",
		description = "Connects this client to 07bank. Made by the first sync.",
		hidden = true
	)
	default String pairCode()
	{
		return "";
	}

	@ConfigItem(
		keyName = "studioUrl",
		name = "07bank URL",
		description = "Address of the 07bank website.",
		position = 1
	)
	default String studioUrl()
	{
		return DEFAULT_STUDIO_URL;
	}
}
