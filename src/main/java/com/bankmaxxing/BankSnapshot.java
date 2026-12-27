package com.bankmaxxing;

import com.bankmaxxing.model.BankItem;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.runelite.api.Item;
import net.runelite.api.ItemComposition;
import net.runelite.api.ItemContainer;
import net.runelite.client.game.ItemManager;

/** Turns item containers into the id, name and quantity list that goes to the studio. */
final class BankSnapshot
{
	private BankSnapshot()
	{
	}

	/**
	 * @return {@code items} plus everything in {@code containers}, one entry per item.
	 * Noted items and other variants RuneLite treats as the same item are counted together.
	 * Containers that are not loaded may be null.
	 */
	static List<BankItem> add(ItemManager itemManager, List<BankItem> items, ItemContainer... containers)
	{
		Map<Integer, BankItem> unique = new LinkedHashMap<>();
		for (BankItem item : items)
		{
			unique.put(item.getId(), item);
		}
		for (ItemContainer container : containers)
		{
			if (container == null)
			{
				continue;
			}
			for (Item item : container.getItems())
			{
				int rawId = item.getId();
				int qty = item.getQuantity();
				if (rawId <= 0 || qty <= 0)
				{
					continue;
				}
				int canonicalId = itemManager.canonicalize(rawId);
				ItemComposition comp = itemManager.getItemComposition(canonicalId);
				String name = comp != null && comp.getName() != null ? comp.getName() : ("Item #" + canonicalId);
				if ("null".equalsIgnoreCase(name) || "Bank filler".equalsIgnoreCase(name))
				{
					continue;
				}
				BankItem prev = unique.get(canonicalId);
				int total = prev == null ? qty : prev.getQuantity() + qty;
				unique.put(canonicalId, new BankItem(canonicalId, name, total));
			}
		}
		return Collections.unmodifiableList(new ArrayList<>(unique.values()));
	}
}
