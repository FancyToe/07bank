package com.bankmaxxing.storage;

import com.bankmaxxing.BankMaxxingBridgeConfig;
import com.bankmaxxing.BridgeClient;
import com.bankmaxxing.model.LayoutTab;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.game.ItemVariationMapping;
import net.runelite.client.util.Text;

/**
 * Writes pulled layouts into the settings of RuneLite's built-in Bank Tags plugin.
 * The Bank Tag Layouts Hub plugin shows a built-in layout when a tab has one, so
 * this single format serves both.
 *
 * The player's own tabs and tags are left alone. To do that the plugin records
 * which tabs it created or synced ({@code owned_<tab>}) and which item tags in them
 * it added or synced ({@code added_<tab>}).
 */
public class BankTagWriter
{
	public static final String BANK_TAGS_GROUP = "banktags";
	public static final String BANK_TAG_LAYOUTS_GROUP = "banktaglayouts";
	public static final String BRIDGE_GROUP = BankMaxxingBridgeConfig.GROUP;
	public static final String TAG_TABS_KEY = "tagtabs";
	static final String ITEM_PREFIX = "item_";
	static final String ICON_PREFIX = "icon_";
	static final String LAYOUT_PREFIX = "layout_";
	static final String HIDDEN_PREFIX = "hidden_";
	static final String OWNED_PREFIX = "owned_";
	static final String ADDED_PREFIX = "added_";
	private static final int ITEMS_PER_ROW = 8;
	private static final int MAX_SLOT = 799;

	private final ConfigManager configManager;

	public BankTagWriter(ConfigManager configManager)
	{
		this.configManager = configManager;
	}

	public List<String> getExistingTabNames()
	{
		return readCsv(BANK_TAGS_GROUP, TAG_TABS_KEY).stream()
			.map(Text::standardize)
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
		Set<String> tabNames = new LinkedHashSet<>(getExistingTabNames());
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

	/**
	 * Treat tabs that 07bank now holds as ours, so pulling them back updates them in place
	 * instead of adding a copy. Tags the player adds after this still stay.
	 */
	public void markSynced(List<LayoutTab> tabs)
	{
		for (LayoutTab tab : tabs)
		{
			String name = tab.getId();
			writeCsv(BRIDGE_GROUP, ADDED_PREFIX + name,
				taggedItems(name).stream().map(String::valueOf).collect(Collectors.toList()));
			configManager.setConfiguration(BRIDGE_GROUP, OWNED_PREFIX + name, "true");
		}
	}

	/** 07bank simplifies tab names ("my tab" becomes "my_tab"), so find the synced tab an id stands for. */
	private String originalName(String id, Set<String> existingTabs)
	{
		if (existingTabs.contains(id))
		{
			return id;
		}
		return existingTabs.stream()
			.filter(name -> BridgeClient.sanitizeTagId(name).equals(id))
			.filter(name -> configManager.getConfiguration(BRIDGE_GROUP, OWNED_PREFIX + name) != null)
			.findFirst().orElse(id);
	}

	/**
	 * The tab name each pulled tab will be written to, in the same order. A name the
	 * player already uses for their own tab or layout gets a numbered suffix.
	 */
	public List<String> targetNames(List<LayoutTab> tabs, boolean replaceExisting)
	{
		Set<String> existing = new HashSet<>(getExistingTabNames());
		Set<String> incoming = tabs.stream().map(LayoutTab::getId).collect(Collectors.toSet());
		Set<String> names = new LinkedHashSet<>();

		for (LayoutTab tab : tabs)
		{
			String name = originalName(tab.getId(), existing);
			int suffix = 2;
			while (names.contains(name)
				|| (!name.equals(tab.getId()) && incoming.contains(name))
				|| isPlayersOwn(name, existing, replaceExisting))
			{
				name = tab.getId() + "_" + suffix++;
			}
			names.add(name);
		}
		return new ArrayList<>(names);
	}

	public List<String> applyTabs(List<LayoutTab> tabs, boolean replaceExisting)
	{
		forgetRemovedTabs();
		List<String> names = targetNames(tabs, replaceExisting);
		if (replaceExisting)
		{
			deleteExistingTabs();
		}

		for (int i = 0; i < tabs.size(); i++)
		{
			writeTab(names.get(i), tabs.get(i));
		}

		Set<String> tabOrder = new LinkedHashSet<>(names);
		tabOrder.addAll(getExistingTabNames());
		configManager.setConfiguration(BANK_TAGS_GROUP, TAG_TABS_KEY, Text.toCSV(tabOrder));
		configManager.setConfiguration(BANK_TAGS_GROUP, "useTabs", "true");

		// Recorded after the tab list, so forgetRemovedTabs() never sees a tab we own as missing
		for (String name : names)
		{
			configManager.setConfiguration(BRIDGE_GROUP, OWNED_PREFIX + name, "true");
		}
		return names;
	}

	/**
	 * Stop treating a tab as ours once it leaves the tab list, so a tab the player
	 * later makes under the same name is not overwritten.
	 */
	public void forgetRemovedTabs()
	{
		Set<String> existing = new HashSet<>(getExistingTabNames());
		for (String name : keySuffixes(BRIDGE_GROUP, OWNED_PREFIX))
		{
			if (!existing.contains(name))
			{
				configManager.unsetConfiguration(BRIDGE_GROUP, OWNED_PREFIX + name);
			}
		}
	}

	private boolean isPlayersOwn(String name, Set<String> existingTabs, boolean replaceExisting)
	{
		if (configManager.getConfiguration(BRIDGE_GROUP, OWNED_PREFIX + name) != null)
		{
			return false;
		}
		boolean isTab = existingTabs.contains(name);
		boolean hasLayout = configManager.getConfiguration(BANK_TAGS_GROUP, LAYOUT_PREFIX + name) != null;
		// Replacing deletes every tab first, leaving only layouts that belong to no tab
		return replaceExisting ? hasLayout && !isTab : hasLayout || isTab;
	}

	private void writeTab(String name, LayoutTab tab)
	{
		Set<Integer> wanted = new LinkedHashSet<>(tab.getSlotToItemId().values());
		Set<Integer> added = readCsv(BRIDGE_GROUP, ADDED_PREFIX + name).stream()
			.map(Integer::valueOf)
			.collect(Collectors.toCollection(LinkedHashSet::new));

		// Untag items an earlier pull tagged that have since left the tab
		added.removeIf(itemId ->
		{
			if (wanted.contains(itemId))
			{
				return false;
			}
			removeTags(String.valueOf(itemId), Set.of(name));
			return true;
		});

		for (Integer itemId : wanted)
		{
			if (addTag(itemId, name))
			{
				added.add(itemId);
			}
		}

		writeCsv(BRIDGE_GROUP, ADDED_PREFIX + name,
			added.stream().map(String::valueOf).collect(Collectors.toList()));
		configManager.setConfiguration(BANK_TAGS_GROUP, ICON_PREFIX + name, String.valueOf(tab.getIconId()));
		writeLayout(name, tab.getSlotToItemId());
	}

	/**
	 * RuneLite's layout format is one item id per bank slot, -1 for an empty slot.
	 * Items the player tagged into this tab go below the design; left out, RuneLite
	 * would drop them into its empty slots.
	 */
	private void writeLayout(String name, Map<Integer, Integer> design)
	{
		TreeMap<Integer, Integer> slots = new TreeMap<>(design);
		int next = slots.isEmpty() ? 0 : (slots.lastKey() / ITEMS_PER_ROW + 1) * ITEMS_PER_ROW;
		for (Integer itemId : taggedItems(name))
		{
			if (!design.containsValue(itemId))
			{
				slots.put(next++, itemId);
			}
		}

		int[] layout = new int[slots.isEmpty() ? 0 : slots.lastKey() + 1];
		Arrays.fill(layout, -1);
		slots.forEach((slot, itemId) -> layout[slot] = itemId);
		writeCsv(BANK_TAGS_GROUP, LAYOUT_PREFIX + name,
			Arrays.stream(layout).mapToObj(String::valueOf).collect(Collectors.toList()));
	}

	/** Deletes the tag tabs in the tab list. Tags that have no tab are kept. */
	private void deleteExistingTabs()
	{
		Set<String> doomed = new HashSet<>(getExistingTabNames());
		configManager.unsetConfiguration(BANK_TAGS_GROUP, TAG_TABS_KEY);

		for (String id : keySuffixes(BANK_TAGS_GROUP, ITEM_PREFIX))
		{
			removeTags(id, doomed);
		}
		for (String name : doomed)
		{
			configManager.unsetConfiguration(BANK_TAGS_GROUP, ICON_PREFIX + name);
			configManager.unsetConfiguration(BANK_TAGS_GROUP, LAYOUT_PREFIX + name);
			configManager.unsetConfiguration(BANK_TAGS_GROUP, HIDDEN_PREFIX + name);
			configManager.unsetConfiguration(BANK_TAG_LAYOUTS_GROUP, LAYOUT_PREFIX + name);
			configManager.unsetConfiguration(BRIDGE_GROUP, ADDED_PREFIX + name);
			configManager.unsetConfiguration(BRIDGE_GROUP, OWNED_PREFIX + name);
		}
	}

	private Set<Integer> taggedItems(String name)
	{
		Set<Integer> items = new TreeSet<>();
		for (String id : keySuffixes(BANK_TAGS_GROUP, ITEM_PREFIX))
		{
			// Negative ids are RuneLite's variation tags, which have no single item to place
			if (!id.startsWith("-") && readCsv(BANK_TAGS_GROUP, ITEM_PREFIX + id).stream()
				.anyMatch(t -> Text.standardize(t).equals(name)))
			{
				items.add(Integer.valueOf(id));
			}
		}
		return items;
	}

	/** @return true if the item did not have the tag yet */
	private boolean addTag(int itemId, String name)
	{
		List<String> tags = readCsv(BANK_TAGS_GROUP, ITEM_PREFIX + itemId);
		if (tags.stream().anyMatch(t -> Text.standardize(t).equals(name)))
		{
			return false;
		}
		tags.add(name);
		writeCsv(BANK_TAGS_GROUP, ITEM_PREFIX + itemId, tags);
		return true;
	}

	private void removeTags(String itemKeyId, Set<String> names)
	{
		List<String> tags = readCsv(BANK_TAGS_GROUP, ITEM_PREFIX + itemKeyId);
		if (tags.removeIf(t -> names.contains(Text.standardize(t))))
		{
			writeCsv(BANK_TAGS_GROUP, ITEM_PREFIX + itemKeyId, tags);
		}
	}

	private List<String> keySuffixes(String group, String keyPrefix)
	{
		String prefix = group + "." + keyPrefix;
		return configManager.getConfigurationKeys(prefix).stream()
			.map(key -> key.substring(prefix.length()))
			.collect(Collectors.toList());
	}

	private List<String> readCsv(String group, String key)
	{
		String raw = configManager.getConfiguration(group, key);
		return raw == null ? new ArrayList<>() : new ArrayList<>(Text.fromCSV(raw));
	}

	private void writeCsv(String group, String key, List<String> values)
	{
		if (values.isEmpty())
		{
			configManager.unsetConfiguration(group, key);
		}
		else
		{
			configManager.setConfiguration(group, key, Text.toCSV(values));
		}
	}
}
