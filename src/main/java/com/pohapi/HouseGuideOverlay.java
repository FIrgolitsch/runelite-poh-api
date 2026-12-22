package com.pohapi;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.Shape;
import java.awt.Stroke;
import java.awt.image.BufferedImage;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.DecorativeObject;
import net.runelite.api.GameObject;
import net.runelite.api.Perspective;
import net.runelite.api.Point;
import net.runelite.api.TileObject;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.gameval.SpriteID;
import net.runelite.client.game.SpriteManager;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.OverlayUtil;
import net.runelite.client.ui.overlay.outline.ModelOutlineRenderer;

/**
 * Draws the label, arrow, outline and path chosen by {@link HouseGuide}.
 */
class HouseGuideOverlay extends Overlay
{
	private static final Stroke BORDER = new BasicStroke(1);
	private static final int OUTLINE_WIDTH = 3;
	private static final int OUTLINE_FEATHER = 2;
	/** Client cycles, of 20 ms, that the arrow is visible and then hidden. */
	private static final int FLASH_CYCLES = 10;
	private static final int GAP = 4;

	private final Client client;
	private final HouseGuide guide;
	private final PohApiConfig config;
	private final SpriteManager spriteManager;
	private final ModelOutlineRenderer outlineRenderer;

	@Inject
	HouseGuideOverlay(Client client, HouseGuide guide, PohApiConfig config, SpriteManager spriteManager,
		ModelOutlineRenderer outlineRenderer)
	{
		this.client = client;
		this.guide = guide;
		this.config = config;
		this.spriteManager = spriteManager;
		this.outlineRenderer = outlineRenderer;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_SCENE);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		Color fill = config.pathColor();
		for (LocalPoint tile : guide.getPath())
		{
			Polygon polygon = Perspective.getCanvasTilePoly(client, tile);
			if (polygon != null)
			{
				OverlayUtil.renderPolygon(graphics, polygon, fill, fill, BORDER);
			}
		}
		if (guide.getOutlineNpc() != null)
		{
			outlineRenderer.drawOutline(guide.getOutlineNpc(), OUTLINE_WIDTH, config.outlineColor(), OUTLINE_FEATHER);
		}
		else if (guide.getOutlineObject() != null)
		{
			outlineRenderer.drawOutline(guide.getOutlineObject(), OUTLINE_WIDTH, config.outlineColor(), OUTLINE_FEATHER);
		}
		if (guide.getArrowObject() != null || guide.getLabel() != null)
		{
			drawAbove(graphics, guide.getLabelObject());
		}
		return null;
	}

	/** Draws the label, and the arrow below it. */
	private void drawAbove(Graphics2D graphics, TileObject object)
	{
		// The game's own arrow cannot be raised above tall objects
		Shape hull = object instanceof GameObject ? ((GameObject) object).getConvexHull()
			: object instanceof DecorativeObject ? ((DecorativeObject) object).getConvexHull() : null;
		if (hull == null)
		{
			return;
		}
		int x = (int) hull.getBounds().getCenterX();
		int y = hull.getBounds().y - GAP;
		BufferedImage arrow = guide.getArrowObject() == null ? null : spriteManager.getSprite(SpriteID.HEADICONS_HINT, 0);
		if (arrow != null)
		{
			y -= arrow.getHeight();
			if (client.getGameCycle() / FLASH_CYCLES % 2 == 0)
			{
				graphics.drawImage(arrow, x - arrow.getWidth() / 2, y, null);
			}
			y -= GAP;
		}
		String label = guide.getLabel();
		if (label != null)
		{
			graphics.setFont(FontManager.getRunescapeBoldFont());
			int width = graphics.getFontMetrics().stringWidth(label);
			OverlayUtil.renderTextLocation(graphics, new Point(x - width / 2, y), label, Color.WHITE);
		}
	}
}
