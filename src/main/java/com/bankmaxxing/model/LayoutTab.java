package com.bankmaxxing.model;

import java.util.Map;
import lombok.Value;

@Value
public class LayoutTab
{
	String id;
	String title;
	int iconId;
	Map<Integer, Integer> slotToItemId;
}
