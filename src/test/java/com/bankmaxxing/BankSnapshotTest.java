package com.bankmaxxing;

import com.bankmaxxing.model.BankItem;
import java.util.List;
import net.runelite.api.Item;
import net.runelite.api.ItemComposition;
import net.runelite.api.ItemContainer;
import net.runelite.client.game.ItemManager;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class BankSnapshotTest
{
	private static final int WHIP = 4151;
	private static final int NOTED_WHIP = 4152;
	private static final int BOW = 29591;

	private final ItemManager itemManager = mock(ItemManager.class);

	@Before
	public void setUp()
	{
		when(itemManager.canonicalize(anyInt()))
			.thenAnswer(i -> i.<Integer>getArgument(0) == NOTED_WHIP ? WHIP : i.<Integer>getArgument(0));
		ItemComposition whip = named("Abyssal whip");
		ItemComposition bow = named("Scorching bow");
		when(itemManager.getItemComposition(WHIP)).thenReturn(whip);
		when(itemManager.getItemComposition(BOW)).thenReturn(bow);
	}

	@Test
	public void addsWornAndCarriedItemsToTheBank()
	{
		List<BankItem> bank = BankSnapshot.add(itemManager, List.of(), container(new Item(WHIP, 1), new Item(-1, 0)));

		List<BankItem> all = BankSnapshot.add(itemManager, bank,
			container(new Item(NOTED_WHIP, 2)), container(new Item(BOW, 1)));

		assertEquals(List.of(new BankItem(WHIP, "Abyssal whip", 3), new BankItem(BOW, "Scorching bow", 1)), all);
		assertEquals("the cached bank is not changed", 1, bank.get(0).getQuantity());
	}

	@Test
	public void skipsContainersThatAreNotLoaded()
	{
		List<BankItem> bank = List.of(new BankItem(WHIP, "Abyssal whip", 1));

		assertEquals(bank, BankSnapshot.add(itemManager, bank, null, null));
	}

	private static ItemContainer container(Item... items)
	{
		ItemContainer container = mock(ItemContainer.class);
		when(container.getItems()).thenReturn(items);
		return container;
	}

	private static ItemComposition named(String name)
	{
		ItemComposition composition = mock(ItemComposition.class);
		when(composition.getName()).thenReturn(name);
		return composition;
	}
}
