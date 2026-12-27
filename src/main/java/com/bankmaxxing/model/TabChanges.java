package com.bankmaxxing.model;

import java.util.List;
import java.util.Map;
import lombok.Value;

/** The changes to tag tabs that are waiting on 07bank for one account. */
@Value
public class TabChanges
{
	String stagedAt;
	/** Names of all tabs in the order 07bank shows them. */
	List<String> order;
	/** Whether the player moved tabs on 07bank. If not, the in-game order stays. */
	boolean reordered;
	/** New and edited tabs. */
	List<LayoutTab> upsert;
	/** Name of each tab to delete, with the fingerprint of the version 07bank last saw. */
	Map<String, String> remove;
}
