package com.banktagarchitect;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;

@ConfigGroup(BankTagArchitectConfig.GROUP)
public interface BankTagArchitectConfig extends Config
{
	String GROUP = "banktagarchitect";

	@ConfigSection(
		name = "LLM Provider",
		description = "Configure your preferred LLM provider (BYOK or local Ollama)",
		position = 0
	)
	String llmSection = "llmSection";

	@ConfigSection(
		name = "Layout Preferences",
		description = "Control how generated Bank Tag Layouts are formatted and applied",
		position = 1
	)
	String layoutSection = "layoutSection";

	@ConfigItem(
		keyName = "provider",
		name = "Provider",
		description = "Which LLM provider to use for generating your Bank Tag Layouts",
		section = llmSection,
		position = 0
	)
	default LlmProvider provider()
	{
		return LlmProvider.HOSTED;
	}

	@ConfigItem(
		keyName = "apiKey",
		name = "API Key",
		description = "Your personal API key (not required for local Ollama). Stored locally in RuneLite config.",
		secret = true,
		section = llmSection,
		position = 1
	)
	default String apiKey()
	{
		return "";
	}

	@ConfigItem(
		keyName = "modelOverride",
		name = "Model (optional)",
		description = "Leave blank to use the provider's recommended default model",
		section = llmSection,
		position = 2
	)
	default String modelOverride()
	{
		return "";
	}

	@ConfigItem(
		keyName = "endpointOverride",
		name = "Custom Endpoint (optional)",
		description = "Leave blank to use the provider's default API URL (useful for custom Ollama hosts or OpenAI-compatible proxies)",
		section = llmSection,
		position = 3
	)
	default String endpointOverride()
	{
		return "";
	}

	@ConfigItem(
		keyName = "externalConsent",
		name = "Consent to send bank list to LLM",
		description = "Required before sending your bank item IDs/names/quantities to an external cloud LLM provider",
		section = llmSection,
		position = 4
	)
	default boolean externalConsent()
	{
		return false;
	}

	@ConfigItem(
		keyName = "layoutStyle",
		name = "Layout Style",
		description = "How boss and activity tabs arrange gear and supplies",
		section = layoutSection,
		position = 0
	)
	default LayoutStyle layoutStyle()
	{
		return LayoutStyle.PAPER_DOLL_ZIGZAG;
	}

	@ConfigItem(
		keyName = "replaceExistingTabs",
		name = "Replace existing tag tabs",
		description = "When enabled, wipes existing bank tag tabs before applying the generated plan (an automatic backup is always saved first)",
		section = layoutSection,
		position = 1
	)
	default boolean replaceExistingTabs()
	{
		return false;
	}

	@ConfigItem(
		keyName = "includeStorageTabs",
		name = "Include 100%-coverage storage tabs",
		description = "Adds storage and declutter tabs at the bottom of your sidebar so every bank item has a home (ideal for deleting native tabs & placeholders)",
		section = layoutSection,
		position = 2
	)
	default boolean includeStorageTabs()
	{
		return true;
	}

	@ConfigItem(
		keyName = "runePouchInAllLoadouts",
		name = "Rune Pouch in every loadout",
		description = "Automatically places your Rune pouch / Divine rune pouch in every boss and activity loadout tab",
		section = layoutSection,
		position = 3
	)
	default boolean runePouchInAllLoadouts()
	{
		return true;
	}
}
