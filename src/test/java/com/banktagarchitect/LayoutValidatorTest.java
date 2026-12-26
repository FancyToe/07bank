package com.banktagarchitect;

import com.banktagarchitect.llm.LayoutValidator;
import com.banktagarchitect.model.ArchitectPlan;
import com.banktagarchitect.model.BankItem;
import com.banktagarchitect.storage.BankTagWriter;
import com.google.gson.Gson;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class LayoutValidatorTest
{
	private final LayoutValidator validator = new LayoutValidator(new Gson());

	@Test
	public void parsesFencedJsonAndFiltersUnownedAndCollisions()
	{
		List<BankItem> bank = Arrays.asList(
			new BankItem(26219, "Osmumten's fang", 1),
			new BankItem(27281, "Divine rune pouch", 1),
			new BankItem(6685, "Saradomin brew(4)", 100)
		);

		String raw = "Here is your plan:\n```json\n"
			+ "{\n"
			+ "  \"tabs\": [\n"
			+ "    {\n"
			+ "      \"id\": \"ToA / Raid!\",\n"
			+ "      \"title\": \"ToA\",\n"
			+ "      \"icon\": 999999,\n"
			+ "      \"slots\": [\n"
			+ "        [26219, 0],\n"
			+ "        [27281, 0],\n"
			+ "        [999999, 1],\n"
			+ "        [27281, 1],\n"
			+ "        [6685, 8]\n"
			+ "      ]\n"
			+ "    }\n"
			+ "  ]\n"
			+ "}\n```";

		ArchitectPlan plan = validator.parseAndValidate(raw, bank);
		assertEquals(1, plan.getTabs().size());
		assertEquals("toa__raid", plan.getTabs().get(0).getId());
		// Fallback icon because 999999 is unowned
		assertEquals(26219, plan.getTabs().get(0).getIconId());
		// 3 valid owned items placed in slots 0, 1, 8
		assertEquals(3, plan.getTabs().get(0).getSlotToItemId().size());
		assertEquals(3, plan.getCoveredUniqueItems());
		assertEquals(2, plan.getWarnings().size());

		String imp = BankTagWriter.formatImportString(plan.getTabs().get(0));
		assertTrue(imp.startsWith("banktaglayoutsplugin:toa__raid,26219:0,27281:1,6685:8,banktag:toa__raid,26219,"));
	}
}
