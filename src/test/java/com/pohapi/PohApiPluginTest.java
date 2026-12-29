package com.pohapi;

import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;

public class PohApiPluginTest
{
	public static void main(String[] args) throws Exception
	{
		ExternalPluginManager.loadBuiltin(PohApiPlugin.class, ApiConsumerTestPlugin.class, LayoutTestPlugin.class);
		RuneLite.main(args);
	}
}
