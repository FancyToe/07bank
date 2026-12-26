package com.banktagarchitect.llm;

import com.banktagarchitect.BankTagArchitectConfig;
import com.banktagarchitect.LayoutStyle;
import com.banktagarchitect.model.BankItem;
import java.util.List;

public class PromptBuilder
{
	public String buildSystemPrompt(BankTagArchitectConfig config)
	{
		String styleInstruction = config.layoutStyle() == LayoutStyle.PAPER_DOLL_ZIGZAG
			? "For every PvM, boss, and skilling-activity loadout tab, use an 8-column Equipped Paper-Doll + ZigZag layout:\n"
				+ "- Columns 0..2 (Rows 0..4): Primary worn gear arranged like the OSRS Equipment screen:\n"
				+ "  Row 0: [null, Helm, null]\n"
				+ "  Row 1: [Cape, Amulet, Ammo/Blessing]\n"
				+ "  Row 2: [Weapon, Body, Shield/Offhand]\n"
				+ "  Row 3: [AltWeapon/null, Legs, AltOffhand/null]\n"
				+ "  Row 4: [Gloves, Boots, Ring]\n"
				+ "- Column 3: Leave blank as a visual spacer column.\n"
				+ "- Columns 4..7 (Rows 0..4): Gear switches, spec weapons, tools, Rune Pouch, and key teleports.\n"
				+ "- Row 5: Leave completely blank as a horizontal divider.\n"
				+ "- Rows 6+: ZigZag supplies (potions, food, runes, ammo) 1 click away."
			: "Use compact 8-column ZigZag bands with blank separator rows between gear, switches, teleports, and supplies.";

		StringBuilder sb = new StringBuilder();
		sb.append("You are an expert Old School RuneScape (OSRS) Bank Tag Layout Architect for RuneLite.\n");
		sb.append("Your job is to design optimal, clean, 8-column Bank Tag Layouts using ONLY items the player actually owns.\n\n");
		sb.append("STRICT RULES:\n");
		sb.append("1. ONLY use item IDs from the player's bank list below. NEVER invent or guess item IDs.\n");
		sb.append("2. Every slot index is a 0-based integer on an 8-column grid (slot = row * 8 + col, where 0 <= col <= 7).\n");
		sb.append("3. NEVER assign two items to the same slot within a tab.\n");
		sb.append("4. Tab IDs must be lowercase alphanumeric/underscore only (e.g. \"toa\", \"maggot\", \"prayer_rc\").\n");
		sb.append("5. ").append(styleInstruction).append("\n");
		if (config.runePouchInAllLoadouts())
		{
			sb.append("6. If the player owns a Divine rune pouch (27281) or Rune pouch (12791), include it in EVERY boss and activity loadout tab.\n");
		}
		if (config.includeStorageTabs())
		{
			sb.append("7. After the boss/activity loadout tabs, include clean storage tabs (teleports, supplies with potions aligned 4->3->2->1, herblore row-aligned [Grimy|Clean|Unf|Secondary], materials, skilling, prayer_rc, loot_keys, armoury, cleanup) so 100% of bank items are covered.\n");
		}
		sb.append("\nOUTPUT FORMAT:\n");
		sb.append("Return ONLY valid JSON (no prose outside the JSON) matching this exact schema:\n");
		sb.append("{\n");
		sb.append("  \"tabs\": [\n");
		sb.append("    {\n");
		sb.append("      \"id\": \"toa\",\n");
		sb.append("      \"title\": \"ToA\",\n");
		sb.append("      \"icon\": 26219,\n");
		sb.append("      \"slots\": [[27717, 1], [22109, 8], [19547, 9]]\n");
		sb.append("    }\n");
		sb.append("  ]\n");
		sb.append("}\n");
		sb.append("Where each entry in \"slots\" is [itemId, gridSlot].");
		return sb.toString();
	}

	public String buildUserPrompt(
		List<BankItem> bankItems,
		List<String> selectedActivities,
		String customInstructions,
		List<String> existingTabNames
	)
	{
		StringBuilder sb = new StringBuilder();
		sb.append("Requested Boss & Activity Loadout Tabs:\n");
		if (selectedActivities.isEmpty())
		{
			sb.append("- (None explicitly checked; infer best tabs from bank + custom instructions)\n");
		}
		else
		{
			for (String act : selectedActivities)
			{
				sb.append("- ").append(act).append("\n");
			}
		}

		if (existingTabNames != null && !existingTabNames.isEmpty())
		{
			sb.append("\nExisting Tag Tabs in player's RuneLite profile: ")
				.append(String.join(", ", existingTabNames))
				.append("\n");
		}

		if (customInstructions != null && !customInstructions.trim().isEmpty())
		{
			sb.append("\nPlayer's Custom Gameflow Instructions:\n")
				.append(customInstructions.trim())
				.append("\n");
		}

		sb.append("\nPlayer's Current Bank (TSV: id\\tname\\tqty — ")
			.append(bankItems.size())
			.append(" items):\n");
		for (BankItem item : bankItems)
		{
			sb.append(item.getId())
				.append('\t')
				.append(item.getName())
				.append('\t')
				.append(item.getQuantity())
				.append('\n');
		}
		return sb.toString();
	}
}
