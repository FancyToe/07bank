package com.bankmaxxing;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;

@ConfigGroup(BankMaxxingBridgeConfig.GROUP)
public interface BankMaxxingBridgeConfig extends Config
{
	String GROUP = "bankmaxxingbridge";
	String DEFAULT_STUDIO_URL = "https://bankmaxxing-api-900045045030.us-east1.run.app";

	@ConfigItem(
		keyName = "pairCode",
		name = "Pair Code",
		description = "6-character pair code from 07bank (e.g. HLB-HMA)",
		position = 1
	)
	default String pairCode()
	{
		return "";
	}

	@ConfigItem(
		keyName = "replaceExistingTabs",
		name = "Replace Existing Tabs on Apply",
		description = "If enabled, deletes your existing tag tabs before applying pulled layouts (an automatic backup is always saved first).",
		position = 2
	)
	default boolean replaceExistingTabs()
	{
		return false;
	}

	@ConfigItem(
		keyName = "studioUrl",
		name = "07bank URL",
		description = "Address of the 07bank website.",
		position = 3
	)
	default String studioUrl()
	{
		return DEFAULT_STUDIO_URL;
	}
}
