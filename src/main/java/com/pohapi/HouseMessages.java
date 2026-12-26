package com.pohapi;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import net.runelite.client.events.PluginMessage;

/**
 * Builds the messages described in API.md. Payloads only hold standard Java types,
 * because other plugins cannot see this plugin's classes.
 */
final class HouseMessages
{
	static final String NAMESPACE = "poh-api";
	static final int VERSION = 1;
	static final String HOUSE_LOCATION = "house-location";
	static final String HOUSE_LAYOUT = "house-layout";

	private HouseMessages()
	{
	}

	/**
	 * False for a message that cannot be a request for saved data, so that the data is not read for it. The names of
	 * those requests start with get-, and a distance is for the guide to answer. This plugin's own replies and updates
	 * arrive here too.
	 */
	static boolean mayAskForSavedData(PluginMessage message)
	{
		return NAMESPACE.equals(message.getNamespace()) && message.getName().startsWith("get-")
			&& !"get-distance".equals(message.getName());
	}

	/**
	 * Returns the reply to a request, or null if the message is not a request this plugin answers.
	 */
	static PluginMessage reply(PluginMessage request, HouseData house)
	{
		if (!NAMESPACE.equals(request.getNamespace()))
		{
			return null;
		}

		Map<String, Object> data = new HashMap<>();
		String name = null;
		if ("get-all".equals(request.getName()))
		{
			name = "all-data";
			putAll(data, house);
		}
		else if (("get-" + HOUSE_LOCATION).equals(request.getName()))
		{
			name = HOUSE_LOCATION;
			putLocation(data, house);
		}
		else if (("get-" + HOUSE_LAYOUT).equals(request.getName()))
		{
			name = HOUSE_LAYOUT;
			putLayout(data, house.getLayout());
		}
		for (HouseCategory category : HouseCategory.values())
		{
			if (("get-" + category.getKey()).equals(request.getName()))
			{
				name = category.getKey();
				putCategory(data, house.getCategories(), category);
			}
		}
		if (name == null)
		{
			return null;
		}

		data.put("available", !data.isEmpty());
		Object requestId = request.getData().get("requestId");
		if (requestId != null)
		{
			data.put("requestId", requestId);
		}
		return message(name, data);
	}

	static PluginMessage updated(HouseData house, List<String> changedCategories)
	{
		Map<String, Object> data = new HashMap<>();
		data.put("changedCategories", copy(changedCategories));
		putAll(data, house);
		return message("poh-data-updated", data);
	}

	/**
	 * Unlike the player's own house, another one is nested, so it cannot be taken for it.
	 * The categories are null if the player is not in another house, the town if it is not known, and the layout if it
	 * could not be read.
	 */
	static PluginMessage currentHouse(String name, String state, Map<String, Map<String, Object>> categories,
		String town, HouseLayout layout, Object requestId)
	{
		Map<String, Object> data = new HashMap<>();
		data.put("state", state);
		if (categories != null)
		{
			Map<String, Object> house = new HashMap<>();
			for (HouseCategory category : HouseCategory.values())
			{
				putCategory(house, categories, category);
			}
			if (town != null)
			{
				house.put("houseLocation", town);
			}
			putLayout(house, layout);
			data.put("visitedHouse", Collections.unmodifiableMap(house));
		}
		if (requestId != null)
		{
			data.put("requestId", requestId);
		}
		return message(name, data);
	}

	/** The tiles, and what they are measured from, are null if there is no distance. */
	static PluginMessage distance(String target, String destination, String status, Integer tiles, String from,
		Object requestId)
	{
		Map<String, Object> data = status(target, destination, status, requestId);
		if (tiles != null)
		{
			data.put("tiles", tiles);
			data.put("from", from);
		}
		return message("distance", data);
	}

	static PluginMessage guideStatus(String target, String destination, String status, Object requestId)
	{
		return message("guide-status", status(target, destination, status, requestId));
	}

	private static Map<String, Object> status(String target, String destination, String status, Object requestId)
	{
		Map<String, Object> data = new HashMap<>();
		data.put("status", status);
		if (target != null)
		{
			data.put("target", target);
		}
		if (destination != null)
		{
			data.put("destination", destination);
		}
		if (requestId != null)
		{
			data.put("requestId", requestId);
		}
		return data;
	}

	private static PluginMessage message(String name, Map<String, Object> data)
	{
		data.put("version", VERSION);
		return new PluginMessage(NAMESPACE, name, Collections.unmodifiableMap(data));
	}

	private static void putAll(Map<String, Object> data, HouseData house)
	{
		putLocation(data, house);
		for (HouseCategory category : HouseCategory.values())
		{
			putCategory(data, house.getCategories(), category);
		}
		putLayout(data, house.getLayout());
	}

	/** Puts the layout of a house under "houseLayout", or nothing if there is none. */
	static void putLayout(Map<String, Object> data, HouseLayout layout)
	{
		if (layout == null)
		{
			return;
		}
		Map<String, Object> values = new HashMap<>();
		values.put("start", spot(layout.getStart()));
		values.put("floors", list(layout.getFloors(), HouseMessages::floor));
		values.put("pieces", list(layout.getPieces(), HouseMessages::piece));
		values.put("connections", list(layout.getConnections(), HouseMessages::connection));
		data.put("houseLayout", Collections.unmodifiableMap(values));
	}

	private static Map<String, Object> spot(HouseLayout.Spot spot)
	{
		Map<String, Object> values = new HashMap<>();
		values.put("floor", spot.getFloor());
		values.put("x", spot.getX());
		values.put("y", spot.getY());
		return Collections.unmodifiableMap(values);
	}

	private static Map<String, Object> floor(HouseLayout.Floor floor)
	{
		Map<String, Object> values = new HashMap<>();
		values.put("floor", floor.getFloor());
		values.put("x", floor.getX());
		values.put("y", floor.getY());
		values.put("width", floor.getWidth());
		values.put("height", floor.getHeight());
		values.put("steps", copy(floor.getSteps()));
		return Collections.unmodifiableMap(values);
	}

	private static Map<String, Object> piece(HouseLayout.Piece piece)
	{
		Map<String, Object> values = new HashMap<>();
		if (piece.getName() != null)
		{
			values.put("name", piece.getName());
		}
		values.put("id", piece.getId());
		values.put("floor", piece.getFloor());
		values.put("x", piece.getX());
		values.put("y", piece.getY());
		values.put("width", piece.getWidth());
		values.put("height", piece.getHeight());
		values.put("tiles", list(piece.getTiles(), HouseMessages::copy));
		return Collections.unmodifiableMap(values);
	}

	private static Map<String, Object> connection(HouseLayout.Connection connection)
	{
		Map<String, Object> values = new HashMap<>();
		values.put("lower", piece(connection.getLower()));
		values.put("upper", piece(connection.getUpper()));
		return Collections.unmodifiableMap(values);
	}

	private static <T> List<Object> list(List<T> values, Function<T, Object> shape)
	{
		return Collections.unmodifiableList(values.stream().map(shape).collect(Collectors.toList()));
	}

	private static void putLocation(Map<String, Object> data, HouseData house)
	{
		if (house.getHouseLocation() != null)
		{
			data.put("houseLocation", house.getHouseLocation());
		}
	}

	private static void putCategory(Map<String, Object> data, Map<String, Map<String, Object>> categories,
		HouseCategory category)
	{
		Map<String, Object> values = categories.get(category.getKey());
		if (values == null)
		{
			return;
		}
		Map<String, Object> copy = new HashMap<>();
		values.forEach((key, value) -> copy.put(key, value instanceof List ? copy((List<?>) value) : value));
		data.put(category.getKey(), Collections.unmodifiableMap(copy));
	}

	private static List<Object> copy(List<?> list)
	{
		return Collections.unmodifiableList(new ArrayList<>(list));
	}
}
