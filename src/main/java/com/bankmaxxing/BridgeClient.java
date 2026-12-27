package com.bankmaxxing;

import com.bankmaxxing.model.BankItem;
import com.bankmaxxing.model.LayoutTab;
import com.bankmaxxing.model.TabChanges;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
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
 * Minimal HTTP bridge client talking exclusively to the 07bank pair-code endpoints.
 * Sends ONLY item IDs, item names, quantities, bank tag tabs and a random ID that tells the player's
 * accounts apart, on explicit user action (never the RSN or RuneLite's account hash).
 */
public class BridgeClient
{
	private static final MediaType JSON_TYPE = MediaType.parse("application/json; charset=utf-8");
	private static final Pattern INVALID_TAG_CHARS = Pattern.compile("[^a-z0-9_\\- ]");
	private static final int MAX_SLOT_INDEX = 799;
	/** Long enough that a code, which is all it takes to see a bank, cannot be guessed. */
	private static final int CODE_LENGTH = 12;

	private final OkHttpClient httpClient;
	private final Gson gson;

	public BridgeClient(OkHttpClient httpClient, Gson gson)
	{
		this.httpClient = httpClient;
		this.gson = gson;
	}

	@Value
	public static class SyncResult
	{
		int items;
		/** Whether 07bank is already open in a browser with this code. */
		boolean pageOpen;
	}

	/** What an apply did, reported with the sync that follows it. */
	@Value
	public static class Applied
	{
		String stagedAt;
		List<String> tabNames;
	}

	@Value
	public static class PullResult
	{
		/** Null when nothing is waiting for this account. */
		TabChanges changes;
		/** Whether changes are waiting for another of the player's accounts. */
		boolean otherAccount;
	}

	/** The pair code is unknown to 07bank or has expired, so a new one is needed. */
	public static class UnknownCodeException extends IOException
	{
		UnknownCodeException(String message)
		{
			super(message);
		}
	}

	public static String normalizePairCode(String raw)
	{
		if (raw == null)
		{
			return "";
		}
		String cleaned = raw.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
		return cleaned.length() > CODE_LENGTH ? cleaned.substring(0, CODE_LENGTH) : cleaned;
	}

	/** False for no code, and for the shorter ones of earlier versions. */
	public static boolean isPairCode(String raw)
	{
		return normalizePairCode(raw).length() == CODE_LENGTH;
	}

	/** The code as shown to the player: ABCD-EFGH-JKLM. */
	public static String formatPairCode(String raw)
	{
		return normalizePairCode(raw).replaceAll("(.{4})(?=.)", "$1-");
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

	/** Address that opens 07bank connected to this client. The part after # is not sent to the server. */
	public static String connectUrl(String studioUrl, String code)
	{
		return sanitizeBaseUrl(studioUrl) + "/#connect=" + normalizePairCode(code);
	}

	public String createCode(String studioUrl) throws IOException
	{
		JsonObject reply = send(new Request.Builder()
			.url(sanitizeBaseUrl(studioUrl) + "/api/bridge/create")
			.post(RequestBody.create(JSON_TYPE, "{\"codeLength\":" + CODE_LENGTH + "}"))
			.build(), "Could not connect");
		String code = normalizePairCode(getOptionalString(reply, "code", ""));
		if (!isPairCode(code))
		{
			throw new IOException("07bank did not return a connection code. Try again.");
		}
		return code;
	}

	/**
	 * @param tabs null when they could not be read, so 07bank keeps those of the last sync
	 * @param applied null unless this sync follows an apply
	 */
	public SyncResult syncBank(String studioUrl, String code, String accountId, List<BankItem> bankItems,
		List<LayoutTab> tabs, Applied applied) throws IOException
	{
		JsonObject reply = send(new Request.Builder()
			.url(sanitizeBaseUrl(studioUrl) + "/api/bridge/sync-bank")
			.post(RequestBody.create(JSON_TYPE, gson.toJson(buildSyncBankPayload(code, accountId, bankItems, tabs, applied))))
			.build(), "Sync failed");
		return new SyncResult(getOptionalInt(reply, "syncedItems", bankItems.size()), getOptionalBoolean(reply, "pageOpen", false));
	}

	private JsonObject send(Request request, String failure) throws IOException
	{
		try (Response resp = httpClient.newCall(request).execute())
		{
			String body = resp.body() != null ? resp.body().string() : "";
			if (!resp.isSuccessful())
			{
				String message = extractError(body, failure + " (HTTP " + resp.code() + ")");
				throw resp.code() == 404 || resp.code() == 410 ? new UnknownCodeException(message) : new IOException(message);
			}
			JsonObject reply = parseReply(body);
			if (reply == null)
			{
				throw new IOException(failure + ": 07bank sent an answer the plugin can't read.");
			}
			return reply;
		}
	}

	private JsonObject parseReply(String body)
	{
		try
		{
			return gson.fromJson(body, JsonObject.class);
		}
		catch (JsonParseException ex)
		{
			return null;
		}
	}

	static JsonObject buildSyncBankPayload(String code, String accountId, List<BankItem> bankItems,
		List<LayoutTab> existingTabs, Applied applied)
	{
		JsonObject payload = new JsonObject();
		payload.addProperty("code", code);
		payload.addProperty("accountId", accountId);
		if (applied != null)
		{
			payload.addProperty("appliedStage", applied.getStagedAt());
			JsonArray names = new JsonArray();
			applied.getTabNames().forEach(names::add);
			payload.add("applied", names);
		}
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
				t.addProperty("rev", tab.getRev());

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

	/** The changes waiting on 07bank for this account. */
	public PullResult pullChanges(String studioUrl, String code, String accountId) throws IOException
	{
		return parsePull(send(new Request.Builder()
			.url(sanitizeBaseUrl(studioUrl) + "/api/bridge/pull-layout?code=" + code + "&account=" + accountId)
			.get()
			.build(), "Could not fetch the changes"));
	}

	static PullResult parsePull(JsonObject root)
	{
		if (!getOptionalBoolean(root, "pending", false))
		{
			return new PullResult(null, getOptionalBoolean(root, "otherAccount", false));
		}

		List<String> order = new ArrayList<>();
		for (JsonElement el : getArray(root, "order"))
		{
			if (el.isJsonPrimitive())
			{
				order.add(el.getAsString());
			}
		}

		List<LayoutTab> upsert = new ArrayList<>();
		Set<String> seen = new HashSet<>();
		for (JsonElement el : getArray(root, "upsert"))
		{
			LayoutTab tab = el.isJsonObject() ? parseTab(el.getAsJsonObject()) : null;
			if (tab != null && seen.add(tab.getId()))
			{
				upsert.add(tab);
			}
		}

		Map<String, String> remove = new LinkedHashMap<>();
		for (JsonElement el : getArray(root, "remove"))
		{
			if (el.isJsonObject())
			{
				String name = getOptionalString(el.getAsJsonObject(), "name", "");
				if (!name.isEmpty())
				{
					remove.put(name, getOptionalString(el.getAsJsonObject(), "base", null));
				}
			}
		}
		return new PullResult(new TabChanges(getOptionalString(root, "stagedAt", ""), order,
			getOptionalBoolean(root, "reordered", false), upsert, remove), false);
	}

	/** @return null when the tab has no usable name or slots */
	private static LayoutTab parseTab(JsonObject tabObj)
	{
		String base = getOptionalString(tabObj, "base", null);
		String rawName = getOptionalString(tabObj, "name", "");
		// The name of an existing tab is only used to find it. A new one is written, so it is cleaned.
		String name = base == null ? sanitizeTagId(rawName) : rawName;
		Map<Integer, Integer> slotToItem = new LinkedHashMap<>();
		for (JsonElement pairEl : getArray(tabObj, "slots"))
		{
			if (!pairEl.isJsonArray() || pairEl.getAsJsonArray().size() < 2)
			{
				continue;
			}
			int itemId = getElementInt(pairEl.getAsJsonArray().get(0), -1);
			int slot = getElementInt(pairEl.getAsJsonArray().get(1), -1);
			if (itemId > 0 && slot >= 0 && slot <= MAX_SLOT_INDEX)
			{
				slotToItem.putIfAbsent(slot, itemId);
			}
		}
		if (name.isEmpty() || slotToItem.isEmpty())
		{
			return null;
		}
		int iconId = getOptionalInt(tabObj, "icon", 0);
		return new LayoutTab(name, getOptionalString(tabObj, "title", name),
			iconId > 0 ? iconId : slotToItem.values().iterator().next(), slotToItem, base);
	}

	private static JsonArray getArray(JsonObject obj, String key)
	{
		return obj.has(key) && obj.get(key).isJsonArray() ? obj.getAsJsonArray(key) : new JsonArray();
	}

	public static String sanitizeTagId(String raw)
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
