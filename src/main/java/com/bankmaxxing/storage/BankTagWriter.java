package com.bankmaxxing.storage;

import com.bankmaxxing.model.LayoutTab;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.game.ItemVariationMapping;
import net.runelite.client.util.Text;

public class BankTagWriter
{
	public static final String BANK_TAGS_GROUP = "banktags";
	public static final String BANK_TAG_LAYOUTS_GROUP = "banktaglayouts";
	private static final int MAX_SLOT = 799;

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

	/**
	 * The player's tag tabs as they look in game, in tab order. Reads RuneLite's built-in
	 * layouts first, then the Bank Tag Layouts Hub plugin's, which itself shows the built-in
	 * layout when a tab has both.
	 *
	 * @param bankOrder item ids in bank order, which is how RuneLite shows a tab without a layout
	 */
	public List<LayoutTab> readCurrentTabs(List<Integer> bankOrder)
	{
		Set<String> tabNames = new LinkedHashSet<>();
		for (String name : getExistingTabNames())
		{
			tabNames.add(Text.standardize(name));
		}
		Map<String, Set<Integer>> tagged = taggedItems(tabNames, bankOrder);

		List<LayoutTab> result = new ArrayList<>();
		for (String name : tabNames)
		{
			Map<Integer, Integer> slots = readBuiltInLayout(name);
			if (slots.isEmpty())
			{
				slots = readHubLayout(name);
			}
			addUnplaced(slots, tagged.getOrDefault(name, Collections.emptySet()));
			if (slots.isEmpty())
			{
				continue;
			}
			int icon = parseInt(configManager.getConfiguration(BANK_TAGS_GROUP, "icon_" + name));
			result.add(new LayoutTab(name, name, icon > 0 ? icon : slots.values().iterator().next(), slots));
		}
		return result;
	}

	/** Tab name to the items tagged into it, in bank order with items not in the bank last. */
	private Map<String, Set<Integer>> taggedItems(Set<String> tabNames, List<Integer> bankOrder)
	{
		Map<Integer, Set<String>> tagsByKey = new TreeMap<>();
		String prefix = BANK_TAGS_GROUP + ".item_";
		for (String fullKey : configManager.getConfigurationKeys(prefix))
		{
			int key = parseInt(fullKey.substring(prefix.length()));
			String raw = configManager.getConfiguration(BANK_TAGS_GROUP, "item_" + key);
			if (key == 0 || raw == null)
			{
				continue;
			}
			Set<String> tags = Text.fromCSV(raw).stream().map(Text::standardize).collect(Collectors.toSet());
			tags.retainAll(tabNames);
			tagsByKey.put(key, tags);
		}

		Map<String, Set<Integer>> result = new HashMap<>();
		for (int itemId : bankOrder)
		{
			// A negative key tags every variation of an item, such as all doses of a potion
			for (int key : new int[]{itemId, -ItemVariationMapping.map(itemId)})
			{
				for (String tag : tagsByKey.getOrDefault(key, Collections.emptySet()))
				{
					result.computeIfAbsent(tag, k -> new LinkedHashSet<>()).add(itemId);
				}
			}
		}
		tagsByKey.forEach((key, tags) ->
		{
			if (key > 0)
			{
				tags.forEach(tag -> result.computeIfAbsent(tag, k -> new LinkedHashSet<>()).add(key));
			}
		});
		return result;
	}

	/** One item id per slot, -1 for an empty slot. */
	private Map<Integer, Integer> readBuiltInLayout(String name)
	{
		Map<Integer, Integer> slots = new TreeMap<>();
		String raw = configManager.getConfiguration(BANK_TAGS_GROUP, "layout_" + name);
		if (raw != null)
		{
			String[] ids = raw.split(",");
			for (int slot = 0; slot < ids.length && slot <= MAX_SLOT; slot++)
			{
				int itemId = parseInt(ids[slot]);
				if (itemId > 0)
				{
					slots.put(slot, itemId);
				}
			}
		}
		return slots;
	}

	/** itemId:slot pairs. */
	private Map<Integer, Integer> readHubLayout(String name)
	{
		Map<Integer, Integer> slots = new TreeMap<>();
		String raw = configManager.getConfiguration(BANK_TAG_LAYOUTS_GROUP, "layout_" + name);
		if (raw != null)
		{
			for (String entry : raw.split(","))
			{
				String[] pair = entry.trim().split(":");
				if (pair.length != 2 || !pair[1].trim().matches("\\d{1,3}"))
				{
					continue;
				}
				int itemId = parseInt(pair[0]);
				int slot = parseInt(pair[1]);
				if (itemId > 0 && slot <= MAX_SLOT)
				{
					slots.putIfAbsent(slot, itemId);
				}
			}
		}
		return slots;
	}

	/** RuneLite drops tagged items a layout leaves out into its first empty slots. */
	private static void addUnplaced(Map<Integer, Integer> slots, Set<Integer> tagged)
	{
		Set<Integer> placed = slots.values().stream().map(ItemVariationMapping::map).collect(Collectors.toSet());
		Set<Integer> placedIds = new HashSet<>(slots.values());
		boolean hasLayout = !slots.isEmpty();
		int next = 0;
		for (int itemId : tagged)
		{
			// A layout slot also shows other variations of its item, such as another dose
			if (placedIds.contains(itemId) || (hasLayout && placed.contains(ItemVariationMapping.map(itemId))))
			{
				continue;
			}
			while (slots.containsKey(next))
			{
				next++;
			}
			if (next > MAX_SLOT)
			{
				return;
			}
			slots.put(next, itemId);
		}
	}

	private static int parseInt(String raw)
	{
		try
		{
			return raw == null ? 0 : Integer.parseInt(raw.trim());
		}
		catch (NumberFormatException ex)
		{
			return 0;
		}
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
