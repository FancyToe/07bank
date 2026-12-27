package com.bankmaxxing.storage;

import com.bankmaxxing.model.LayoutTab;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.runelite.client.config.ConfigManager;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class ReadCurrentTabsTest
{
	private static final int SUPER_RESTORE_4 = 3024;
	private static final int SUPER_RESTORE_3 = 3026;

	private final Map<String, String> store = new LinkedHashMap<>();
	private BankTagWriter writer;

	@Before
	public void setUp()
	{
		ConfigManager configManager = mock(ConfigManager.class);
		when(configManager.getConfiguration(anyString(), anyString()))
			.thenAnswer(i -> store.get(i.getArgument(0) + "." + i.getArgument(1)));
		when(configManager.getConfigurationKeys(anyString()))
			.thenAnswer(i -> store.keySet().stream()
				.filter(k -> k.startsWith(i.<String>getArgument(0)))
				.collect(Collectors.toList()));
		writer = new BankTagWriter(configManager, null);
	}

	@Test
	public void readsRuneLitesBuiltInLayout()
	{
		store.put("banktags.tagtabs", "toa");
		store.put("banktags.icon_toa", "5");
		store.put("banktags.layout_toa", "-1,100,-1,200");
		store.put("banktags.item_100", "toa");
		store.put("banktags.item_200", "toa");
		store.put("banktags.item_300", "toa");

		LayoutTab tab = read(300, 200, 100).get(0);
		assertEquals("toa", tab.getId());
		assertEquals(5, tab.getIconId());
		assertEquals(Map.of(0, 300, 1, 100, 3, 200), tab.getSlotToItemId());
	}

	@Test
	public void readsTheHubPluginsLayoutUnlessThereIsABuiltInOne()
	{
		store.put("banktags.tagtabs", "hub,both");
		store.put("banktaglayouts.layout_hub", "100:9,bad,200:-1,300:x,400:2");
		store.put("banktags.layout_both", "7");
		store.put("banktaglayouts.layout_both", "8:0");

		List<LayoutTab> tabs = read();
		assertEquals(Map.of(9, 100, 2, 400), tabs.get(0).getSlotToItemId());
		assertEquals(Map.of(0, 7), tabs.get(1).getSlotToItemId());
	}

	@Test
	public void tabWithoutALayoutFollowsBankOrder()
	{
		store.put("banktags.tagtabs", "food");
		store.put("banktags.item_100", "food");
		store.put("banktags.item_200", "Food,other");
		store.put("banktags.item_300", "food");

		assertEquals(Map.of(0, 300, 1, 100, 2, 200), read(300, 100).get(0).getSlotToItemId());
	}

	@Test
	public void variationTagsCoverEveryDoseInTheBank()
	{
		int key = -net.runelite.client.game.ItemVariationMapping.map(SUPER_RESTORE_4);
		store.put("banktags.tagtabs", "pots,laidout");
		store.put("banktags.item_" + key, "pots,laidout");
		store.put("banktags.layout_laidout", "-1," + SUPER_RESTORE_4);

		List<LayoutTab> tabs = read(SUPER_RESTORE_4, SUPER_RESTORE_3);
		assertEquals(Map.of(0, SUPER_RESTORE_4, 1, SUPER_RESTORE_3), tabs.get(0).getSlotToItemId());
		assertEquals(Map.of(1, SUPER_RESTORE_4), tabs.get(1).getSlotToItemId());
	}

	@Test
	public void skipsEmptyTabsAndHandlesNone()
	{
		assertEquals(Collections.emptyList(), read());
		store.put("banktags.tagtabs", "empty");
		assertEquals(Collections.emptyList(), read(100));
	}

	private List<LayoutTab> read(Integer... bankOrder)
	{
		return writer.readCurrentTabs(List.of(bankOrder));
	}
}
