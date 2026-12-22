package com.pohapi;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;

@ConfigGroup(PohApiConfig.GROUP)
public interface PohApiConfig extends Config
{
	String GROUP = "pohapi";

	@ConfigItem(
		keyName = "visitReminder",
		name = "Remind me to visit my house",
		description = "Shows a chat message at login if your house has not been scanned yet, or needs a new visit after an "
			+ "update.<br>Visit your own house once and the reminder goes away."
	)
	default boolean visitReminder()
	{
		return true;
	}
}
