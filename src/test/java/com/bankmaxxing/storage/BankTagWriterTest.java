package com.bankmaxxing.storage;

import com.bankmaxxing.model.LayoutTab;
import com.bankmaxxing.model.TabChanges;
import com.google.gson.Gson;
import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.ItemVariationMapping;
import net.runelite.client.plugins.banktags.TagManager;
import net.runelite.client.plugins.banktags.tabs.Layout;
import net.runelite.client.plugins.banktags.tabs.LayoutManager;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Reads results back through RuneLite's own Bank Tags classes. */
public class BankTagWriterTest
{
	@Rule
	public TemporaryFolder folder = new TemporaryFolder();

	private final Map<String, String> store = new LinkedHashMap<>();
	private ConfigManager configManager;
	private BankTagWriter writer;

	@Before
	public void setUp()
	{
		configManager = mock(ConfigManager.class);
		when(configManager.getConfiguration(anyString(), anyString()))
			.thenAnswer(i -> store.get(i.getArgument(0) + "." + i.getArgument(1)));
		when(configManager.getConfigurationKeys(anyString()))
			.thenAnswer(i -> store.keySet().stream()
				.filter(k -> k.startsWith(i.<String>getArgument(0)))
				.collect(Collectors.toList()));
		doAnswer(i -> store.put(i.getArgument(0) + "." + i.getArgument(1), i.getArgument(2)))
			.when(configManager).setConfiguration(anyString(), anyString(), anyString());
		doAnswer(i -> store.remove(i.getArgument(0) + "." + i.getArgument(1)))
			.when(configManager).unsetConfiguration(anyString(), anyString());
		writer = new BankTagWriter(configManager);
	}

	@Test
	public void runeLiteReadsTheLayoutAndTags() throws Exception
	{
		assertEquals(List.of("toa"), apply(tab("toa", null, 0, 100, 9, 200, 17, 100)).getAdded());

		Layout layout = runeLiteLayout("toa");
		assertEquals(18, layout.size());
		assertEquals(100, layout.getItemAtPos(0));
		assertEquals(-1, layout.getItemAtPos(1));
		assertEquals(200, layout.getItemAtPos(9));
		assertEquals(100, layout.getItemAtPos(17));
		assertTrue(runeLiteTags(100).contains("toa"));
		assertTrue(runeLiteTags(200).contains("toa"));
		assertEquals("toa", store.get("banktags.tagtabs"));
		assertEquals("100", store.get("banktags.icon_toa"));
		assertFalse(store.keySet().stream().anyMatch(k -> k.startsWith("banktaglayouts.")));
	}

	@Test
	public void updatesATabInPlaceUnderItsInGameName()
	{
		playersTab("my tab", "7,8", 7, 8);
		store.put("banktags.item_8", "my tab,food");
		String rev = sync("my tab", 7, 8);

		BankTagWriter.Outcome outcome = apply(tab("my tab", rev, 0, 100, 1, 7));

		assertEquals(List.of("my tab"), outcome.getUpdated());
		assertFalse(outcome.isReordered());
		assertEquals("my tab", store.get("banktags.tagtabs"));
		assertEquals("my tab", store.get("banktags.item_7"));
		assertEquals("food", store.get("banktags.item_8"));
		assertEquals("100,7", store.get("banktags.layout_my tab"));
	}

	@Test
	public void skipsTabsThatChangedInGameAndAppliesTheRest()
	{
		playersTab("toa", "7", 7);
		playersTab("cox", "8", 8);
		playersTab("tob", "9", 9);
		String toa = sync("toa", 7, 8, 9);
		String cox = sync("cox", 7, 8, 9);
		String tob = sync("tob", 7, 8, 9);
		store.put("banktags.layout_toa", "-1,7");
		store.put("banktags.layout_tob", "-1,9");

		BankTagWriter.Outcome outcome = writer.apply(changes(List.of("toa", "cox"), false,
			List.of(tab("toa", toa, 0, 100), tab("cox", cox, 0, 101)), Map.of("tob", tob)), List.of(7, 8, 9));

		assertEquals(List.of("cox"), outcome.getUpdated());
		assertEquals(List.of("toa", "tob"), outcome.getSkipped());
		assertEquals("-1,7", store.get("banktags.layout_toa"));
		assertEquals("101", store.get("banktags.layout_cox"));
		assertEquals("toa,cox,tob", store.get("banktags.tagtabs"));
	}

	@Test
	public void aDifferentBankOrResavedLayoutIsNotAChange()
	{
		// Without a layout the tab follows bank order, so a moved bank item changes how it looks
		playersTab("food", null, 7, 8);
		String rev = sync("food", 7, 8);
		assertEquals(List.of("food"), writer.preview(changes(tab("food", rev, 0, 7)), List.of(8, 7)).getUpdated());
		// RuneLite storing the same look as a layout is no change either
		store.put("banktags.layout_food", "7,8");
		assertEquals(List.of("food"), writer.preview(changes(tab("food", rev, 0, 7)), List.of(7, 8)).getUpdated());
	}

	@Test
	public void neverOverwritesATabMadeInGameUnderANewTabsName()
	{
		playersTab("toa", "7", 7);
		assertEquals(List.of("toa"), apply(tab("toa", null, 0, 100)).getSkipped());
		assertEquals("7", store.get("banktags.layout_toa"));
	}

	@Test
	public void skipsAnEditToATabDeletedInGame()
	{
		playersTab("toa", "7", 7);
		String rev = sync("toa", 7);
		store.clear();
		assertEquals(List.of("toa"), apply(tab("toa", rev, 0, 100)).getSkipped());
		assertNull(store.get("banktags.layout_toa"));
	}

	@Test
	public void removesATabWithItsTagsAndNothingElse()
	{
		playersTab("old", "7", 7);
		playersTab("keep", "9", 9);
		store.put("banktags.item_7", "old,herbs");
		store.put("banktags.item_-8", "old");
		store.put("banktags.hidden_old", "true");
		store.put("banktaglayouts.layout_old", "7:0");
		String rev = sync("old", 7, 9);

		assertEquals(List.of("old"), writer.apply(changes(List.of("keep"), false, List.of(), Map.of("old", rev)), List.of(7, 9)).getRemoved());

		assertEquals("keep", store.get("banktags.tagtabs"));
		assertEquals("herbs", store.get("banktags.item_7"));
		assertEquals("9", store.get("banktags.layout_keep"));
		assertFalse(store.toString().contains("old"));
	}

	@Test
	public void newTabsAndMovesFollowTheOrderOnTheWeb()
	{
		playersTab("a", "1", 1);
		playersTab("b", "2", 2);
		playersTab("c", "3", 3);
		writer.apply(changes(List.of("a", "new", "b", "c"), false, List.of(tab("new", null, 0, 9)), Map.of()), List.of());
		assertEquals("a,new,b,c", store.get("banktags.tagtabs"));

		// "late" was made in game since, after "b"
		store.put("banktags.tagtabs", "a,new,b,late,c");
		BankTagWriter.Outcome moved = writer.apply(changes(List.of("c", "b", "a", "new"), true, List.of(), Map.of()), List.of());
		assertTrue(moved.isReordered());
		assertEquals("c,b,late,a,new", store.get("banktags.tagtabs"));
	}

	@Test
	public void keepsTagsTheWebNeverSawAndPlacesThemBelowTheDesign()
	{
		apply(tab("toa", null, 0, 100, 1, 300));
		String rev = sync("toa");
		store.put("banktags.item_555", "toa");
		String now = writer.readCurrentTabs(List.of()).get(0).getRev();
		assertNotEquals(rev, now);

		apply(tab("toa", now, 0, 100, 10, 200));

		assertEquals("100,-1,-1,-1,-1,-1,-1,-1,-1,-1,200,-1,-1,-1,-1,-1,555", store.get("banktags.layout_toa"));
		assertEquals("toa", store.get("banktags.item_555"));
		assertNull(store.get("banktags.item_300"));
	}

	@Test
	public void removingEveryDoseAlsoDropsTheTagForAllDoses()
	{
		int allDoses = -ItemVariationMapping.map(3024);
		playersTab("pots", "3024,7", 7);
		store.put("banktags.item_" + allDoses, "pots");
		String rev = sync("pots", 3024, 3026, 7);

		// Still shown as another dose: the tag stays
		apply(tab("pots", rev, 0, 3026, 1, 7));
		assertEquals("pots", store.get("banktags.item_" + allDoses));

		apply(tab("pots", sync("pots", 3024, 3026, 7), 1, 7));
		assertNull(store.get("banktags.item_" + allDoses));
		assertEquals(Map.of(1, 7), writer.readCurrentTabs(List.of(3024, 3026, 7)).get(0).getSlotToItemId());
	}

	@Test
	public void whatWasAppliedReadsBackTheSame()
	{
		LayoutTab design = tab("toa", null, 0, 100, 9, 3024, 17, 200);
		apply(design);
		assertEquals(design.getSlotToItemId(), writer.readCurrentTabs(List.of(3026, 200)).get(0).getSlotToItemId());
	}

	@Test
	public void undoReturnsEverythingToHowItWas() throws Exception
	{
		playersTab("old", "7,-1,8", 7, 8);
		store.put("banktaglayouts.layout_old", "7:0");
		store.put("bankmaxxingbridge.pairCode", "ABC123");
		String rev = sync("old", 7, 8);
		Map<String, String> before = new LinkedHashMap<>(store);
		BackupManager backups = backups(folder.newFolder());

		backups.createBackup();
		writer.apply(changes(List.of("toa"), false, List.of(tab("toa", null, 0, 100)), Map.of("old", rev)), List.of(7, 8));
		assertEquals("toa", store.get("banktags.tagtabs"));
		backups.restore(backups.latestBackup().get());

		before.put("banktags.useTabs", store.get("banktags.useTabs"));
		assertEquals(before, store);
		// The replaced state is offered too, without becoming the one that undo goes back to
		List<BackupManager.Backup> recent = backups.recentBackups(10);
		assertEquals(2, recent.size());
		assertTrue(recent.get(0).getLabel(), recent.get(0).getLabel().endsWith("(1 tab, before a restore)"));
		assertTrue(backups.latestBackup().get().getFile().getFileName().toString().startsWith("backup-"));
	}

	@Test
	public void listsTheNewestBackupsOfThisProfileFromBothFolders() throws Exception
	{
		File dir = folder.newFolder("07bank-backups");
		File oldDir = folder.newFolder("bankmaxxing-backups");
		write(oldDir, "backup-20200101-000000.json", "{\"banktags.tagtabs\":\"old\"}");
		write(dir, "backup-20210101-000000-000.json", "{\"profile\":\"99\",\"banktags.tagtabs\":\"x\"}");
		write(dir, "backup-20210102-000000-000.json", "not json");
		BackupManager backups = backups(dir, oldDir);

		assertEquals("1 Jan 2020, 00:00:00 (1 tab)", backups.recentBackups(10).get(0).getLabel());
		assertEquals(1, backups.recentBackups(10).size());
		backups.restore(backups.latestBackup().get());
		assertEquals("old", store.get("banktags.tagtabs"));

		Path newer = backups.createBackup();
		assertEquals(dir.toPath(), newer.getParent());
		assertEquals(newer, backups.latestBackup().get().getFile());
		assertEquals(1, backups.recentBackups(1).size());
	}

	private BackupManager backups(File dir, File... older)
	{
		return new BackupManager(configManager, new Gson(), dir.toPath(),
			Arrays.stream(older).map(File::toPath).toArray(Path[]::new));
	}

	private static void write(File dir, String name, String text) throws Exception
	{
		Files.write(dir.toPath().resolve(name), text.getBytes(StandardCharsets.UTF_8));
	}

	private void playersTab(String name, String layout, int... items)
	{
		String tabs = store.get("banktags.tagtabs");
		store.put("banktags.tagtabs", tabs == null ? name : tabs + "," + name);
		if (layout != null)
		{
			store.put("banktags.layout_" + name, layout);
		}
		for (int item : items)
		{
			store.put("banktags.item_" + item, name);
		}
	}

	/** Syncs all tabs and returns the fingerprint of one. */
	private String sync(String name, Integer... bank)
	{
		List<LayoutTab> tabs = writer.readCurrentTabs(List.of(bank));
		writer.markSynced(tabs);
		return tabs.stream().filter(t -> t.getId().equals(name)).findFirst().get().getRev();
	}

	private BankTagWriter.Outcome apply(LayoutTab tab)
	{
		return writer.apply(changes(tab), List.of());
	}

	private static TabChanges changes(LayoutTab tab)
	{
		return changes(List.of(tab.getId()), false, List.of(tab), Map.of());
	}

	private static TabChanges changes(List<String> order, boolean reordered, List<LayoutTab> upsert, Map<String, String> remove)
	{
		return new TabChanges("now", order, reordered, upsert, remove);
	}

	/** Pairs of slot and item id. */
	private static LayoutTab tab(String id, String rev, int... slotAndItem)
	{
		Map<Integer, Integer> slots = new LinkedHashMap<>();
		for (int i = 0; i < slotAndItem.length; i += 2)
		{
			slots.put(slotAndItem[i], slotAndItem[i + 1]);
		}
		return new LayoutTab(id, id, slotAndItem[1], slots, rev);
	}

	private Layout runeLiteLayout(String tag) throws Exception
	{
		LayoutManager layoutManager = mock(LayoutManager.class, CALLS_REAL_METHODS);
		Field field = LayoutManager.class.getDeclaredField("configManager");
		field.setAccessible(true);
		field.set(layoutManager, configManager);
		return layoutManager.loadLayout(tag);
	}

	@SuppressWarnings("unchecked")
	private Collection<String> runeLiteTags(int itemId) throws Exception
	{
		ItemManager itemManager = mock(ItemManager.class);
		when(itemManager.canonicalize(anyInt())).thenAnswer(i -> i.getArgument(0));
		Constructor<TagManager> constructor = TagManager.class.getDeclaredConstructor(ItemManager.class, ConfigManager.class);
		constructor.setAccessible(true);
		Method getTags = TagManager.class.getDeclaredMethod("getTags", int.class, boolean.class);
		getTags.setAccessible(true);
		return new ArrayList<>((Collection<String>) getTags.invoke(constructor.newInstance(itemManager, configManager), itemId, false));
	}
}
