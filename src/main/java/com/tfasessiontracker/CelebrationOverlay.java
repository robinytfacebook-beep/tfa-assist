package com.tfasessiontracker;

import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.util.ImageUtil;

/** Celebración a pantalla completa (sobre el viewport del juego) al romper el dry personal. */
public class CelebrationOverlay extends Overlay
{
	private final Client client;
	private final TfaSessionConfig config;

	/** Banner "BYE DRYS!" con la placa vacía (el texto se dibuja en cada celebración). */
	private BufferedImage banner;
	private boolean bannerLoaded;

	private volatile long startMs;
	private volatile int dryAt;

	@Inject
	CelebrationOverlay(Client client, TfaSessionConfig config)
	{
		this.client = client;
		this.config = config;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_WIDGETS);
		setMovable(false);
	}

	/** Solo se muestran los drys: al detectar el cofre aún no se sabe qué purple es. */
	public void play(int dryAt)
	{
		this.dryAt = dryAt;
		this.startMs = System.currentTimeMillis();
	}

	public boolean isPlaying()
	{
		long start = startMs;
		return start != 0 && System.currentTimeMillis() - start <= durationMs();
	}

	private BufferedImage banner()
	{
		if (!bannerLoaded)
		{
			bannerLoaded = true;
			try
			{
				banner = ImageUtil.loadImageResource(CelebrationOverlay.class, "bye-drys-banner.png");
			}
			catch (Exception e)
			{
				banner = null; // se usa la versión solo con texto
			}
		}
		return banner;
	}

	private long durationMs()
	{
		return config.celebrationSeconds() * 1000L;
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
		if (t > durationMs())
		{
			startMs = 0;
			return null;
		}
		Graphics2D g2 = (Graphics2D) g.create();
		try
		{
			g2.translate(client.getViewportXOffset(), client.getViewportYOffset());
			g2.clipRect(0, 0, client.getViewportWidth(), client.getViewportHeight());
			CelebrationPainter.paint(g2, client.getViewportWidth(), client.getViewportHeight(), t, durationMs(),
				dryAt, null, FontManager.getRunescapeBoldFont(), banner());
		}
		finally
		{
			g2.dispose();
		}
		return null;
	}
}
