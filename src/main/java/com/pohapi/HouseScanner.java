package com.pohapi;

import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.stream.Collectors;
import net.runelite.api.gameval.ObjectID;

/**
 * Tracks the objects in the current scene, and whether that scene is the player's own house.
 * <p>
 * The game sends a new POH_HOUSE_KEY in the same tick as, and just before, the player's own house loads.
 * It does not for someone else's house, where the old key simply lingers. So only a key that changed
 * as the scene loaded proves ownership; its value means nothing.
 */
class HouseScanner
{
	/** Ticks without object changes before the scene is considered complete. */
	static final int SETTLE_TICKS = 2;

	private static final int NEVER = -1;

	private final Map<Integer, Integer> objects = new HashMap<>();
	private int keyChangedTick = NEVER;
	private int lastChangeTick;
	private boolean ownHouse;
	private boolean pending;

	void reset()
	{
		objects.clear();
		keyChangedTick = NEVER;
		ownHouse = false;
		pending = false;
	}

	void houseKeyChanged(int tick)
	{
		keyChangedTick = tick;
	}

	void sceneLoading(int tick)
	{
		objects.clear();
		ownHouse = keyChangedTick == tick;
		keyChangedTick = NEVER;
		pending = ownHouse;
		lastChangeTick = tick;
	}

	void objectAdded(int id, int tick)
	{
		objects.merge(id, 1, Integer::sum);
		changed(tick);
	}

	void objectRemoved(int id, int tick)
	{
		objects.computeIfPresent(id, (k, count) -> count > 1 ? count - 1 : null);
		changed(tick);
	}

	private void changed(int tick)
	{
		pending = ownHouse;
		lastChangeTick = tick;
	}

	boolean isInOtherHouse()
	{
		return !ownHouse && has(ObjectID.POH_EXIT_PORTAL);
	}

	/**
	 * Returns what is built by category key, once after the player's own house has loaded or changed, otherwise null.
	 */
	Map<String, Map<String, Object>> poll(int tick)
	{
		if (!pending || tick - lastChangeTick < SETTLE_TICKS || !has(ObjectID.POH_EXIT_PORTAL))
		{
			return null;
		}
		pending = false;

		TreeSet<HousePortal> portals = new TreeSet<>();
		TreeSet<HouseFurniture> furniture = new TreeSet<>();
		for (int id : objects.keySet())
		{
			HousePortal portal = HousePortal.fromObjectId(id);
			if (portal != null)
			{
				portals.add(portal);
			}
			HouseFurniture item = HouseFurniture.fromObjectId(id);
			if (item != null)
			{
				furniture.add(item);
			}
		}

		Map<String, Map<String, Object>> categories = new LinkedHashMap<>();
		for (HouseCategory category : HouseCategory.values())
		{
			categories.put(category.getKey(), new LinkedHashMap<>());
		}

		// The extra IDs are event decorations
		boolean combined = has(ObjectID.POH_SPIRIT_RING, ObjectID.XMAS20_POH_SPIRIT_RING, ObjectID.LEAGUE_5_POH_SPIRIT_RING);
		Map<String, Object> teleports = categories.get(HouseCategory.TELEPORTS.getKey());
		teleports.put("portals", portals.stream().map(Enum::name).collect(Collectors.toList()));
		teleports.put("spiritTree", combined
			|| has(ObjectID.POH_SPIRIT_TREE, ObjectID.XMAS20_POH_SPIRIT_TREE, ObjectID.LEAGUE_5_POH_SPIRIT_TREE));
		teleports.put("fairyRing", combined || has(ObjectID.POH_FAIRY_RING));
		teleports.put("obelisk", has(ObjectID.POH_WILDERNESS_OBELISK));

		for (HouseFurniture.Type type : HouseFurniture.Type.values())
		{
			List<String> built = furniture.stream()
				.filter(item -> item.getType() == type)
				.map(Enum::name)
				.collect(Collectors.toList());
			Object value = type.isList() ? built : built.isEmpty() ? "NONE" : built.get(built.size() - 1);
			categories.get(type.getCategory().getKey()).put(type.getKey(), value);
		}
		return categories;
	}

	private boolean has(int... ids)
	{
		return Arrays.stream(ids).anyMatch(objects::containsKey);
	}
}
