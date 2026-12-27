package com.bankmaxxing;

import com.bankmaxxing.model.BankItem;
import com.bankmaxxing.model.LayoutTab;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import lombok.Value;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * Minimal HTTP bridge client talking exclusively to the BankMaxxing Studio pair-code endpoints.
 * Sends ONLY item IDs, item names, quantities and bank tag tabs on explicit user action (never RSN or account info).
 */
public class BridgeClient
{
	private static final MediaType JSON_TYPE = MediaType.parse("application/json; charset=utf-8");
	private static final Pattern INVALID_TAG_CHARS = Pattern.compile("[^a-z0-9_\\- ]");
	private static final int MAX_SLOT_INDEX = 799;

	private final OkHttpClient httpClient;
	private final Gson gson;

	public BridgeClient(OkHttpClient httpClient, Gson gson)
	{
		this.httpClient = httpClient;
		this.gson = gson;
	}

	@Value
	public static class PulledLayout
	{
		boolean hasPendingLayout;
		String planTitle;
		List<LayoutTab> tabs;
	}

	public static String normalizePairCode(String raw)
	{
		if (raw == null)
		{
			return "";
		}
		String cleaned = raw.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
		return cleaned.length() > 6 ? cleaned.substring(0, 6) : cleaned;
	}

	public static String sanitizeBaseUrl(String raw)
	{
		if (raw == null || raw.trim().isEmpty())
		{
			return BankMaxxingBridgeConfig.DEFAULT_STUDIO_URL;
		}
		String trimmed = raw.trim();
		while (trimmed.endsWith("/"))
		{
			trimmed = trimmed.substring(0, trimmed.length() - 1);
		}
		String lower = trimmed.toLowerCase(Locale.ROOT);
		boolean allowedScheme = lower.startsWith("https://")
			|| lower.startsWith("http://localhost")
			|| lower.startsWith("http://127.0.0.1");
		if (!allowedScheme)
		{
			return BankMaxxingBridgeConfig.DEFAULT_STUDIO_URL;
		}
		return trimmed;
	}

	public int syncBank(String studioUrl, String rawPairCode, List<BankItem> bankItems) throws IOException
	{
		return syncBank(studioUrl, rawPairCode, bankItems, null);
	}

	public int syncBank(String studioUrl, String rawPairCode, List<BankItem> bankItems, List<LayoutTab> existingTabs) throws IOException
	{
		String code = normalizePairCode(rawPairCode);
		if (code.length() != 6)
		{
			throw new IOException("Enter your 6-character Pair Code from BankMaxxing Studio first.");
		}
		if (bankItems == null || bankItems.isEmpty())
		{
			throw new IOException("No bank items cached yet. Open your bank in-game first.");
		}

		JsonObject payload = buildSyncBankPayload(code, bankItems, existingTabs);

		String url = sanitizeBaseUrl(studioUrl) + "/api/bridge/sync-bank";
		Request req = new Request.Builder()
			.url(url)
			.post(RequestBody.create(JSON_TYPE, gson.toJson(payload)))
			.build();

		try (Response resp = httpClient.newCall(req).execute())
		{
			String body = resp.body() != null ? resp.body().string() : "";
			if (!resp.isSuccessful())
			{
				throw new IOException(extractError(body, "Sync failed (HTTP " + resp.code() + ")"));
			}
			JsonObject obj = gson.fromJson(body, JsonObject.class);
			return getOptionalInt(obj, "syncedItems", bankItems.size());
		}
	}

	static JsonObject buildSyncBankPayload(String code, List<BankItem> bankItems, List<LayoutTab> existingTabs)
	{
		JsonObject payload = new JsonObject();
		payload.addProperty("code", code);
		JsonArray itemsArr = new JsonArray();
		for (BankItem item : bankItems)
		{
			JsonObject o = new JsonObject();
			o.addProperty("id", item.getId());
			o.addProperty("name", item.getName());
			o.addProperty("quantity", item.getQuantity());
			itemsArr.add(o);
		}
		payload.add("bankItems", itemsArr);

		if (existingTabs != null)
		{
			JsonArray tabsArr = new JsonArray();
			for (LayoutTab tab : existingTabs)
			{
				if (tab == null || tab.getId() == null || tab.getId().trim().isEmpty())
				{
					continue;
				}
				if (tab.getSlotToItemId() == null || tab.getSlotToItemId().isEmpty())
				{
					continue;
				}
				JsonObject t = new JsonObject();
				t.addProperty("id", tab.getId());
				t.addProperty("title", tab.getTitle() != null && !tab.getTitle().trim().isEmpty() ? tab.getTitle() : tab.getId());
				t.addProperty("icon", tab.getIconId());

				JsonArray slotsArr = new JsonArray();
				tab.getSlotToItemId().entrySet().stream()
					.sorted(Map.Entry.comparingByKey())
					.forEach(e ->
					{
						int slot = e.getKey();
						int itemId = e.getValue();
						if (itemId > 0 && slot >= 0 && slot <= MAX_SLOT_INDEX)
						{
							JsonArray pair = new JsonArray();
							pair.add(itemId);
							pair.add(slot);
							slotsArr.add(pair);
						}
					});
				if (slotsArr.size() == 0)
				{
					continue;
				}
				t.add("slots", slotsArr);
				tabsArr.add(t);
			}
			// Sent even when empty, so tabs deleted in game don't linger from an earlier sync
			payload.add("tabs", tabsArr);
		}

		return payload;
	}

	public PulledLayout pullLayout(String studioUrl, String rawPairCode) throws IOException
	{
		String code = normalizePairCode(rawPairCode);
		if (code.length() != 6)
		{
			throw new IOException("Enter your 6-character Pair Code from BankMaxxing Studio first.");
		}

		String url = sanitizeBaseUrl(studioUrl) + "/api/bridge/pull-layout?code=" + code;
		Request req = new Request.Builder().url(url).get().build();

		try (Response resp = httpClient.newCall(req).execute())
		{
			String body = resp.body() != null ? resp.body().string() : "";
			if (!resp.isSuccessful())
			{
				throw new IOException(extractError(body, "Pull failed (HTTP " + resp.code() + ")"));
			}
			return parsePulledLayout(this.gson, body);
		}
	}

	static PulledLayout parsePulledLayout(Gson parser, String json)
	{
		JsonObject root = parser.fromJson(json, JsonObject.class);
		if (root == null)
		{
			return new PulledLayout(false, "BankMaxxing Layout", new ArrayList<>());
		}
		boolean hasPending = getOptionalBoolean(root, "hasPendingLayout", false);
		String planTitle = getOptionalString(root, "planTitle", "BankMaxxing Layout");

		List<LayoutTab> tabs = new ArrayList<>();
		Set<String> seenTabIds = new HashSet<>();
		if (root.has("tabs") && root.get("tabs").isJsonArray())
		{
			for (JsonElement el : root.getAsJsonArray("tabs"))
			{
				if (!el.isJsonObject())
				{
					continue;
				}
				JsonObject tabObj = el.getAsJsonObject();
				String rawId = getOptionalString(tabObj, "id", "");
				String title = getOptionalString(tabObj, "title", rawId);
				String tid = sanitizeTagId(rawId);
				if (tid.isEmpty())
				{
					tid = sanitizeTagId(title);
				}
				if (tid.isEmpty())
				{
					continue;
				}
				String uniqueTid = tid;
				int suffix = 2;
				while (!seenTabIds.add(uniqueTid))
				{
					uniqueTid = tid + "_" + suffix++;
				}

				Map<Integer, Integer> slotToItem = new LinkedHashMap<>();
				if (tabObj.has("slots") && tabObj.get("slots").isJsonArray())
				{
					for (JsonElement pairEl : tabObj.getAsJsonArray("slots"))
					{
						if (!pairEl.isJsonArray())
						{
							continue;
						}
						JsonArray pair = pairEl.getAsJsonArray();
						if (pair.size() < 2)
						{
							continue;
						}
						int itemId = getElementInt(pair.get(0), -1);
						int slot = getElementInt(pair.get(1), -1);
						if (itemId > 0 && slot >= 0 && slot <= MAX_SLOT_INDEX && !slotToItem.containsKey(slot))
						{
							slotToItem.put(slot, itemId);
						}
					}
				}
				if (slotToItem.isEmpty())
				{
					seenTabIds.remove(uniqueTid);
					continue;
				}

				int iconId = getOptionalInt(tabObj, "icon", 0);
				if (iconId <= 0)
				{
					iconId = slotToItem.values().iterator().next();
				}
				tabs.add(new LayoutTab(uniqueTid, title.isEmpty() ? uniqueTid : title, iconId, slotToItem));
			}
		}

		return new PulledLayout(hasPending && !tabs.isEmpty(), planTitle, tabs);
	}

	static String sanitizeTagId(String raw)
	{
		if (raw == null)
		{
			return "";
		}
		return INVALID_TAG_CHARS.matcher(raw.trim().toLowerCase(Locale.ROOT)).replaceAll("").replaceAll("\\s+", "_");
	}

	private String extractError(String body, String fallback)
	{
		try
		{
			JsonObject obj = gson.fromJson(body, JsonObject.class);
			String err = getOptionalString(obj, "error", "");
			if (!err.isEmpty())
			{
				return err;
			}
		}
		catch (Exception ignored)
		{
		}
		return fallback;
	}

	private static String getOptionalString(JsonObject obj, String key, String fallback)
	{
		if (obj == null || !obj.has(key))
		{
			return fallback;
		}
		JsonElement el = obj.get(key);
		if (el == null || !el.isJsonPrimitive())
		{
			return fallback;
		}
		String val = el.getAsString();
		return val != null ? val : fallback;
	}

	private static boolean getOptionalBoolean(JsonObject obj, String key, boolean fallback)
	{
		if (obj == null || !obj.has(key))
		{
			return fallback;
		}
		JsonElement el = obj.get(key);
		if (el == null || !el.isJsonPrimitive())
		{
			return fallback;
		}
		return el.getAsBoolean();
	}

	private static int getOptionalInt(JsonObject obj, String key, int fallback)
	{
		if (obj == null || !obj.has(key))
		{
			return fallback;
		}
		return getElementInt(obj.get(key), fallback);
	}

	private static int getElementInt(JsonElement el, int fallback)
	{
		if (el == null || !el.isJsonPrimitive())
		{
			return fallback;
		}
		try
		{
			return el.getAsInt();
		}
		catch (NumberFormatException | UnsupportedOperationException ex)
		{
			return fallback;
		}
	}
}
