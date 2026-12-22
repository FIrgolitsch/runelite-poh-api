package com.pohapi;

import java.awt.BasicStroke;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Stroke;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.widgets.Widget;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/**
 * Outlines the teleport to choose in its open menu.
 */
class TeleportMenuOverlay extends Overlay
{
	private static final Stroke BORDER = new BasicStroke(2);

	private final Client client;
	private final HouseGuide guide;
	private final PohApiConfig config;

	/** The row and the component that cuts it off, or null. */
	private Widget[] row;

	@Inject
	TeleportMenuOverlay(Client client, HouseGuide guide, PohApiConfig config)
	{
		this.client = client;
		this.guide = guide;
		this.config = config;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_WIDGETS);
	}

	/** Looks for the teleport in the open menu, so that this is not needed for every frame. */
	void findRow()
	{
		GuideTarget target = guide.getShownTarget();
		String text = target == null || target.getMenu() == null ? null : target.menuText(client);
		row = text == null ? null : target.getMenu().findRow(client, text);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		if (row == null || row[0].isHidden() || guide.getShownTarget() == null)
		{
			return null;
		}
		Rectangle bounds = row[0].getBounds().intersection(row[1].getBounds());
		if (!bounds.isEmpty())
		{
			graphics.setColor(config.outlineColor());
			graphics.setStroke(BORDER);
			graphics.draw(bounds);
		}
		return null;
	}
}
