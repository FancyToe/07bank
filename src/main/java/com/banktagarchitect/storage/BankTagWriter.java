package com.banktagarchitect.storage;

import com.banktagarchitect.model.ArchitectPlan;
import com.banktagarchitect.model.LayoutTab;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import net.runelite.client.config.ConfigManager;

public class BankTagWriter
{
	public static final String BANK_TAGS_GROUP = "banktags";
	public static final String BANK_TAG_LAYOUTS_GROUP = "banktaglayouts";

	private final ConfigManager configManager;
	private final BackupManager backupManager;

	public BankTagWriter(ConfigManager configManager, BackupManager backupManager)
	{
		this.configManager = configManager;
		this.backupManager = backupManager;
	}

	public List<String> getExistingTabNames()
	{
		String raw = configManager.getConfiguration(BANK_TAGS_GROUP, "tagtabs");
		if (raw == null || raw.trim().isEmpty())
		{
			return new ArrayList<>();
		}
		return Arrays.stream(raw.split(","))
			.map(String::trim)
			.filter(s -> !s.isEmpty())
			.collect(Collectors.toList());
	}

	public void applyPlan(ArchitectPlan plan, boolean replaceExisting)
	{
		if (replaceExisting)
		{
			backupManager.clearCurrentTagData();
		}

		Set<String> tabOrder = new LinkedHashSet<>();
		for (LayoutTab tab : plan.getTabs())
		{
			tabOrder.add(tab.getId());
		}
		if (!replaceExisting)
		{
			tabOrder.addAll(getExistingTabNames());
		}

		Map<Integer, Set<String>> itemToTabs = new LinkedHashMap<>();

		for (LayoutTab tab : plan.getTabs())
		{
			String tid = tab.getId();
			configManager.setConfiguration(BANK_TAGS_GROUP, "icon_" + tid, String.valueOf(tab.getIconId()));

			String layoutValue = tab.getSlotToItemId().entrySet().stream()
				.sorted(Map.Entry.comparingByKey())
				.map(e -> e.getValue() + ":" + e.getKey())
				.collect(Collectors.joining(","));
			configManager.setConfiguration(BANK_TAG_LAYOUTS_GROUP, "layout_" + tid, layoutValue);

			for (Integer itemId : tab.getSlotToItemId().values())
			{
				itemToTabs.computeIfAbsent(itemId, k -> new LinkedHashSet<>()).add(tid);
			}
		}

		for (Map.Entry<Integer, Set<String>> entry : itemToTabs.entrySet())
		{
			String key = "item_" + entry.getKey();
			Set<String> merged = new LinkedHashSet<>();
			if (!replaceExisting)
			{
				String existing = configManager.getConfiguration(BANK_TAGS_GROUP, key);
				if (existing != null && !existing.trim().isEmpty())
				{
					for (String t : existing.split(","))
					{
						if (!t.trim().isEmpty())
						{
							merged.add(t.trim());
						}
					}
				}
			}
			merged.addAll(entry.getValue());
			configManager.setConfiguration(BANK_TAGS_GROUP, key, String.join(",", merged));
		}

		configManager.setConfiguration(BANK_TAGS_GROUP, "tagtabs", String.join(",", tabOrder));
		configManager.setConfiguration(BANK_TAGS_GROUP, "useTabs", "true");
		configManager.setConfiguration(BANK_TAG_LAYOUTS_GROUP, "layoutEnabledByDefault", "true");
		configManager.setConfiguration(BANK_TAG_LAYOUTS_GROUP, "showLayoutPlaceholders", "true");
	}

	public static String formatImportString(LayoutTab tab)
	{
		String layoutPart = tab.getSlotToItemId().entrySet().stream()
			.sorted(Map.Entry.comparingByKey())
			.map(e -> e.getValue() + ":" + e.getKey())
			.collect(Collectors.joining(","));

		String itemIds = tab.getSlotToItemId().values().stream()
			.distinct()
			.map(String::valueOf)
			.collect(Collectors.joining(","));

		return "banktaglayoutsplugin:" + tab.getId()
			+ "," + layoutPart
			+ ",banktag:" + tab.getId()
			+ "," + tab.getIconId()
			+ "," + itemIds;
	}
}
