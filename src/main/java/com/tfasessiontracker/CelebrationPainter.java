package com.tfasessiontracker;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.font.GlyphVector;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.Random;

/**
 * Animación "BYE DRYS!" usando la imagen del banner (bye-drys-banner.png, con la placa vacía).
 * El dry y el purple se escriben dentro de la placa en cada celebración.
 * Java2D puro: todo se calcula a partir del tiempo transcurrido, sin estado entre frames.
 */
public final class CelebrationPainter
{
	private static final Color PURPLE = new Color(0xA64DFF);
	private static final Color PURPLE_LIGHT = new Color(0xD9A8FF);
	private static final Color[] SHARDS = {
		new Color(0x8A2BE2), new Color(0xA64DFF), new Color(0x6A1BB0),
		new Color(0xD9A8FF), new Color(0xE8E4F0), new Color(0xB9B4C6)
	};
	private static final int PARTICLES = 110;

	// Placa del banner, como fracción del tamaño de la imagen
	private static final float PLAQUE_CX = 0.5054f;
	private static final float PLAQUE_CY = 0.7683f;
	private static final float PLAQUE_W = 0.383f;
	private static final float PLAQUE_H = 0.0616f;

	private CelebrationPainter()
	{
	}

	/**
	 * @param banner imagen del banner (si es null se dibuja una versión solo con texto)
	 */
	public static void paint(Graphics2D g, int w, int h, long t, long total, int dryAt, String item, Font base,
		BufferedImage banner)
	{
		if (t < 0 || t > total || w <= 0 || h <= 0)
		{
			return;
		}
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);

		float alpha = t > total - 800 ? Math.max(0f, (total - t) / 800f) : 1f;
		Composite old = g.getComposite();
		g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));

		float cx = w / 2f;
		float cy = h * 0.42f;

		// Fondo oscurecido con un halo morado
		float r = Math.max(w, h) * 0.8f;
		g.setPaint(new RadialGradientPaint(new Point2D.Float(cx, cy), r,
			new float[]{0f, 0.45f, 1f},
			new Color[]{new Color(70, 10, 120, 110), new Color(20, 0, 40, 120), new Color(0, 0, 0, 160)}));
		g.fillRect(0, 0, w, h);

		// Destello inicial (flash)
		if (t < 250)
		{
			float f = 1 - t / 250f;
			g.setColor(new Color(1f, 0.9f, 1f, 0.55f * f));
			g.fillRect(0, 0, w, h);
		}

		paintRays(g, cx, cy, t, Math.max(w, h) * 0.6f);
		paintShards(g, w, h, t, false);

		if (banner != null)
		{
			paintBanner(g, banner, w, h, cx, cy, t, dryAt, item, base);
		}
		else
		{
			paintTextOnly(g, w, cx, cy, t, dryAt, item, base);
		}

		paintShards(g, w, h, t, true); // algunos cristales por delante para dar profundidad
		g.setComposite(old);
	}

	private static void paintBanner(Graphics2D g, BufferedImage banner, int w, int h, float cx, float cy, long t,
		int dryAt, String item, Font base)
	{
		float bw = Math.min(w * 0.82f, 760f);
		float bh = bw * banner.getHeight() / banner.getWidth();
		if (bh > h * 0.75f)
		{
			bh = h * 0.75f;
			bw = bh * banner.getWidth() / banner.getHeight();
		}

		// Entrada con rebote, balanceo al principio y "respiración" después
		float pop = easeOutBack(Math.min(1f, t / 700f));
		float breathe = t > 700 ? 1f + 0.018f * (float) Math.sin((t - 700) / 260.0) : 1f;
		float scale = Math.max(0.01f, (0.25f + 0.75f * pop) * breathe);
		double rot = t < 2000 ? Math.sin(t / 120.0) * 0.045 * (1 - t / 2000.0) : 0;
		float popAlpha = Math.min(1f, t / 180f);

		// Halo que late detrás del banner
		float pulse = 0.55f + 0.45f * (float) Math.sin(t / 220.0);
		float gr = bw * 0.55f * scale;
		g.setPaint(new RadialGradientPaint(new Point2D.Float(cx, cy), Math.max(1f, gr),
			new float[]{0f, 1f}, new Color[]{new Color(166, 77, 255, (int) (120 * pulse)), new Color(166, 77, 255, 0)}));
		g.fillOval((int) (cx - gr), (int) (cy - gr), (int) (gr * 2), (int) (gr * 2));

		AffineTransform saved = g.getTransform();
		Composite comp = g.getComposite();
		float baseAlpha = comp instanceof AlphaComposite ? ((AlphaComposite) comp).getAlpha() : 1f;
		g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, baseAlpha * popAlpha));
		g.translate(cx, cy);
		g.rotate(rot);
		g.scale(scale, scale);
		g.translate(-bw / 2, -bh / 2);

		g.drawImage(banner, 0, 0, (int) bw, (int) bh, null);

		// Barrido de luz sobre el banner (entre 0.9 s y 1.7 s, y otro suave a los 3.2 s)
		paintShine(g, banner, (int) bw, (int) bh, t, 900, 800);
		paintShine(g, banner, (int) bw, (int) bh, t, 3200, 900);

		// Texto dinámico dentro de la placa
		if (t > 650)
		{
			float p = easeOutCubic(Math.min(1f, (t - 650) / 450f));
			g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, baseAlpha * popAlpha * p));
			paintPlaqueText(g, bw, bh, dryAt, item, base);
		}

		g.setTransform(saved);
		g.setComposite(comp);
	}

	private static void paintShine(Graphics2D g, BufferedImage banner, int bw, int bh, long t, long start, long dur)
	{
		if (t < start || t > start + dur || bw <= 0 || bh <= 0)
		{
			return;
		}
		float p = (t - start) / (float) dur;
		BufferedImage buf = new BufferedImage(bw, bh, BufferedImage.TYPE_INT_ARGB);
		Graphics2D b = buf.createGraphics();
		b.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		b.drawImage(banner, 0, 0, bw, bh, null);
		b.setComposite(AlphaComposite.SrcIn); // solo donde hay banner
		float x = -bw * 0.4f + p * bw * 1.8f;
		float band = bw * 0.18f;
		b.setPaint(new GradientPaint(x - band, 0, new Color(255, 255, 255, 0), x, 0, new Color(255, 255, 255, 170), true));
		b.transform(AffineTransform.getShearInstance(-0.35, 0));
		b.fillRect((int) (x - band), -bh, (int) (band * 2), bh * 3);
		b.dispose();
		g.drawImage(buf, 0, 0, null);
	}

	private static void paintPlaqueText(Graphics2D g, float bw, float bh, int dryAt, String item, Font base)
	{
		float pcx = bw * PLAQUE_CX;
		float pcy = bh * PLAQUE_CY;
		float maxW = bw * PLAQUE_W * 0.94f;
		float size = bh * PLAQUE_H * 1.05f;

		// Si la fuente no tiene la flecha, se usa ">" para que no salga un cuadrito
		String arrow = base.canDisplay('\u2192') ? " \u2192 " : " > ";
		String left = "Dry " + dryAt + arrow;
		String zero = "0";
		// Solo los drys: el aviso sale antes de abrir el cofre, así que no se sabe qué purple es
		String right = "";

		Font f = base.deriveFont(Font.BOLD, size);
		FontMetrics fm = g.getFontMetrics(f);
		float total = fm.stringWidth(left) + fm.stringWidth(zero) * 1.15f + fm.stringWidth(right);
		if (total > maxW)
		{
			size *= maxW / total;
			f = base.deriveFont(Font.BOLD, size);
			fm = g.getFontMetrics(f);
			total = fm.stringWidth(left) + fm.stringWidth(zero) * 1.15f + fm.stringWidth(right);
		}
		float x = pcx - total / 2f;
		float baseline = pcy + (fm.getAscent() - fm.getDescent()) / 2f;

		x = drawOutlined(g, left, f, x, baseline, new Color(0xF2EEF8));
		Font fz = f.deriveFont(size * 1.15f);
		x = drawOutlined(g, zero, fz, x, baseline + size * 0.04f, PURPLE_LIGHT);
		drawOutlined(g, right, f, x, baseline, new Color(0xF2EEF8));
	}

	/** Dibuja texto con contorno oscuro y devuelve la x final. */
	private static float drawOutlined(Graphics2D g, String s, Font f, float x, float y, Color fill)
	{
		if (s.isEmpty())
		{
			return x;
		}
		GlyphVector gv = f.createGlyphVector(g.getFontRenderContext(), s);
		Shape shape = gv.getOutline(x, y);
		g.setStroke(new BasicStroke(Math.max(1.5f, f.getSize2D() * 0.12f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		g.setColor(new Color(10, 4, 20, 230));
		g.draw(shape);
		g.setColor(fill);
		g.fill(shape);
		return x + (float) gv.getLogicalBounds().getWidth();
	}

	private static void paintRays(Graphics2D g, float cx, float cy, long t, float len)
	{
		AffineTransform at = g.getTransform();
		g.translate(cx, cy);
		g.rotate(t / 3000.0);
		float grow = easeOutCubic(Math.min(1f, t / 600f));
		for (int i = 0; i < 18; i++)
		{
			g.rotate(Math.PI * 2 / 18);
			Path2D ray = new Path2D.Float();
			ray.moveTo(0, 0);
			ray.lineTo(len * grow, -len * 0.06f * grow);
			ray.lineTo(len * grow, len * 0.06f * grow);
			ray.closePath();
			g.setPaint(new GradientPaint(0, 0, new Color(190, 120, 255, 70), len * grow, 0, new Color(190, 120, 255, 0)));
			g.fill(ray);
		}
		g.setTransform(at);
	}

	/** Cristales morados y plateados que estallan desde el centro y caen. */
	private static void paintShards(Graphics2D g, int w, int h, long t, boolean front)
	{
		Random rnd = new Random(front ? 7 : 42);
		int n = front ? PARTICLES / 4 : PARTICLES;
		float cx = w / 2f;
		float cy = h * 0.42f;
		AffineTransform at = g.getTransform();
		float s = t / 1000f;
		for (int i = 0; i < n; i++)
		{
			double ang = rnd.nextDouble() * Math.PI * 2;
			float speed = 180 + rnd.nextFloat() * 420;
			float size = (front ? 8 : 5) + rnd.nextFloat() * (front ? 10 : 9);
			float spin = (rnd.nextFloat() - 0.5f) * 10;
			float delay = rnd.nextFloat() * 0.25f;
			Color c = SHARDS[rnd.nextInt(SHARDS.length)];
			float lt = s - delay;
			if (lt < 0)
			{
				continue;
			}
			// estallido con freno + gravedad
			float drag = (float) (1 - Math.exp(-lt * 2.2)) / 2.2f;
			float x = cx + (float) Math.cos(ang) * speed * drag;
			float y = cy + (float) Math.sin(ang) * speed * drag + 140 * lt * lt;
			if (y > h + 30 || x < -30 || x > w + 30)
			{
				continue;
			}
			g.setTransform(at);
			g.translate(x, y);
			g.rotate(spin * lt + i);
			float flip = 0.35f + 0.65f * (float) Math.abs(Math.cos(lt * 4 + i));
			RoundRectangle2D shard = new RoundRectangle2D.Float(-size / 2, -size * flip / 2, size, size * flip,
				size * 0.35f, size * 0.35f);
			g.setColor(c);
			g.fill(shard);
			g.setColor(new Color(255, 255, 255, 110));
			g.fill(new Rectangle2D.Float(-size / 2 + 1, -size * flip / 2 + 1, size * 0.45f, Math.max(1, size * flip * 0.3f)));
		}
		g.setTransform(at);
	}

	/** Versión de respaldo si no se pudo cargar la imagen. */
	private static void paintTextOnly(Graphics2D g, int w, float cx, float cy, long t, int dryAt, String item, Font base)
	{
		float size = Math.max(28f, Math.min(72f, w * 0.10f));
		float scale = easeOutBack(Math.min(1f, t / 650f));
		Font f = base.deriveFont(Font.BOLD, size);
		GlyphVector gv = f.createGlyphVector(g.getFontRenderContext(), "BYE DRYS!");
		Rectangle2D b = gv.getVisualBounds();
		AffineTransform tx = new AffineTransform();
		tx.translate(cx, cy);
		tx.scale(scale, scale);
		tx.translate(-b.getCenterX(), -b.getCenterY());
		Shape shape = tx.createTransformedShape(gv.getOutline());
		g.setStroke(new BasicStroke(6f));
		g.setColor(new Color(20, 10, 30));
		g.draw(shape);
		g.setPaint(new GradientPaint(0, cy - size / 2, Color.WHITE, 0, cy + size / 2, PURPLE));
		g.fill(shape);
		if (t > 500)
		{
			String info = "See you later!!!  Dry " + dryAt + " → 0";
			Font fi = base.deriveFont(Font.BOLD, size * 0.32f);
			int iw = g.getFontMetrics(fi).stringWidth(info);
			drawOutlined(g, info, fi, cx - iw / 2f, cy + size, Color.WHITE);
		}
	}

	private static float easeOutBack(float x)
	{
		float c1 = 1.70158f * 1.3f;
		float c3 = c1 + 1;
		return (float) (1 + c3 * Math.pow(x - 1, 3) + c1 * Math.pow(x - 1, 2));
	}

	private static float easeOutCubic(float x)
	{
		return (float) (1 - Math.pow(1 - x, 3));
	}
}
