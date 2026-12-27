package com.bankmaxxing.storage;

import com.bankmaxxing.BankMaxxingBridgeConfig;
import com.bankmaxxing.model.LayoutTab;
import com.bankmaxxing.model.TabChanges;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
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
import lombok.Value;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.game.ItemVariationMapping;
import net.runelite.client.util.Text;

/**
 * Reads the player's tag tabs and writes the changes made on 07bank into the settings of
 * RuneLite's built-in Bank Tags plugin. The Bank Tag Layouts Hub plugin shows a built-in
 * layout when a tab has one, so this single format serves both.
 *
 * A tab is only changed if it still looks like the version 07bank last saw. The plugin also
 * records which tags of a tab 07bank knows ({@code added_<tab>}): those are removed when their
 * item leaves the tab there, and any other tag stays.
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
	static final String ADDED_PREFIX = "added_";
	private static final int ITEMS_PER_ROW = 8;
	private static final int MAX_SLOT = 799;

	private final ConfigManager configManager;

	/** What applying a set of changes does, by tab name. */
	@Value
	public static class Outcome
	{
		List<String> updated;
		List<String> added;
		List<String> removed;
		boolean reordered;
		/** Left alone, because they are not what 07bank last saw. */
		List<String> skipped;

		public boolean isEmpty()
		{
			return updated.isEmpty() && added.isEmpty() && removed.isEmpty() && !reordered;
		}

		public List<String> writtenTabs()
		{
			List<String> names = new ArrayList<>(updated);
			names.addAll(added);
			return names;
		}
	}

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
			result.add(new LayoutTab(name, name, icon > 0 ? icon : slots.values().iterator().next(), slots, rev(name, slots)));
		}
		return result;
	}

	/**
	 * Fingerprint of a tab in two halves: its stored settings, and the layout as shown. The first
	 * can change without the player seeing a difference, and the second depends on what is in the
	 * bank, so a tab counts as unchanged when either half is the same.
	 */
	private String rev(String name, Map<Integer, Integer> shown)
	{
		String stored = configManager.getConfiguration(BANK_TAGS_GROUP, LAYOUT_PREFIX + name)
			+ "|" + configManager.getConfiguration(BANK_TAG_LAYOUTS_GROUP, LAYOUT_PREFIX + name)
			+ "|" + tagKeys(name);
		return hash(stored) + "." + hash(new TreeMap<>(shown).toString());
	}

	private static boolean isSameVersion(String rev, String base)
	{
		if (base == null)
		{
			return false;
		}
		String[] now = rev.split("\\.");
		String[] then = base.split("\\.");
		return then.length == 2 && (now[0].equals(then[0]) || now[1].equals(then[1]));
	}

	private static String hash(String text)
	{
		try
		{
			byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
			StringBuilder hex = new StringBuilder();
			for (int i = 0; i < 8; i++)
			{
				hex.append(String.format("%02x", digest[i]));
			}
			return hex.toString();
		}
		catch (NoSuchAlgorithmException ex)
		{
			throw new IllegalStateException(ex);
		}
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

	/** Records the tags 07bank has seen, after a sync that sent {@code tabs}. */
	public void markSynced(List<LayoutTab> tabs)
	{
		for (LayoutTab tab : tabs)
		{
			Set<Integer> groups = variationGroups(tab.getSlotToItemId().values());
			// A tag for all variations of an item is only visible while one of them is
			writeKeys(ADDED_PREFIX + tab.getId(), tagKeys(tab.getId()).stream()
				.filter(key -> key > 0 || groups.contains(-key))
				.collect(Collectors.toCollection(TreeSet::new)));
		}
	}

	/** What {@link #apply} would do right now. */
	public Outcome preview(TabChanges changes, List<Integer> bankOrder)
	{
		List<String> existing = new ArrayList<>(new LinkedHashSet<>(getExistingTabNames()));
		Map<String, LayoutTab> shown = new HashMap<>();
		readCurrentTabs(bankOrder).forEach(tab -> shown.put(tab.getId(), tab));

		List<String> updated = new ArrayList<>();
		List<String> added = new ArrayList<>();
		List<String> removed = new ArrayList<>();
		List<String> skipped = new ArrayList<>();
		for (LayoutTab tab : changes.getUpsert())
		{
			String name = Text.standardize(tab.getId());
			LayoutTab current = shown.get(name);
			if (tab.getRev() == null)
			{
				// 07bank never saw this name in game. A tab without items holds nothing to lose.
				(current == null ? added : skipped).add(name);
			}
			else
			{
				(current != null && isSameVersion(current.getRev(), tab.getRev()) ? updated : skipped).add(name);
			}
		}
		changes.getRemove().forEach((rawName, base) ->
		{
			String name = Text.standardize(rawName);
			if (existing.contains(name))
			{
				LayoutTab current = shown.get(name);
				(current == null || isSameVersion(current.getRev(), base) ? removed : skipped).add(name);
			}
		});

		List<String> kept = new ArrayList<>(existing);
		kept.removeAll(removed);
		List<String> merged = mergeOrder(changes, existing, added, removed);
		merged.retainAll(kept);
		return new Outcome(updated, added, removed, !merged.equals(kept), skipped);
	}

	/** Applies the changes to every tab that is still the version 07bank last saw. */
	public Outcome apply(TabChanges changes, List<Integer> bankOrder)
	{
		Outcome outcome = preview(changes, bankOrder);
		List<String> order = mergeOrder(changes, getExistingTabNames(), outcome.getAdded(), outcome.getRemoved());
		Map<String, Map<Integer, Integer>> shown = new HashMap<>();
		readCurrentTabs(bankOrder).forEach(tab -> shown.put(tab.getId(), tab.getSlotToItemId()));

		outcome.getRemoved().forEach(this::deleteTab);
		for (LayoutTab tab : changes.getUpsert())
		{
			String name = Text.standardize(tab.getId());
			if (outcome.getAdded().contains(name))
			{
				configManager.unsetConfiguration(BRIDGE_GROUP, ADDED_PREFIX + name);
			}
			if (outcome.writtenTabs().contains(name))
			{
				writeTab(name, tab, shown.getOrDefault(name, Collections.emptyMap()));
			}
		}

		writeCsv(BANK_TAGS_GROUP, TAG_TABS_KEY, order);
		configManager.setConfiguration(BANK_TAGS_GROUP, "useTabs", "true");
		return outcome;
	}

	/**
	 * The tab list after applying. The in-game order stays unless tabs were moved on 07bank.
	 * A tab that only one side has follows the one it follows there.
	 */
	private static List<String> mergeOrder(TabChanges changes, List<String> existing, List<String> added, List<String> removed)
	{
		Set<String> wanted = new LinkedHashSet<>(existing);
		wanted.addAll(added);
		wanted.removeAll(removed);
		List<String> web = changes.getOrder().stream()
			.map(Text::standardize).distinct().filter(wanted::contains).collect(Collectors.toList());
		List<String> game = existing.stream().distinct().filter(wanted::contains).collect(Collectors.toList());

		List<String> result = new ArrayList<>(changes.isReordered() ? web : game);
		insertMissing(result, changes.isReordered() ? game : web);
		insertMissing(result, added);
		return result;
	}

	private static void insertMissing(List<String> target, List<String> source)
	{
		for (int i = 0; i < source.size(); i++)
		{
			if (!target.contains(source.get(i)))
			{
				// The one before it is in the list by now
				target.add(i == 0 ? 0 : target.indexOf(source.get(i - 1)) + 1, source.get(i));
			}
		}
	}

	private void writeTab(String name, LayoutTab tab, Map<Integer, Integer> shown)
	{
		Set<Integer> design = new LinkedHashSet<>(tab.getSlotToItemId().values());
		Set<Integer> designGroups = variationGroups(design);
		Set<Integer> known = readCsv(BRIDGE_GROUP, ADDED_PREFIX + name).stream()
			.map(BankTagWriter::parseInt)
			.collect(Collectors.toCollection(TreeSet::new));

		// Untag items that left the tab on 07bank
		known.removeIf(key ->
		{
			boolean inDesign = key > 0 ? design.contains(key) : designGroups.contains(-key);
			// An item behind another variation, such as another dose, stays with that one
			boolean behindAnother = key > 0 && !shown.containsValue(key) && designGroups.contains(ItemVariationMapping.map(key));
			if (inDesign || behindAnother)
			{
				return false;
			}
			removeTag(key, name);
			return true;
		});

		for (Integer itemId : design)
		{
			addTag(itemId, name);
			known.add(itemId);
		}

		writeKeys(ADDED_PREFIX + name, known);
		configManager.setConfiguration(BANK_TAGS_GROUP, ICON_PREFIX + name, String.valueOf(tab.getIconId()));
		writeLayout(name, tab.getSlotToItemId());
	}

	/**
	 * RuneLite's layout format is one item id per bank slot, -1 for an empty slot.
	 * Items the player tagged into this tab since go below the design; left out, RuneLite
	 * would drop them into its empty slots.
	 */
	private void writeLayout(String name, Map<Integer, Integer> design)
	{
		Set<Integer> designGroups = variationGroups(design.values());
		TreeMap<Integer, Integer> slots = new TreeMap<>(design);
		int next = (slots.lastKey() / ITEMS_PER_ROW + 1) * ITEMS_PER_ROW;
		for (Integer key : tagKeys(name))
		{
			if (key > 0 && !designGroups.contains(ItemVariationMapping.map(key)) && next <= MAX_SLOT)
			{
				slots.put(next++, key);
			}
		}

		int[] layout = new int[slots.lastKey() + 1];
		Arrays.fill(layout, -1);
		slots.forEach((slot, itemId) -> layout[slot] = itemId);
		writeCsv(BANK_TAGS_GROUP, LAYOUT_PREFIX + name,
			Arrays.stream(layout).mapToObj(String::valueOf).collect(Collectors.toList()));
	}

	/** Deletes a tag tab with its tags. The caller updates the tab list. */
	private void deleteTab(String name)
	{
		tagKeys(name).forEach(key -> removeTag(key, name));
		configManager.unsetConfiguration(BANK_TAGS_GROUP, ICON_PREFIX + name);
		configManager.unsetConfiguration(BANK_TAGS_GROUP, LAYOUT_PREFIX + name);
		configManager.unsetConfiguration(BANK_TAGS_GROUP, HIDDEN_PREFIX + name);
		configManager.unsetConfiguration(BANK_TAG_LAYOUTS_GROUP, LAYOUT_PREFIX + name);
		configManager.unsetConfiguration(BRIDGE_GROUP, ADDED_PREFIX + name);
	}

	private static Set<Integer> variationGroups(Iterable<Integer> itemIds)
	{
		Set<Integer> groups = new HashSet<>();
		itemIds.forEach(id -> groups.add(ItemVariationMapping.map(id)));
		return groups;
	}

	/** The item ids tagged into a tab. A negative id stands for every variation of an item. */
	private Set<Integer> tagKeys(String name)
	{
		Set<Integer> keys = new TreeSet<>();
		for (String id : keySuffixes(BANK_TAGS_GROUP, ITEM_PREFIX))
		{
			int key = parseInt(id);
			if (key != 0 && readCsv(BANK_TAGS_GROUP, ITEM_PREFIX + key).stream()
				.anyMatch(t -> Text.standardize(t).equals(name)))
			{
				keys.add(key);
			}
		}
		return keys;
	}

	private void addTag(int itemId, String name)
	{
		List<String> tags = readCsv(BANK_TAGS_GROUP, ITEM_PREFIX + itemId);
		if (tags.stream().noneMatch(t -> Text.standardize(t).equals(name)))
		{
			tags.add(name);
			writeCsv(BANK_TAGS_GROUP, ITEM_PREFIX + itemId, tags);
		}
	}

	private void removeTag(int key, String name)
	{
		List<String> tags = readCsv(BANK_TAGS_GROUP, ITEM_PREFIX + key);
		if (tags.removeIf(t -> Text.standardize(t).equals(name)))
		{
			writeCsv(BANK_TAGS_GROUP, ITEM_PREFIX + key, tags);
		}
	}

	private void writeKeys(String key, Set<Integer> ids)
	{
		writeCsv(BRIDGE_GROUP, key, ids.stream().map(String::valueOf).collect(Collectors.toList()));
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
