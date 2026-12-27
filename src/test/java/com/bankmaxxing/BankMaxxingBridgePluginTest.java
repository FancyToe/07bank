package com.bankmaxxing;

import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;

public class BankMaxxingBridgePluginTest
{
	public static void main(String[] args) throws Exception
	{
		ExternalPluginManager.loadBuiltin(BankMaxxingBridgePlugin.class);
		RuneLite.main(args);
	}
}
