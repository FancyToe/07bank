package com.bankmaxxing.model;

import java.util.Map;
import lombok.Value;

@Value
public class LayoutTab
{
	/** The tab's name in RuneLite. */
	String id;
	String title;
	int iconId;
	Map<Integer, Integer> slotToItemId;
	/**
	 * Fingerprint of the in-game tab. On a tab from 07bank, the in-game version it was
	 * edited from, or null for a new tab.
	 */
	String rev;
}
