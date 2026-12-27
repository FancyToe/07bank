package com.bankmaxxing;

import com.bankmaxxing.model.BankItem;
import com.bankmaxxing.model.LayoutTab;
import com.bankmaxxing.model.TabChanges;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
		assertEquals("ABCDEFGH2345", BridgeClient.normalizePairCode("abcd-efgh-2345-999"));
		assertEquals("", BridgeClient.normalizePairCode(null));
	}

	@Test
	public void replacesTheShortCodesOfEarlierVersions()
	{
		assertFalse(BridgeClient.isPairCode("ABC123"));
		assertFalse(BridgeClient.isPairCode(null));
		assertTrue(BridgeClient.isPairCode("abcd-efgh-2345"));
		assertEquals("ABCD-EFGH-2345", BridgeClient.formatPairCode("abcdefgh2345"));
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
	public void opensThePageConnected()
	{
		assertEquals("https://07bank.app/#connect=HLBHMA", BridgeClient.connectUrl("https://07bank.app/", "hlb-hma"));
	}

	@Test
	public void parsesChangesAndDropsWhatCannotBeApplied()
	{
		BridgeClient.PullResult pulled = parse("{\"pending\":true,\"stagedAt\":\"t1\",\"order\":[\"my tab!\",\"toa\",null],\"reordered\":true,"
			+ "\"upsert\":["
			+ "{\"name\":\"my tab!\",\"base\":\"r1\",\"icon\":26219,\"slots\":[[27717,1],[26219,4],[12954,4],[999,-1],[888,9999],[null,0],[\"bad\",2]]},"
			+ "{\"name\":\"ToA, new\",\"title\":\"ToA\",\"icon\":null,\"base\":null,\"slots\":[[20997,2]]},"
			+ "{\"name\":\"empty\",\"slots\":[]},"
			+ "{\"name\":\"!!!\",\"slots\":[[1,1]]}],"
			+ "\"remove\":[{\"name\":\"old\",\"base\":\"r2\"},{\"name\":\"older\",\"base\":null},{}]}");

		TabChanges changes = pulled.getChanges();
		assertEquals("t1", changes.getStagedAt());
		assertTrue(changes.isReordered());
		assertEquals(List.of("my tab!", "toa"), changes.getOrder());
		assertEquals(2, changes.getUpsert().size());
		LayoutTab edited = changes.getUpsert().get(0);
		assertEquals("my tab!", edited.getId());
		assertEquals("r1", edited.getRev());
		assertEquals(Map.of(1, 27717, 4, 26219), edited.getSlotToItemId());
		LayoutTab added = changes.getUpsert().get(1);
		assertEquals("toa_new", added.getId());
		assertNull(added.getRev());
		assertEquals(20997, added.getIconId());
		assertEquals("r2", changes.getRemove().get("old"));
		assertTrue(changes.getRemove().containsKey("older"));
		assertEquals(2, changes.getRemove().size());
	}

	@Test
	public void saysWhenChangesAreForAnotherAccount()
	{
		assertNull(parse("{\"pending\":false}").getChanges());
		assertFalse(parse("{\"pending\":false}").isOtherAccount());
		assertTrue(parse("{\"pending\":false,\"otherAccount\":true}").isOtherAccount());
	}

	@Test
	public void sendsOnlyItemsTabsAndTheRandomId()
	{
		List<BankItem> items = List.of(new BankItem(27717, "Osmumten's fang", 1));
		JsonObject withoutTabs = BridgeClient.buildSyncBankPayload("ABC123", "abcd1234", items, null, null);
		assertEquals(Set.of("code", "accountId", "bankItems"), withoutTabs.keySet());
		assertEquals(0, BridgeClient.buildSyncBankPayload("ABC123", "abcd1234", items, List.of(), null).getAsJsonArray("tabs").size());

		LayoutTab toa = new LayoutTab("toa", "ToA", 26219, Map.of(4, 26219, 1, 27717, 900, 999), "r1");
		JsonObject payload = BridgeClient.buildSyncBankPayload("ABC123", "abcd1234", items, List.of(toa),
			new BridgeClient.Applied("t1", List.of("toa")));
		assertEquals("r1", payload.getAsJsonArray("tabs").get(0).getAsJsonObject().get("rev").getAsString());
		assertEquals("[[27717,1],[26219,4]]", payload.getAsJsonArray("tabs").get(0).getAsJsonObject().get("slots").toString());
		assertEquals("t1", payload.get("appliedStage").getAsString());
		assertEquals("[\"toa\"]", payload.get("applied").toString());
	}

	private BridgeClient.PullResult parse(String json)
	{
		return BridgeClient.parsePull(gson.fromJson(json, JsonObject.class));
	}
}
