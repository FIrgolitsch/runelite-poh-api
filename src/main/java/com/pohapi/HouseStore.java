package com.pohapi;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import java.util.LinkedHashMap;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.config.ConfigManager;

/**
 * Loads and saves house data for the current account.
 */
@Slf4j
@Singleton
@RequiredArgsConstructor(onConstructor_ = @Inject)
class HouseStore
{
	private static final String KEY = "house";

	private final ConfigManager configManager;
	private final Gson gson;

	HouseData load()
	{
		return parse(gson, configManager.getRSProfileConfiguration(PohApiConfig.GROUP, KEY));
	}

	void save(HouseData house)
	{
		configManager.setRSProfileConfiguration(PohApiConfig.GROUP, KEY, gson.toJson(house));
	}

	static HouseData parse(Gson gson, String json)
	{
		HouseData house = null;
		try
		{
			house = gson.fromJson(json, HouseData.class);
		}
		catch (JsonParseException e)
		{
			log.warn("Ignoring unreadable saved house data", e);
		}
		if (house == null)
		{
			return new HouseData();
		}
		if (house.getCategories() == null)
		{
			house.setCategories(new LinkedHashMap<>());
		}
		if (house.getPortalDistances() == null)
		{
			house.setPortalDistances(new LinkedHashMap<>());
		}
		// A layout with a part missing would make replies fail. The next visit reads a whole one
		if (house.getLayout() != null && !house.getLayout().isComplete())
		{
			house.setLayout(null);
		}
		return house;
	}
}
