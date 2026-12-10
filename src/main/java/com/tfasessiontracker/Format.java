package com.tfasessiontracker;

import java.util.Locale;

/** Formato corto de GP y tiempos para el panel/overlay. */
public final class Format
{
	private Format()
	{
	}

	public static String gp(long v)
	{
		String sign = v < 0 ? "-" : "";
		long a = Math.abs(v);
		if (a >= 1_000_000_000L)
		{
			return sign + String.format(Locale.US, "%.2fB", a / 1e9);
		}
		if (a >= 1_000_000L)
		{
			return sign + String.format(Locale.US, "%.1fM", a / 1e6);
		}
		if (a >= 1_000L)
		{
			return sign + (a / 1000) + "k";
		}
		return sign + a;
	}

	/** Cantidad compacta: 90000 -> 90k, 1500000 -> 1.5M. */
	public static String qty(long q)
	{
		if (q >= 1_000_000L)
		{
			return String.format(Locale.US, "%.1fM", q / 1e6);
		}
		if (q >= 10_000L)
		{
			return (q / 1000) + "k";
		}
		return String.valueOf(q);
	}

	/** Igual que gp() pero con 2 decimales en millones (para que la resta loot - gastos cuadre). */
	public static String gpPrecise(long v)
	{
		String sign = v < 0 ? "-" : "";
		long a = Math.abs(v);
		if (a >= 1_000_000_000L)
		{
			return sign + String.format(Locale.US, "%.2fB", a / 1e9);
		}
		if (a >= 1_000_000L)
		{
			return sign + String.format(Locale.US, "%.2fM", a / 1e6);
		}
		return gp(v);
	}

	public static String signedGp(long v)
	{
		return (v >= 0 ? "+" : "") + gp(v);
	}

	public static String duration(long ms)
	{
		long t = Math.max(0, ms) / 1000;
		long h = t / 3600;
		long m = (t % 3600) / 60;
		long s = t % 60;
		return h > 0
			? String.format(Locale.US, "%d:%02d:%02d", h, m, s)
			: String.format(Locale.US, "%d:%02d", m, s);
	}

	/** "8:50.40" o "1:08:50.40" -> milisegundos. 0 si no se puede leer. */
	public static long parseGameTime(String s)
	{
		if (s == null)
		{
			return 0;
		}
		try
		{
			String t = s.trim();
			if (t.endsWith("."))
			{
				t = t.substring(0, t.length() - 1);
			}
			String[] parts = t.split(":");
			double secs = Double.parseDouble(parts[parts.length - 1]);
			long total = (long) (secs * 1000);
			if (parts.length >= 2)
			{
				total += Long.parseLong(parts[parts.length - 2]) * 60_000L;
			}
			if (parts.length >= 3)
			{
				total += Long.parseLong(parts[parts.length - 3]) * 3_600_000L;
			}
			return total;
		}
		catch (Exception e)
		{
			return 0;
		}
	}

	/** 1380000 -> "23 min" (redondeando hacia arriba). */
	public static String minutes(long ms)
	{
		long m = (Math.max(0, ms) + 59_999) / 60_000;
		return m + " min";
	}

	public static String percent(long part, long whole)
	{
		if (whole <= 0)
		{
			return "0%";
		}
		return Math.round(part * 100.0 / whole) + "%";
	}
}
