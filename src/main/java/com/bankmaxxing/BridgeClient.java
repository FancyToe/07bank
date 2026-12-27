package com.bankmaxxing;

import com.bankmaxxing.model.BankItem;
import com.bankmaxxing.model.LayoutTab;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import lombok.Value;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * Minimal HTTP bridge client talking exclusively to the BankMaxxing Studio pair-code endpoints.
 * Sends ONLY item IDs, item names, and quantities on explicit user action (never RSN or account info).
 */
public class BridgeClient
{
	private static final MediaType JSON_TYPE = MediaType.parse("application/json; charset=utf-8");
	private static final Pattern INVALID_TAG_CHARS = Pattern.compile("[^a-z0-9_\\- ]");
	private static final Gson PARSER_GSON = new Gson();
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
		return trimmed;
	}

	public int syncBank(String studioUrl, String rawPairCode, List<BankItem> bankItems) throws IOException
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
			return obj != null && obj.has("syncedItems") ? obj.get("syncedItems").getAsInt() : bankItems.size();
		}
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
			return parsePulledLayout(body);
		}
	}

	static PulledLayout parsePulledLayout(String json)
	{
		JsonObject root = PARSER_GSON.fromJson(json, JsonObject.class);
		if (root == null)
		{
			return new PulledLayout(false, "BankMaxxing Layout", new ArrayList<>());
		}
		boolean hasPending = root.has("hasPendingLayout") && root.get("hasPendingLayout").getAsBoolean();
		String planTitle = root.has("planTitle") && !root.get("planTitle").isJsonNull()
			? root.get("planTitle").getAsString()
			: "BankMaxxing Layout";

		List<LayoutTab> tabs = new ArrayList<>();
		if (root.has("tabs") && root.get("tabs").isJsonArray())
		{
			for (JsonElement el : root.getAsJsonArray("tabs"))
			{
				if (!el.isJsonObject())
				{
					continue;
				}
				JsonObject tabObj = el.getAsJsonObject();
				String rawId = tabObj.has("id") ? tabObj.get("id").getAsString() : "";
				String title = tabObj.has("title") ? tabObj.get("title").getAsString() : rawId;
				String tid = sanitizeTagId(rawId.isEmpty() ? title : rawId);
				if (tid.isEmpty())
				{
					continue;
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
						int itemId = pair.get(0).getAsInt();
						int slot = pair.get(1).getAsInt();
						if (itemId > 0 && slot >= 0 && slot <= MAX_SLOT_INDEX && !slotToItem.containsKey(slot))
						{
							slotToItem.put(slot, itemId);
						}
					}
				}
				if (slotToItem.isEmpty())
				{
					continue;
				}

				int iconId = tabObj.has("icon") ? tabObj.get("icon").getAsInt() : 0;
				if (iconId <= 0)
				{
					iconId = slotToItem.values().iterator().next();
				}
				tabs.add(new LayoutTab(tid, title, iconId, slotToItem));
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

	private static String extractError(String body, String fallback)
	{
		try
		{
			JsonObject obj = PARSER_GSON.fromJson(body, JsonObject.class);
			if (obj != null && obj.has("error") && !obj.get("error").isJsonNull())
			{
				return obj.get("error").getAsString();
			}
		}
		catch (Exception ignored)
		{
		}
		return fallback;
	}
}
