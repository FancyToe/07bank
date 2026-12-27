package com.bankmaxxing.storage;

import com.bankmaxxing.model.LayoutTab;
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

	public List<LayoutTab> readCurrentTabs()
	{
		List<LayoutTab> result = new ArrayList<>();
		List<String> tabNames = getExistingTabNames();
		if (tabNames.isEmpty())
		{
			return result;
		}

		Set<String> tabSet = new LinkedHashSet<>(tabNames);
		Map<String, List<Integer>> tagToItems = new LinkedHashMap<>();
		List<String> itemKeys = configManager.getConfigurationKeys(BANK_TAGS_GROUP + ".item_");
		if (itemKeys != null)
		{
			for (String fullKey : itemKeys)
			{
				int dot = fullKey.indexOf('.');
				if (dot <= 0)
				{
					continue;
				}
				String key = fullKey.substring(dot + 1);
				if (!key.startsWith("item_"))
				{
					continue;
				}
				int itemId;
				try
				{
					itemId = Integer.parseInt(key.substring("item_".length()));
				}
				catch (NumberFormatException ex)
				{
					continue;
				}
				if (itemId <= 0)
				{
					continue;
				}
				String rawTags = configManager.getConfiguration(BANK_TAGS_GROUP, key);
				if (rawTags == null || rawTags.trim().isEmpty())
				{
					continue;
				}
				for (String t : rawTags.split(","))
				{
					String tid = t.trim();
					if (!tid.isEmpty() && tabSet.contains(tid))
					{
						tagToItems.computeIfAbsent(tid, k -> new ArrayList<>()).add(itemId);
					}
				}
			}
		}

		for (String tid : tabNames)
		{
			Map<Integer, Integer> slotToItem = new LinkedHashMap<>();
			Set<Integer> placedItems = new LinkedHashSet<>();

			String layoutRaw = configManager.getConfiguration(BANK_TAG_LAYOUTS_GROUP, "layout_" + tid);
			if (layoutRaw != null && !layoutRaw.trim().isEmpty())
			{
				for (String entry : layoutRaw.split(","))
				{
					String trimmed = entry.trim();
					int colon = trimmed.indexOf(':');
					if (colon <= 0 || colon >= trimmed.length() - 1)
					{
						continue;
					}
					try
					{
						int itemId = Integer.parseInt(trimmed.substring(0, colon).trim());
						int slot = Integer.parseInt(trimmed.substring(colon + 1).trim());
						if (itemId > 0 && slot >= 0 && slot <= 799 && !slotToItem.containsKey(slot))
						{
							slotToItem.put(slot, itemId);
							placedItems.add(itemId);
						}
					}
					catch (NumberFormatException ignored)
					{
					}
				}
			}

			List<Integer> taggedItems = tagToItems.get(tid);
			if (taggedItems != null && !taggedItems.isEmpty())
			{
				int nextSlot = 0;
				for (Integer itemId : taggedItems)
				{
					if (itemId == null || itemId <= 0 || placedItems.contains(itemId))
					{
						continue;
					}
					while (nextSlot <= 799 && slotToItem.containsKey(nextSlot))
					{
						nextSlot++;
					}
					if (nextSlot > 799)
					{
						break;
					}
					slotToItem.put(nextSlot, itemId);
					placedItems.add(itemId);
				}
			}

			if (slotToItem.isEmpty())
			{
				continue;
			}

			int iconId = 0;
			String iconRaw = configManager.getConfiguration(BANK_TAGS_GROUP, "icon_" + tid);
			if (iconRaw != null && !iconRaw.trim().isEmpty())
			{
				try
				{
					iconId = Integer.parseInt(iconRaw.trim());
				}
				catch (NumberFormatException ignored)
				{
				}
			}
			if (iconId <= 0)
			{
				iconId = slotToItem.values().iterator().next();
			}

			result.add(new LayoutTab(tid, tid, iconId, slotToItem));
		}

		return result;
	}

	public void applyTabs(List<LayoutTab> tabs, boolean replaceExisting)
	{
		if (replaceExisting)
		{
			backupManager.clearCurrentTagData();
		}

		Set<String> updatedTabIds = new LinkedHashSet<>();
		for (LayoutTab tab : tabs)
		{
			updatedTabIds.add(tab.getId());
		}

		if (!replaceExisting && !updatedTabIds.isEmpty())
		{
			List<String> existingItemKeys = configManager.getConfigurationKeys(BANK_TAGS_GROUP + ".item_");
			for (String fullKey : existingItemKeys)
			{
				int dot = fullKey.indexOf('.');
				if (dot <= 0)
				{
					continue;
				}
				String key = fullKey.substring(dot + 1);
				String existing = configManager.getConfiguration(BANK_TAGS_GROUP, key);
				if (existing == null || existing.trim().isEmpty())
				{
					continue;
				}
				Set<String> kept = new LinkedHashSet<>();
				boolean changed = false;
				for (String t : existing.split(","))
				{
					String trimmed = t.trim();
					if (trimmed.isEmpty())
					{
						continue;
					}
					if (updatedTabIds.contains(trimmed))
					{
						changed = true;
					}
					else
					{
						kept.add(trimmed);
					}
				}
				if (changed)
				{
					if (kept.isEmpty())
					{
						configManager.unsetConfiguration(BANK_TAGS_GROUP, key);
					}
					else
					{
						configManager.setConfiguration(BANK_TAGS_GROUP, key, String.join(",", kept));
					}
				}
			}
		}

		Set<String> tabOrder = new LinkedHashSet<>(updatedTabIds);
		if (!replaceExisting)
		{
			tabOrder.addAll(getExistingTabNames());
		}

		Map<Integer, Set<String>> itemToTabs = new LinkedHashMap<>();

		for (LayoutTab tab : tabs)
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
}
