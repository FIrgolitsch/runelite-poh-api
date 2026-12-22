package com.pohapi;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Ways to show where something is. The message names are part of the public API.
 */
@Getter
@RequiredArgsConstructor
enum GuideType
{
	MARK("mark", true, true, false),
	OUTLINE("outline", false, true, false),
	PATH("path", true, true, true),
	PATH_ONLY("path-only", false, true, true);

	private final String messageName;
	private final boolean arrow;
	private final boolean outline;
	private final boolean path;

	static GuideType fromMessageName(String name)
	{
		for (GuideType type : values())
		{
			if (type.messageName.equals(name))
			{
				return type;
			}
		}
		return null;
	}
}
