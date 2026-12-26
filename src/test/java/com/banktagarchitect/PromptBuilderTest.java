package com.banktagarchitect;

import com.banktagarchitect.llm.PromptBuilder;
import com.banktagarchitect.model.BankItem;
import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;

import static org.junit.Assert.assertTrue;

public class PromptBuilderTest
{
	private final PromptBuilder builder = new PromptBuilder();

	@Test
	public void buildsPaperDollPromptWithBankItemsAndActivities()
	{
		BankTagArchitectConfig cfg = new BankTagArchitectConfig() {};
		String sys = builder.buildSystemPrompt(cfg);
		assertTrue(sys.contains("Equipped Paper-Doll"));
		assertTrue(sys.contains("Divine rune pouch (27281)"));
		assertTrue(sys.contains("100% of bank items"));

		String user = builder.buildUserPrompt(
			Arrays.asList(
				new BankItem(26219, "Osmumten's fang", 1),
				new BankItem(27281, "Divine rune pouch", 1)
			),
			Arrays.asList("ToA", "The Maggot King"),
			"Put Rune Pouch in every tab",
			Collections.singletonList("toa")
		);
		assertTrue(user.contains("26219\tOsmumten's fang\t1"));
		assertTrue(user.contains("- The Maggot King"));
		assertTrue(user.contains("Put Rune Pouch in every tab"));
	}
}
