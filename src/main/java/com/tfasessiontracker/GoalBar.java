package com.tfasessiontracker;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.RoundRectangle2D;
import javax.swing.JComponent;

/**
 * Barra de la meta de KC animada: segmentos redondeados (uno por KC), relleno en degradado,
 * brillo que recorre la parte completada y el siguiente KC parpadeando.
 * Se anima repintándose desde un Timer del panel; todo depende de la hora, sin estado.
 */
public class GoalBar extends JComponent
{
	private static final Color BG = new Color(0x14, 0x0C, 0x1E);
	private static final Color FILL_A = new Color(0x8A2BE2);
	private static final Color FILL_B = new Color(0xFF6FD8);
	private static final Color DONE_A = new Color(0xFFC83C);
	private static final Color DONE_B = new Color(0x3FBF5F);
	private static final int HEIGHT = 20;

	private final int goal;
	private final int done;
	private final Font font;

	public GoalBar(int goal, int done, Font font)
	{
		this.goal = Math.max(1, goal);
		this.done = Math.max(0, done);
		this.font = font;
		setOpaque(false);
		setPreferredSize(new Dimension(10, HEIGHT));
		setMaximumSize(new Dimension(Integer.MAX_VALUE, HEIGHT));
		setMinimumSize(new Dimension(10, HEIGHT));
	}

	@Override
	protected void paintComponent(Graphics gr)
	{
		Graphics2D g = (Graphics2D) gr.create();
		try
		{
			paintBar(g, getWidth(), getHeight(), goal, done, System.currentTimeMillis(), font);
		}
		finally
		{
			g.dispose();
		}
	}

	/** Estático para poder generar vistas previas sin Swing. */
	public static void paintBar(Graphics2D g, int w, int h, int goal, int done, long now, Font font)
	{
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		boolean reached = done >= goal;
		float arc = h;

		// fondo
		Shape track = new RoundRectangle2D.Float(0, 0, w - 1, h - 1, arc, arc);
		g.setColor(BG);
		g.fill(track);

		// segmentos (si hay pocos KC se ve uno por KC; si hay muchos, barra continua)
		boolean segmented = goal <= 30;
		float gap = segmented ? 2f : 0f;
		float segW = segmented ? (w - gap * (goal - 1)) / goal : w;
		int filled = Math.min(done, goal);
		Color a = reached ? DONE_A : FILL_A;
		Color b = reached ? DONE_B : FILL_B;

		float filledW = segmented ? Math.max(1f, filled * (segW + gap) - gap) : Math.max(1f, w * filled / (float) goal);
		java.awt.Shape oldClip = g.getClip();
		g.clip(track);
		if (segmented)
		{
			for (int i = 0; i < goal; i++)
			{
				float x = i * (segW + gap);
				Shape seg = new RoundRectangle2D.Float(x, 1, segW, h - 3, 6, 6);
				if (i < filled)
				{
					g.setPaint(new GradientPaint(0, 0, a, filledW, 0, b));
					g.fill(seg);
					// reflejo superior
					g.setColor(new Color(255, 255, 255, 60));
					g.fill(new RoundRectangle2D.Float(x + 1, 2, Math.max(0, segW - 2), (h - 3) * 0.4f, 4, 4));
				}
				else if (i == filled && !reached)
				{
					// siguiente KC: parpadeo suave
					float pulse = 0.25f + 0.25f * (float) Math.sin(now / 260.0);
					g.setColor(new Color(FILL_B.getRed(), FILL_B.getGreen(), FILL_B.getBlue(), (int) (255 * pulse)));
					g.fill(seg);
				}
				else
				{
					g.setColor(new Color(255, 255, 255, 18));
					g.fill(seg);
				}
			}
		}
		else if (filled > 0)
		{
			float fw = w * filled / (float) goal;
			g.setPaint(new GradientPaint(0, 0, a, filledW, 0, b));
			g.fill(new RoundRectangle2D.Float(0, 1, fw, h - 3, arc, arc));
		}

		// brillo que recorre la parte completada
		if (filled > 0)
		{
			float fillW = segmented ? filled * (segW + gap) - gap : w * filled / (float) goal;
			long period = 2400;
			float p = (now % period) / (float) period;
			float bandX = -30 + p * (fillW + 60);
			Composite old = g.getComposite();
			g.clip(new java.awt.Rectangle(0, 0, (int) Math.ceil(fillW), h));
			g.setPaint(new GradientPaint(bandX - 18, 0, new Color(255, 255, 255, 0), bandX, 0, new Color(255, 255, 255, 150), true));
			g.fillRect((int) (bandX - 18), 0, 36, h);
			g.setComposite(old);
		}
		g.setClip(oldClip);

		// borde
		g.setStroke(new BasicStroke(1f));
		g.setColor(reached ? new Color(0xFFC83C) : new Color(0xA64DFF));
		g.draw(track);

		// texto "8/15" centrado sobre una etiqueta oscura, para que se lea aunque pase el brillo
		if (font != null)
		{
			String t = reached ? "DONE!" : done + "/" + goal;
			Font f = font.deriveFont(Font.BOLD, Math.max(12f, h - 5f));
			g.setFont(f);
			FontMetrics fm = g.getFontMetrics();
			int tw = fm.stringWidth(t);
			int pillW = tw + 12;
			int pillH = h - 4;
			int px = (w - pillW) / 2;
			int py = 2;
			g.setColor(new Color(12, 4, 22, 225));
			g.fill(new RoundRectangle2D.Float(px, py, pillW, pillH, pillH, pillH));
			g.setColor(reached ? new Color(0xFFC83C) : new Color(0xD9A8FF));
			g.setStroke(new BasicStroke(1f));
			g.draw(new RoundRectangle2D.Float(px, py, pillW - 1, pillH - 1, pillH, pillH));
			int tx = (w - tw) / 2;
			int ty = py + (pillH - fm.getHeight()) / 2 + fm.getAscent();
			g.setColor(Color.BLACK);
			g.drawString(t, tx + 1, ty + 1);
			g.setColor(reached ? new Color(0xFFE08A) : Color.WHITE);
			g.drawString(t, tx, ty);
		}
	}
}
