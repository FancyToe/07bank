package com.banktagarchitect.llm;

import com.banktagarchitect.model.ArchitectPlan;
import com.banktagarchitect.model.BankItem;
import com.banktagarchitect.model.LayoutTab;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonSyntaxException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class LayoutValidator
{
	private static final Pattern JSON_FENCE = Pattern.compile("```(?:json)?\\s*(\\{.*?})\\s*```", Pattern.DOTALL);
	private static final Pattern INVALID_TAG_CHARS = Pattern.compile("[^a-z0-9_\\- ]");

	private final Gson gson;

	public LayoutValidator(Gson gson)
	{
		this.gson = gson;
	}

	public ArchitectPlan parseAndValidate(String rawResponse, List<BankItem> ownedBankItems)
	{
		if (rawResponse == null || rawResponse.trim().isEmpty())
		{
			throw new IllegalArgumentException("LLM returned an empty response.");
		}

		String jsonText = extractJsonObject(rawResponse);
		JsonObject root;
		try
		{
			JsonElement parsed = new JsonParser().parse(jsonText);
			if (!parsed.isJsonObject())
			{
				throw new IllegalArgumentException("Expected top-level JSON object with a 'tabs' array.");
			}
			root = parsed.getAsJsonObject();
		}
		catch (JsonSyntaxException ex)
		{
			throw new IllegalArgumentException("LLM response was not valid JSON: " + ex.getMessage(), ex);
		}

		if (!root.has("tabs") || !root.get("tabs").isJsonArray())
		{
			throw new IllegalArgumentException("JSON response is missing a 'tabs' array.");
		}

		Set<Integer> ownedIds = new HashSet<>();
		for (BankItem item : ownedBankItems)
		{
			ownedIds.add(item.getId());
		}

		List<LayoutTab> validatedTabs = new ArrayList<>();
		List<String> warnings = new ArrayList<>();
		Set<Integer> coveredItems = new HashSet<>();
		Set<String> seenTabIds = new HashSet<>();

		JsonArray tabsArray = root.getAsJsonArray("tabs");
		for (JsonElement elem : tabsArray)
		{
			if (!elem.isJsonObject())
			{
				continue;
			}
			JsonObject tabObj = elem.getAsJsonObject();
			String rawId = tabObj.has("id") ? tabObj.get("id").getAsString() : "tab";
			String tabId = sanitizeTagId(rawId);
			if (tabId.isEmpty())
			{
				tabId = "tab_" + (validatedTabs.size() + 1);
			}
			if (!seenTabIds.add(tabId))
			{
				warnings.add("Duplicate tab ID '" + tabId + "' skipped.");
				continue;
			}

			String title = tabObj.has("title") ? tabObj.get("title").getAsString() : tabId;
			int requestedIcon = tabObj.has("icon") ? tabObj.get("icon").getAsInt() : -1;

			Map<Integer, Integer> slotToItem = new LinkedHashMap<>();
			int firstValidItem = -1;

			if (tabObj.has("slots") && tabObj.get("slots").isJsonArray())
			{
				for (JsonElement slotElem : tabObj.getAsJsonArray("slots"))
				{
					if (!slotElem.isJsonArray())
					{
						continue;
					}
					JsonArray pair = slotElem.getAsJsonArray();
					if (pair.size() < 2)
					{
						continue;
					}
					int itemId = pair.get(0).getAsInt();
					int slot = pair.get(1).getAsInt();

					if (slot < 0)
					{
						warnings.add("Tab '" + tabId + "': skipped negative slot " + slot);
						continue;
					}
					if (!ownedIds.isEmpty() && !ownedIds.contains(itemId))
					{
						warnings.add("Tab '" + tabId + "': filtered unowned item ID " + itemId);
						continue;
					}
					if (slotToItem.containsKey(slot))
					{
						warnings.add("Tab '" + tabId + "': slot collision at " + slot + " (kept first item)");
						continue;
					}

					slotToItem.put(slot, itemId);
					coveredItems.add(itemId);
					if (firstValidItem == -1)
					{
						firstValidItem = itemId;
					}
				}
			}

			if (slotToItem.isEmpty())
			{
				warnings.add("Tab '" + tabId + "' had no valid owned items and was skipped.");
				continue;
			}

			int iconId = (requestedIcon > 0 && (ownedIds.isEmpty() || ownedIds.contains(requestedIcon)))
				? requestedIcon
				: firstValidItem;

			validatedTabs.add(new LayoutTab(tabId, title, iconId, slotToItem));
		}

		if (validatedTabs.isEmpty())
		{
			throw new IllegalArgumentException("No valid tabs remained after validating against your bank.");
		}

		return new ArchitectPlan(validatedTabs, warnings, coveredItems.size(), ownedIds.size());
	}

	static String extractJsonObject(String raw)
	{
		Matcher m = JSON_FENCE.matcher(raw);
		if (m.find())
		{
			return m.group(1).trim();
		}
		int firstBrace = raw.indexOf('{');
		int lastBrace = raw.lastIndexOf('}');
		if (firstBrace >= 0 && lastBrace > firstBrace)
		{
			return raw.substring(firstBrace, lastBrace + 1).trim();
		}
		return raw.trim();
	}

	static String sanitizeTagId(String raw)
	{
		if (raw == null)
		{
			return "";
		}
		String lower = raw.trim().toLowerCase(Locale.ROOT);
		return INVALID_TAG_CHARS.matcher(lower).replaceAll("").replace(' ', '_');
	}
}
