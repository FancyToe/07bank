package com.banktagarchitect.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.Value;

@Value
public class LayoutTab
{
	String id;
	String title;
	int iconId;
	/**
	 * Map of 0-indexed 8-column bank grid slot -> OSRS item ID.
	 */
	Map<Integer, Integer> slotToItemId;

	public LayoutTab(String id, String title, int iconId, Map<Integer, Integer> slotToItemId)
	{
		this.id = id;
		this.title = title;
		this.iconId = iconId;
		this.slotToItemId = Collections.unmodifiableMap(new LinkedHashMap<>(slotToItemId));
	}
}
