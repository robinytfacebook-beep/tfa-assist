package com.tfasessiontracker;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/** Aviso corto arriba en el centro de la pantalla: "¡Recuerda configurar tu meta diaria!". */
public class ReminderOverlay extends Overlay
{
	private static final long DURATION_MS = 5000;
	private static final Color BG = new Color(28, 12, 44, 225);
	private static final Color BORDER = new Color(0xA64DFF);
	private static final Color TITLE = new Color(0xD9A8FF);

	private final Client client;
	private volatile long startMs;
	private volatile String title;
	private volatile String subtitle;

	@Inject
	ReminderOverlay(Client client)
	{
		this.client = client;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_WIDGETS);
		setMovable(false);
	}

	public void show(String title, String subtitle)
	{
		this.title = title;
		this.subtitle = subtitle;
		this.startMs = System.currentTimeMillis();
	}

	@Override
	public Dimension render(Graphics2D g)
	{
		long start = startMs;
		if (start == 0)
		{
			return null;
		}
		long t = System.currentTimeMillis() - start;
		if (t > DURATION_MS)
		{
			startMs = 0;
			return null;
		}
		// entra deslizando desde arriba y se desvanece al final
		float in = Math.min(1f, t / 350f);
		float alpha = t > DURATION_MS - 600 ? (DURATION_MS - t) / 600f : in;
		float slide = (1 - (float) (1 - Math.pow(1 - in, 3))) * -30;

		Graphics2D g2 = (Graphics2D) g.create();
		try
		{
			g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
			Composite old = g2.getComposite();
			g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0f, Math.min(1f, alpha))));

			Font ft = FontManager.getRunescapeBoldFont().deriveFont(18f);
			Font fs = FontManager.getRunescapeFont().deriveFont(15f);
			FontMetrics mt = g2.getFontMetrics(ft);
			FontMetrics ms = g2.getFontMetrics(fs);
			String sub = subtitle != null ? subtitle : "";
			int w = Math.max(mt.stringWidth(title), ms.stringWidth(sub)) + 36;
			int h = mt.getHeight() + (sub.isEmpty() ? 0 : ms.getHeight()) + 18;

			int vx = client.getViewportXOffset();
			int vy = client.getViewportYOffset();
			int vw = client.getViewportWidth();
			int x = vx + (vw - w) / 2;
			int y = (int) (vy + 40 + slide);

			RoundRectangle2D box = new RoundRectangle2D.Float(x, y, w, h, 14, 14);
			g2.setColor(BG);
			g2.fill(box);
			g2.setStroke(new BasicStroke(2f));
			g2.setColor(BORDER);
			g2.draw(box);

			int ty = y + 9 + mt.getAscent();
			g2.setFont(ft);
			g2.setColor(Color.BLACK);
			g2.drawString(title, x + (w - mt.stringWidth(title)) / 2 + 1, ty + 1);
			g2.setColor(TITLE);
			g2.drawString(title, x + (w - mt.stringWidth(title)) / 2, ty);
			if (!sub.isEmpty())
			{
				int sy = ty + ms.getHeight();
				g2.setFont(fs);
				g2.setColor(Color.BLACK);
				g2.drawString(sub, x + (w - ms.stringWidth(sub)) / 2 + 1, sy + 1);
				g2.setColor(Color.WHITE);
				g2.drawString(sub, x + (w - ms.stringWidth(sub)) / 2, sy);
			}
			g2.setComposite(old);
		}
		finally
		{
			g2.dispose();
		}
		return null;
	}
}
