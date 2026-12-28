package com.tfasessiontracker;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class AfkTrackerTest
{
	private static final long T = 600; // one tick
	private static final long AFK = 60_000;
	private static final long BREAK = 15 * 60_000;

	/** Simulates ms of inactivity and returns accumulated [active, afk, break]. */
	private static long[] idle(AfkTracker t, long ms, long[] acc)
	{
		for (long idle = T; idle <= ms; idle += T)
		{
			AfkTracker.Result r = t.tick(idle, T, AFK, BREAK);
			acc[0] += r.activeMs;
			acc[1] += r.afkMs;
			acc[2] += r.breakMs;
		}
		return acc;
	}

	@Test
	public void cortoNoEsAfk()
	{
		long[] a = idle(new AfkTracker(), 30_000, new long[3]);
		assertEquals(30_000, a[0]);
		assertEquals(0, a[1]);
	}

	@Test
	public void cincoMinutosEsAfkEntero()
	{
		long[] a = idle(new AfkTracker(), 5 * 60_000, new long[3]);
		assertEquals(0, a[0]);
		assertEquals(5 * 60_000, a[1]);
		assertEquals(0, a[2]);
	}

	@Test
	public void veinteMinutosEsPausaEntera()
	{
		long[] a = idle(new AfkTracker(), 20 * 60_000, new long[3]);
		assertEquals(0, a[0]);
		assertEquals(0, a[1]);
		assertEquals(20 * 60_000, a[2]);
	}

	@Test
	public void volverAJugarReiniciaElTramo()
	{
		AfkTracker t = new AfkTracker();
		long[] a = idle(t, 2 * 60_000, new long[3]);
		AfkTracker.Result r = t.tick(0, T, AFK, BREAK); // starts moving the mouse again
		a[0] += r.activeMs;
		idle(t, 2 * 60_000, a);
		assertEquals(4 * 60_000, a[1]);
		assertEquals(T, a[0]);
	}
}
