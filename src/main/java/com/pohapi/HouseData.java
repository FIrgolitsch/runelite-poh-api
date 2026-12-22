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
}
