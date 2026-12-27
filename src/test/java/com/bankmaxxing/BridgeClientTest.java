package com.bankmaxxing;

import com.bankmaxxing.model.LayoutTab;
import org.junit.Test;
import static org.junit.Assert.*;

public class BridgeClientTest
{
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

		BridgeClient.PulledLayout pulled = BridgeClient.parsePulledLayout(json);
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
	public void handlesNoPendingLayoutCleanly()
	{
		String json = "{\"hasPendingLayout\": false, \"tabs\": []}";
		BridgeClient.PulledLayout pulled = BridgeClient.parsePulledLayout(json);
		assertFalse(pulled.isHasPendingLayout());
		assertTrue(pulled.getTabs().isEmpty());
	}
}
