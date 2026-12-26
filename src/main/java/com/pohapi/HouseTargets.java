package com.pohapi;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.IntPredicate;

/**
 * Finds what a name from the API refers to, so it can be pointed at.
 */
final class HouseTargets
{
	private HouseTargets()
	{
	}

	/** Not in the saved data, because every house has one. */
	private static final String EXIT_PORTAL = "EXIT_PORTAL";

	/** Returns a test for the object IDs of that name, or null if the name does not exist. */
	static IntPredicate objects(String name)
	{
		if (EXIT_PORTAL.equals(name))
		{
			return HouseScanner::isExitPortal;
		}
		HousePortal portal = HousePortal.fromName(name);
		if (portal != null)
		{
			return id -> HousePortal.fromObjectId(id) == portal;
		}
		HouseFurniture furniture = HouseFurniture.fromName(name);
		if (furniture != null)
		{
			return id -> HouseFurniture.fromObjectId(id) == furniture;
		}
		for (HouseTransport transport : HouseTransport.values())
		{
			if (transport.name().equals(name))
			{
				return id -> Arrays.stream(transport.getObjectIds()).anyMatch(other -> other == id);
			}
		}
		return null;
	}

	/** Returns the target names the object counts as, or an empty list if it is no target. */
	static List<String> names(int objectId)
	{
		if (HouseScanner.isExitPortal(objectId))
		{
			return List.of(EXIT_PORTAL);
		}
		List<String> names = new ArrayList<>();
		HousePortal portal = HousePortal.fromObjectId(objectId);
		if (portal != null)
		{
			names.add(portal.name());
		}
		HouseFurniture furniture = HouseFurniture.fromObjectId(objectId);
		if (furniture != null)
		{
			names.add(furniture.name());
		}
		for (HouseTransport transport : HouseTransport.values())
		{
			if (Arrays.stream(transport.getObjectIds()).anyMatch(id -> id == objectId))
			{
				names.add(transport.name());
			}
		}
		return names;
	}

	static boolean isNexus(int objectId)
	{
		HouseFurniture furniture = HouseFurniture.fromObjectId(objectId);
		return furniture != null && furniture.getType() == HouseFurniture.Type.PORTAL_NEXUS;
	}

	/** The combined spirit tree and fairy ring. */
	static boolean isTreeAndRing(int objectId)
	{
		return objects(HouseTransport.SPIRIT_TREE.name()).test(objectId)
			&& objects(HouseTransport.FAIRY_RING.name()).test(objectId);
	}

	static boolean isTarget(int objectId)
	{
		return HouseScanner.isExitPortal(objectId)
			|| HousePortal.fromObjectId(objectId) != null || HouseFurniture.fromObjectId(objectId) != null
			|| Arrays.stream(HouseTransport.values())
				.flatMapToInt(transport -> Arrays.stream(transport.getObjectIds()))
				.anyMatch(id -> id == objectId);
	}

	/** Returns false if the saved data rules it out. Only meaningful once the house has been scanned. */
	static boolean mayBeBuilt(String name, HouseData house)
	{
		if (EXIT_PORTAL.equals(name))
		{
			return true;
		}
		for (Map<String, Object> category : house.getCategories().values())
		{
			for (Object value : category.values())
			{
				if (name.equals(value) || value instanceof List && ((List<?>) value).contains(name)
					|| value instanceof String && isWorseThan(name, (String) value))
				{
					return true;
				}
			}
			for (HouseTransport transport : HouseTransport.values())
			{
				if (transport.name().equals(name) && Boolean.TRUE.equals(category.get(transport.getKey())))
				{
					return true;
				}
			}
		}
		return false;
	}

	/** Only the best of a type is saved, so a worse one may be built as well. */
	private static boolean isWorseThan(String name, String best)
	{
		HouseFurniture worse = HouseFurniture.fromName(name);
		HouseFurniture better = HouseFurniture.fromName(best);
		return worse != null && better != null && worse.getType() == better.getType() && worse.compareTo(better) < 0;
	}
}
