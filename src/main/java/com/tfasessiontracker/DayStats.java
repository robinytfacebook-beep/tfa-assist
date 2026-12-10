package com.tfasessiontracker;

import com.tfasessiontracker.model.BossRecord;
import com.tfasessiontracker.model.DaySession;
import com.tfasessiontracker.model.ItemEntry;
import com.tfasessiontracker.model.RaidRecord;
import com.tfasessiontracker.model.SupplyCategory;
import com.tfasessiontracker.model.SupplyEntry;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Métricas calculadas de un día. Inmutable una vez creada. */
public class DayStats
{
	public int kc;
	public int attempts;
	public int abandoned;
	public long lootValue;
	public long supplyCost;
	public long deathLoss;
	public int deaths;
	/** KC completados sin morir tú. */
	public int cleanKc;
	public long profit;

	public final Map<SupplyCategory, Long> categoryCost = new EnumMap<>(SupplyCategory.class);
	/** categoría -> (familia -> [unidades pagadas, coste, unidades gratis, item id del icono]) */
	public final Map<SupplyCategory, Map<String, long[]>> categoryItems = new EnumMap<>(SupplyCategory.class);

	public long activeMs;
	public long afkMs;
	public long afkRaidMs;
	public long afkLobbyMs;
	public long afkOutsideMs;

	/** GP/h neto basado en tiempo de raid. -1 = aún no hay 1 hora de raid (pendiente). */
	public long gpPerHour = -1;
	/** Ritmo usado para estimaciones (AFK, meta): gpPerHour o, si está pendiente, una estimación. */
	public long rateForEstimates;
	/** Tiempo de raid registrado (KC terminados o abandonados). */
	public long raidMs;
	/** Lo que falta para tener 1 hora de raid y mostrar GP/h. */
	public long gpPendingMs;
	/** Neto medio por KC completado. */
	public long netPerKc;
	public long afkTfaMs;
	public long breakMs;
	/** Compatibilidad: igual a gpPerHour (0 si pendiente). */
	public long gpPerHourActive;
	public long gpPerHourTotal;
	public long avgKcMs;
	public long avgSupplyPerKc;
	public long afkGpLost;
	public double raidsLost;
	public int uniques;

	public RaidRecord best;
	public RaidRecord worst;
	public RaidRecord fastest;
	public RaidRecord slowest;

	/** jefe -> [suma ms, kills] */
	public final Map<String, long[]> bossTimes = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
	public String slowestBoss;
	public long slowestBossAvg;

	public static DayStats compute(DaySession day, RaidRecord live, boolean includeDeath, long now)
	{
		DayStats s = new DayStats();
		List<RaidRecord> all = new ArrayList<>(day.raids);
		if (live != null)
		{
			all.add(live);
		}

		long kcDuration = 0;
		for (RaidRecord r : all)
		{
			s.attempts++;
			if (r.abandoned)
			{
				s.abandoned++;
			}
			s.lootValue += r.lootValue();
			s.supplyCost += r.supplyCost;
			s.deathLoss += r.deathLoss;
			s.deaths += r.deaths;
			if (r.clean())
			{
				s.cleanKc++;
			}
			for (ItemEntry e : r.loot)
			{
				if (e.unique)
				{
					s.uniques += (int) e.qty;
				}
			}
			for (SupplyEntry e : r.supplies.values())
			{
				SupplyCategory c = e.category != null ? e.category : SupplyCategory.OTHER;
				s.categoryCost.merge(c, e.cost, Long::sum);
				long[] v = s.categoryItems.computeIfAbsent(c, k -> new LinkedHashMap<>())
					.computeIfAbsent(e.name, k -> new long[4]);
				v[0] += e.units;
				v[1] += e.cost;
				v[2] += e.freeUnits;
				if (v[3] == 0)
				{
					v[3] = e.iconId;
				}
			}
			for (BossRecord b : r.bosses)
			{
				if (b.finished())
				{
					long[] v = s.bossTimes.computeIfAbsent(b.name, k -> new long[2]);
					v[0] += b.durationMs();
					v[1]++;
				}
			}

			if (r.completed)
			{
				s.kc++;
				if (!r.noTiming)
				{
					long d = r.durationMs(now);
					kcDuration += d;
					if (s.fastest == null || d < s.fastest.durationMs(now))
					{
						s.fastest = r;
					}
					if (s.slowest == null || d > s.slowest.durationMs(now))
					{
						s.slowest = r;
					}
				}
				long p = r.profit(includeDeath);
				if (s.best == null || p > s.best.profit(includeDeath))
				{
					s.best = r;
				}
				if (s.worst == null || p < s.worst.profit(includeDeath))
				{
					s.worst = r;
				}
			}
		}

		if (includeDeath && s.deathLoss > 0)
		{
			s.categoryCost.merge(SupplyCategory.DEATHS, s.deathLoss, Long::sum);
		}
		s.profit = s.lootValue - s.supplyCost - (includeDeath ? s.deathLoss : 0);

		s.activeMs = Math.max(0, day.activeMs);
		s.afkRaidMs = day.afkRaidMs;
		s.afkLobbyMs = day.afkLobbyMs;
		s.afkOutsideMs = day.afkOutsideMs;
		s.afkMs = day.afkMs();

		// ---- GP/h y neto por KC: solo con raids terminadas (la raid en curso aún no tiene loot)
		// Cuentan las raids terminadas y también la actual si ya se completó (aún dentro de la sala de cofres)
		long finishedProfit = 0;
		long completedProfit = 0;
		List<RaidRecord> finished = new ArrayList<>(day.raids);
		if (live != null && live.completed)
		{
			finished.add(live);
		}
		for (RaidRecord r : finished)
		{
			long p = r.profit(includeDeath);
			finishedProfit += p;
			if (r.completed)
			{
				completedProfit += p;
			}
			if (!r.noTiming)
			{
				s.raidMs += r.durationMs(now);
			}
		}
		// Neto por KC: solo KC completados (las raids abandonadas no se mezclan)
		s.netPerKc = s.kc > 0 ? completedProfit / s.kc : 0;
		long oneHour = 3_600_000L;
		double raidHours = s.raidMs / (double) oneHour;
		long rawRate = raidHours > 0 ? (long) (finishedProfit / raidHours) : 0;
		if (s.raidMs >= oneHour)
		{
			s.gpPerHour = Math.max(0, rawRate);
			s.gpPendingMs = 0;
		}
		else
		{
			s.gpPerHour = -1;
			s.gpPendingMs = oneHour - s.raidMs;
		}
		s.rateForEstimates = Math.max(0, rawRate);
		s.gpPerHourActive = Math.max(0, s.gpPerHour);
		s.gpPerHourTotal = s.gpPerHourActive;

		int timedKc = 0;
		for (RaidRecord r : all)
		{
			if (r.completed && !r.noTiming)
			{
				timedKc++;
			}
		}
		s.avgKcMs = timedKc > 0 ? kcDuration / timedKc : 0;
		s.avgSupplyPerKc = s.attempts > 0 ? s.supplyCost / s.attempts : 0;

		// ---- AFK: solo cuenta como pérdida el AFK dentro de TFA (raid + lobby); las pausas largas no
		s.afkTfaMs = day.afkTfaMs();
		s.breakMs = day.breakMs;
		s.afkGpLost = (long) (s.rateForEstimates * (s.afkTfaMs / (double) oneHour));
		s.raidsLost = s.avgKcMs > 0 ? (double) s.afkTfaMs / s.avgKcMs : 0;

		for (Map.Entry<String, long[]> e : s.bossTimes.entrySet())
		{
			long avg = e.getValue()[0] / Math.max(1, e.getValue()[1]);
			if (avg > s.slowestBossAvg)
			{
				s.slowestBossAvg = avg;
				s.slowestBoss = e.getKey();
			}
		}
		return s;
	}
}
