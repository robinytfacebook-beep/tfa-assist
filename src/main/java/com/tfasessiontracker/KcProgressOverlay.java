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

/**
 * Brief toast after each completed KC: "KC 6 / 15", the animated goal bar, and "Keep it up, gamer!".
 * Appears at the top center for a few seconds and dismisses itself.
 */
public class KcProgressOverlay extends Overlay
{
	private static final long DURATION_MS = 5500;
	private static final int BOX_W = 250;
	private static final Color BG = new Color(28, 12, 44, 230);
	private static final Color BORDER = new Color(0xA64DFF);
	private static final Color GOLD = new Color(0xFFC83C);
	private static final Color TITLE = new Color(0xD9A8FF);

	private final Client client;
	private volatile long startMs;
	private volatile int done;
	private volatile int goal;

	@Inject
	KcProgressOverlay(Client client)
	{
		this.client = client;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_WIDGETS);
		setMovable(false);
	}

	/** @param goal 0 = no goal (shows today's KC only) */
	public void show(int done, int goal)
	{
		this.done = done;
		this.goal = goal;
		this.startMs = System.currentTimeMillis();
	}

	public void hide()
	{
		this.startMs = 0;
	}

	/** Encouragement message on KC completion; only changes on the exact KC that reaches the goal. */
	static String messageFor(int done, int goal)
	{
		if (goal > 0 && done == goal)
		{
			return "Goal complete! GG, gamer!";
		}
		return "Keep it up, gamer!";
	}

	@Override
	public Dimension render(Graphics2D g)
	{
		long start = startMs;
		if (start == 0)
		{
			return null;
		}
		long now = System.currentTimeMillis();
		long t = now - start;
		if (t > DURATION_MS)
		{
			startMs = 0;
			return null;
		}
		float in = Math.min(1f, t / 300f);
		float alpha = t > DURATION_MS - 600 ? (DURATION_MS - t) / 600f : in;
		float slide = (float) -(Math.pow(1 - in, 3) * 30);

		Graphics2D g2 = (Graphics2D) g.create();
		try
		{
			g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
			Composite old = g2.getComposite();
			g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0f, Math.min(1f, alpha))));

			boolean hasGoal = goal > 0;
			boolean reached = hasGoal && done >= goal;
			String title = hasGoal ? "KC " + done + " / " + goal : "KC " + done + " today";
			String msg = messageFor(done, goal);

			Font ft = FontManager.getRunescapeBoldFont().deriveFont(18f);
			Font fm = FontManager.getRunescapeFont().deriveFont(15f);
			FontMetrics mt = g2.getFontMetrics(ft);
			FontMetrics mm = g2.getFontMetrics(fm);
			int boxW = Math.max(BOX_W, Math.max(mt.stringWidth(title), mm.stringWidth(msg)) + 36);
			int barH = 20;
			int h = 12 + mt.getHeight() + (hasGoal ? barH + 8 : 0) + mm.getHeight() + 10;

			int x = client.getViewportXOffset() + (client.getViewportWidth() - boxW) / 2;
			int y = (int) (client.getViewportYOffset() + 40 + slide);

			RoundRectangle2D box = new RoundRectangle2D.Float(x, y, boxW, h, 14, 14);
			g2.setColor(BG);
			g2.fill(box);
			g2.setStroke(new BasicStroke(2f));
			g2.setColor(reached ? GOLD : BORDER);
			g2.draw(box);

			int cy = y + 10 + mt.getAscent();
			drawCentered(g2, title, ft, x, boxW, cy, reached ? GOLD : TITLE);
			cy += mt.getDescent() + 6;

			if (hasGoal)
			{
				Graphics2D gb = (Graphics2D) g2.create();
				gb.translate(x + 16, cy);
				GoalBar.paintBar(gb, boxW - 32, barH, goal, done, now, FontManager.getRunescapeBoldFont());
				gb.dispose();
				cy += barH + 8;
			}

			cy += mm.getAscent();
			drawCentered(g2, msg, fm, x, boxW, cy, Color.WHITE);
			g2.setComposite(old);
		}
		finally
		{
			g2.dispose();
		}
		return null;
	}

	private static void drawCentered(Graphics2D g, String s, Font f, int boxX, int boxW, int baseline, Color c)
	{
		g.setFont(f);
		int tx = boxX + (boxW - g.getFontMetrics().stringWidth(s)) / 2;
		g.setColor(Color.BLACK);
		g.drawString(s, tx + 1, baseline + 1);
		g.setColor(c);
		g.drawString(s, tx, baseline);
	}
}
