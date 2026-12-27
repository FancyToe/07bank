package com.bankmaxxing.storage;

import com.bankmaxxing.model.LayoutTab;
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
		writer.applyTabs(List.of(tab("toa", 0, 100, 9, 200, 17, 100)), false);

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
	public void addsBesideThePlayersOwnTabOfTheSameName()
	{
		store.put("banktags.tagtabs", "toa");
		store.put("banktags.icon_toa", "5");
		store.put("banktags.layout_toa", "7,8");
		store.put("banktags.item_7", "toa");

		assertEquals(List.of("toa_2"), writer.applyTabs(List.of(tab("toa", 0, 100)), false));
		assertEquals("7,8", store.get("banktags.layout_toa"));
		assertEquals("5", store.get("banktags.icon_toa"));
		assertEquals("toa", store.get("banktags.item_7"));
		assertEquals("toa_2,toa", store.get("banktags.tagtabs"));

		// The next pull updates our copy instead of adding a third
		assertEquals(List.of("toa_2"), writer.applyTabs(List.of(tab("toa", 0, 101)), false));
		assertEquals("101", store.get("banktags.layout_toa_2"));
		assertEquals("toa_2,toa", store.get("banktags.tagtabs"));
	}

	@Test
	public void updatesASyncedTabInPlace()
	{
		store.put("banktags.tagtabs", "my tab");
		store.put("banktags.layout_my tab", "7,8");
		store.put("banktags.item_7", "my tab");
		store.put("banktags.item_8", "my tab,food");
		writer.markSynced(writer.readCurrentTabs(List.of(7, 8)));
		// Tagged in game after the sync
		store.put("banktags.item_9", "my tab");

		assertEquals(List.of("my tab"), writer.applyTabs(List.of(tab("my_tab", 0, 100, 1, 7)), false));

		assertEquals("my tab", store.get("banktags.tagtabs"));
		assertEquals("my tab", store.get("banktags.item_7"));
		assertEquals("food", store.get("banktags.item_8"));
		assertEquals("100,7,-1,-1,-1,-1,-1,-1,9", store.get("banktags.layout_my tab"));
	}

	@Test
	public void givesTwoPulledTabsWithOneNameDifferentNames()
	{
		assertEquals(List.of("toa", "toa_3", "toa_2"),
			writer.targetNames(List.of(tab("toa", 0, 1), tab("toa", 0, 2), tab("toa_2", 0, 3)), false));
	}

	@Test
	public void untagsDroppedItemsButKeepsThePlayersTags()
	{
		store.put("banktags.item_200", "food");
		writer.applyTabs(List.of(tab("toa", 0, 100, 1, 200, 2, 300)), false);
		// 300 also gets a tag of the player's own
		store.put("banktags.item_300", "toa,teleports");

		writer.applyTabs(List.of(tab("toa", 0, 100)), false);

		assertEquals("toa", store.get("banktags.item_100"));
		assertEquals("food", store.get("banktags.item_200"));
		assertEquals("teleports", store.get("banktags.item_300"));
		assertEquals("100", store.get("banktags.layout_toa"));
	}

	@Test
	public void placesThePlayersExtraItemsBelowTheDesign()
	{
		writer.applyTabs(List.of(tab("toa", 0, 100)), false);
		store.put("banktags.item_555", "toa");

		writer.applyTabs(List.of(tab("toa", 0, 100, 10, 200)), false);

		assertEquals("100,-1,-1,-1,-1,-1,-1,-1,-1,-1,200,-1,-1,-1,-1,-1,555", store.get("banktags.layout_toa"));
		assertEquals("toa", store.get("banktags.item_555"));
	}

	@Test
	public void doesNotOverwriteATabThePlayerRemadeUnderOurName()
	{
		writer.applyTabs(List.of(tab("toa", 0, 100)), false);
		store.remove("banktags.tagtabs");
		store.remove("banktags.layout_toa");
		writer.forgetRemovedTabs();
		store.put("banktags.tagtabs", "toa");

		assertEquals(List.of("toa_2"), writer.targetNames(List.of(tab("toa", 0, 100)), false));
	}

	@Test
	public void replaceModeDeletesTabsButKeepsTagsWithoutATab()
	{
		store.put("banktags.tagtabs", "old");
		store.put("banktags.icon_old", "5");
		store.put("banktags.layout_old", "7");
		store.put("banktaglayouts.layout_old", "7:0");
		store.put("banktags.item_7", "old,herbs");
		store.put("banktags.item_-8", "old");

		writer.applyTabs(List.of(tab("toa", 0, 100)), true);

		assertEquals("toa", store.get("banktags.tagtabs"));
		assertEquals("herbs", store.get("banktags.item_7"));
		assertNull(store.get("banktags.item_-8"));
		assertNull(store.get("banktags.layout_old"));
		assertNull(store.get("banktags.icon_old"));
		assertNull(store.get("banktaglayouts.layout_old"));
	}

	@Test
	public void restoreReturnsEverythingToHowItWas() throws Exception
	{
		store.put("banktags.tagtabs", "old");
		store.put("banktags.icon_old", "5");
		store.put("banktags.layout_old", "7,-1,8");
		store.put("banktags.item_7", "old");
		store.put("banktaglayouts.layout_old", "7:0");
		store.put("bankmaxxingbridge.pairCode", "ABC123");
		Map<String, String> before = new LinkedHashMap<>(store);
		File dir = folder.newFolder();
		BackupManager backups = new BackupManager(configManager, new Gson(), dir.toPath());

		backups.createBackup();
		writer.applyTabs(List.of(tab("toa", 0, 100)), true);
		assertTrue(backups.restoreLatestBackup().isPresent());

		before.put("banktags.useTabs", store.get("banktags.useTabs"));
		assertEquals(before, store);
		// The replaced state is saved too, without becoming the latest backup
		assertTrue(Arrays.stream(dir.list()).anyMatch(f -> f.startsWith("before-restore-")));
		assertTrue(backups.latestBackup().get().getFileName().toString().startsWith("backup-"));
	}

	@Test
	public void findsBackupsMadeUnderTheOldNameAndPrefersNewerOnes() throws Exception
	{
		File dir = folder.newFolder("07bank-backups");
		File oldDir = folder.newFolder("bankmaxxing-backups");
		Files.write(oldDir.toPath().resolve("backup-20200101-000000.json"),
			"{\"banktags.tagtabs\":\"old\"}".getBytes(StandardCharsets.UTF_8));
		BackupManager backups = new BackupManager(configManager, new Gson(), dir.toPath(), oldDir.toPath());

		assertTrue(backups.restoreLatestBackup().isPresent());
		assertEquals("old", store.get("banktags.tagtabs"));

		Path newer = backups.createBackup();
		assertEquals(dir.toPath(), newer.getParent());
		assertEquals(newer, backups.latestBackup().get());
	}

	/** Pairs of slot and item id. */
	private static LayoutTab tab(String id, int... slotAndItem)
	{
		Map<Integer, Integer> slots = new LinkedHashMap<>();
		for (int i = 0; i < slotAndItem.length; i += 2)
		{
			slots.put(slotAndItem[i], slotAndItem[i + 1]);
		}
		return new LayoutTab(id, id, slotAndItem[1], slots);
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
