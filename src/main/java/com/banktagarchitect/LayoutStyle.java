package com.banktagarchitect;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum LayoutStyle
{
	PAPER_DOLL_ZIGZAG("Equipped Paper-Doll + ZigZag Supplies"),
	COMPACT_ZIGZAG("Compact ZigZag Bands");

	private final String displayName;

	@Override
	public String toString()
	{
		return displayName;
	}
}
