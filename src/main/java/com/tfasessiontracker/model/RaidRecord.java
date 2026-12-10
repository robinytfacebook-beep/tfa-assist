package com.tfasessiontracker.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Todo lo que pasó en un intento de TFA. */
public class RaidRecord
{
	/** Fecha (yyyy-MM-dd) del día de sesión al que pertenece. */
	public String day;
	/** Número de KC completado dentro del día (0 si no se completó). */
	public int kcDay;
	/** KC total del juego según el mensaje del chat (puede ser null). */
	public Integer kcTotal;
	public long startMs;
	public long endMs;
	public boolean completed;
	/** Se salió o se perdió la raid sin completarla. */
	public boolean abandoned;
	/** Se detectó el KC sin haber detectado el inicio (sin datos de tiempo/supplies). */
	public boolean noTiming;
	public int teamSize = 1;

	public List<BossRecord> bosses = new ArrayList<>();
	public List<ItemEntry> loot = new ArrayList<>();
	public Map<String, SupplyEntry> supplies = new LinkedHashMap<>();

	public long supplyCost;
	/** Tus muertes dentro de la raid. */
	public int deaths;
	/** Muertes de cualquiera del equipo (tú incluido). Solo se usa para saber si la raid fue clean. */
	public int teamDeaths;
	/** true si este registro contó las muertes del equipo (los antiguos solo contaban las tuyas). */
	public boolean teamDeathsTracked;
	/** Murió todo el equipo y la raid os sacó fuera (se paga la tarifa de wipe). */
	public boolean wiped;
	/**
	 * true en registros creados con el modelo de coste actual (tarifa fija por wipe).
	 * Los registros antiguos (false) sumaban el valor de los objetos perdidos al morir y se corrigen al cargar.
	 */
	public boolean feeModel;
	/** Coins que viste salir del inventario tras morir (pago real por la muerte). */
	public long feePaidObserved;
	/** La tarifa se puso por la regla del wipe (no por un pago visto); se reemplaza si luego se ve el pago. */
	public boolean feeEstimated;
	/** Valor estimado de lo que desapareció del inventario al morir. */
	public long deathLoss;
	public long afkMs;
	/** El loot vino del evento oficial LootReceived (más fiable que el diff de inventario). */
	public boolean authoritativeLoot;
	public boolean hadUnique;
	/** Alguien del equipo (tú incluido) recibió un purple en esta raid. */
	public boolean teamPurple;
	/** Los contadores de dry ya se actualizaron con este KC. */
	public boolean dryCounted;
	/** Este KC fue el más rápido registrado. */
	public boolean pb;
	/** Tiempo oficial de la raid ("Total completion time"), 0 si no llegó. */
	public long officialMs;

	/** Raid completada sin que muriera nadie del equipo. */
	public boolean clean()
	{
		int all = teamDeathsTracked ? Math.max(teamDeaths, deaths) : deaths;
		return completed && !wiped && all == 0;
	}

	/** Alguien del equipo ha muerto ya en esta raid. */
	public boolean anyDeath()
	{
		return deaths > 0 || teamDeaths > 0;
	}

	public long durationMs(long now)
	{
		if (officialMs > 0)
		{
			return officialMs;
		}
		long end = endMs > 0 ? endMs : now;
		return Math.max(0, end - startMs);
	}

	public long lootValue()
	{
		long v = 0;
		for (ItemEntry e : loot)
		{
			v += e.total();
		}
		return v;
	}

	public long profit(boolean includeDeath)
	{
		return lootValue() - supplyCost - (includeDeath ? deathLoss : 0);
	}

	public long freeSupplyUnits()
	{
		long u = 0;
		for (SupplyEntry s : supplies.values())
		{
			u += s.freeUnits;
		}
		return u;
	}
}
