package com.pohapi;

import java.util.LinkedHashMap;
import java.util.Map;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Everything saved for one account, as JSON. Do not rename fields without a migration.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
class HouseData
{
	/** Null if not known yet. */
	private String houseLocation;

	/** Furniture by {@link HouseCategory} key, in the format of API.md. Empty until the house has been scanned. */
	private Map<String, Map<String, Object>> categories = new LinkedHashMap<>();

	/**
	 * Returns false if the house was never scanned, or was scanned by a version that detected less.
	 */
	boolean isFullyScanned()
	{
		for (HouseFurniture.Type type : HouseFurniture.Type.values())
		{
			Map<String, Object> values = categories.get(type.getCategory().getKey());
			if (values == null || !values.containsKey(type.getKey()))
			{
				return false;
			}
		}
		return true;
	}
}
