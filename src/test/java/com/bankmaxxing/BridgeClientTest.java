package com.bankmaxxing;

import com.bankmaxxing.model.LayoutTab;
import com.google.gson.Gson;
import org.junit.Test;
import static org.junit.Assert.*;

public class BridgeClientTest
{
	private final Gson gson = new Gson();

	@Test
	public void normalizesPairCodeFormats()
	{
		assertEquals("HLBHMA", BridgeClient.normalizePairCode("hlb-hma"));
		assertEquals("ABC123", BridgeClient.normalizePairCode("  abc 123  "));
		assertEquals("ABCDEF", BridgeClient.normalizePairCode("abcdef999"));
		assertEquals("", BridgeClient.normalizePairCode(null));
	}

	@Test
	public void sanitizesStudioUrl()
	{
		assertEquals(BankMaxxingBridgeConfig.DEFAULT_STUDIO_URL, BridgeClient.sanitizeBaseUrl(""));
		assertEquals("https://example.com", BridgeClient.sanitizeBaseUrl("https://example.com///"));
		assertEquals("http://localhost:8080", BridgeClient.sanitizeBaseUrl("http://localhost:8080/"));
		assertEquals(BankMaxxingBridgeConfig.DEFAULT_STUDIO_URL, BridgeClient.sanitizeBaseUrl("07bank.app"));
		assertEquals(BankMaxxingBridgeConfig.DEFAULT_STUDIO_URL, BridgeClient.sanitizeBaseUrl("javascript:alert(1)"));
	}

	@Test
	public void parsesValidPulledLayoutAndDropsInvalidSlots()
	{
		String json = "{"
			+ "\"hasPendingLayout\": true,"
			+ "\"planTitle\": \"Ironman PvM\","
			+ "\"tabs\": ["
			+ "  {\"id\": \"ToA!\", \"title\": \"ToA\", \"icon\": 26219, \"slots\": [[27717, 1], [26219, 4], [12954, 4], [999, -1], [888, 9999]]}"
			+ "]"
			+ "}";

		BridgeClient.PulledLayout pulled = BridgeClient.parsePulledLayout(gson, json);
		assertTrue(pulled.isHasPendingLayout());
		assertEquals("Ironman PvM", pulled.getPlanTitle());
		assertEquals(1, pulled.getTabs().size());

		LayoutTab toa = pulled.getTabs().get(0);
		assertEquals("toa", toa.getId());
		assertEquals(26219, toa.getIconId());
		assertEquals(2, toa.getSlotToItemId().size());
		assertEquals(Integer.valueOf(27717), toa.getSlotToItemId().get(1));
		assertEquals(Integer.valueOf(26219), toa.getSlotToItemId().get(4));
	}

	@Test
	public void handlesNullFieldsFallbackTagIdAndDuplicateTagIds()
	{
		String json = "{"
			+ "\"hasPendingLayout\": true,"
			+ "\"planTitle\": null,"
			+ "\"tabs\": ["
			+ "  {\"id\": \"!!!\", \"title\": \"Chambers\", \"icon\": null, \"slots\": [[null, 0], [\"bad\", 1], [20997, 2]]},"
			+ "  {\"id\": \"ToA!\", \"title\": \"ToA\", \"icon\": 26219, \"slots\": [[27717, 0]]},"
			+ "  {\"id\": \"ToA\", \"title\": \"ToA 2\", \"icon\": 26219, \"slots\": [[27717, 1]]}"
			+ "]"
			+ "}";

		BridgeClient.PulledLayout pulled = BridgeClient.parsePulledLayout(gson, json);
		assertTrue(pulled.isHasPendingLayout());
		assertEquals("BankMaxxing Layout", pulled.getPlanTitle());
		assertEquals(3, pulled.getTabs().size());
		assertEquals("chambers", pulled.getTabs().get(0).getId());
		assertEquals(20997, pulled.getTabs().get(0).getIconId());
		assertEquals("toa", pulled.getTabs().get(1).getId());
		assertEquals("toa_2", pulled.getTabs().get(2).getId());
	}

	@Test
	public void handlesNoPendingLayoutCleanly()
	{
		String json = "{\"hasPendingLayout\": false, \"tabs\": []}";
		BridgeClient.PulledLayout pulled = BridgeClient.parsePulledLayout(gson, json);
		assertFalse(pulled.isHasPendingLayout());
		assertTrue(pulled.getTabs().isEmpty());
	}

	@Test
	public void buildsSyncBankPayloadWithOptionalTabs()
	{
		java.util.List<com.bankmaxxing.model.BankItem> items = java.util.Collections.singletonList(
			new com.bankmaxxing.model.BankItem(27717, "Osmumten's fang", 1)
		);

		com.google.gson.JsonObject withoutTabs = BridgeClient.buildSyncBankPayload("ABC123", items, null);
		assertEquals("ABC123", withoutTabs.get("code").getAsString());
		assertEquals(1, withoutTabs.getAsJsonArray("bankItems").size());
		assertFalse(withoutTabs.has("tabs"));

		com.google.gson.JsonObject noTabsInGame = BridgeClient.buildSyncBankPayload("ABC123", items, java.util.Collections.emptyList());
		assertEquals(0, noTabsInGame.getAsJsonArray("tabs").size());

		java.util.Map<Integer, Integer> slots = new java.util.LinkedHashMap<>();
		slots.put(4, 26219);
		slots.put(1, 27717);
		slots.put(900, 999);
		LayoutTab toa = new LayoutTab("toa", "ToA", 26219, slots);

		com.google.gson.JsonObject withTabs = BridgeClient.buildSyncBankPayload("ABC123", items, java.util.Collections.singletonList(toa));
		assertTrue(withTabs.has("tabs"));
		assertEquals(1, withTabs.getAsJsonArray("tabs").size());
		com.google.gson.JsonObject tabObj = withTabs.getAsJsonArray("tabs").get(0).getAsJsonObject();
		assertEquals("toa", tabObj.get("id").getAsString());
		assertEquals("ToA", tabObj.get("title").getAsString());
		assertEquals(26219, tabObj.get("icon").getAsInt());
		assertEquals(2, tabObj.getAsJsonArray("slots").size());
		assertEquals(27717, tabObj.getAsJsonArray("slots").get(0).getAsJsonArray().get(0).getAsInt());
		assertEquals(1, tabObj.getAsJsonArray("slots").get(0).getAsJsonArray().get(1).getAsInt());
		assertEquals(26219, tabObj.getAsJsonArray("slots").get(1).getAsJsonArray().get(0).getAsInt());
		assertEquals(4, tabObj.getAsJsonArray("slots").get(1).getAsJsonArray().get(1).getAsInt());
	}
}
