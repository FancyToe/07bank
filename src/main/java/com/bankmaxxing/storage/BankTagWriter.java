package com.bankmaxxing.storage;

import com.bankmaxxing.BankMaxxingBridgeConfig;
import com.bankmaxxing.model.LayoutTab;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.util.Text;

/**
 * Writes pulled layouts into the settings of RuneLite's built-in Bank Tags plugin.
 * The Bank Tag Layouts Hub plugin shows a built-in layout when a tab has one, so
 * this single format serves both.
 *
 * The player's own tabs and tags are left alone. To do that the plugin records
 * which tabs it created ({@code owned_<tab>}) and which item tags it added
 * ({@code added_<tab>}).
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
			String name = tab.getId();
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
