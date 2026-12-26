package com.banktagarchitect.model;

import java.util.Collections;
import java.util.List;
import lombok.Value;

@Value
public class ArchitectPlan
{
	List<LayoutTab> tabs;
	List<String> warnings;
	int coveredUniqueItems;
	int totalBankItems;

	public ArchitectPlan(List<LayoutTab> tabs, List<String> warnings, int coveredUniqueItems, int totalBankItems)
	{
		this.tabs = Collections.unmodifiableList(tabs);
		this.warnings = Collections.unmodifiableList(warnings);
		this.coveredUniqueItems = coveredUniqueItems;
		this.totalBankItems = totalBankItems;
	}
}
