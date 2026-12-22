package com.pohapi;

import lombok.RequiredArgsConstructor;

/**
 * Values of the POH_HOUSE_LOCATION varbit. The constant names are part of the public API: do not rename them.
 */
@RequiredArgsConstructor
enum HouseLocation
{
	RIMMINGTON(1),
	TAVERLEY(2),
	POLLNIVNEACH(3),
	RELLEKKA(4),
	BRIMHAVEN(5),
	YANILLE(6),
	HOSIDIUS(8),
	PRIFDDINAS(9),
	ALDARIN(13);

	private final int varbitValue;

	static HouseLocation fromVarbit(int value)
	{
		for (HouseLocation location : values())
		{
			if (location.varbitValue == value)
			{
				return location;
			}
		}
		return null;
	}
}
