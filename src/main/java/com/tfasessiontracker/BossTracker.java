package com.tfasessiontracker;

import com.tfasessiontracker.model.BossRecord;
import com.tfasessiontracker.model.RaidRecord;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Tiempos por jefe y ruta. Un jefe empieza con el primer hitsplat sobre él
 * y termina cuando muere. El orden en que aparecen forma la ruta de la raid.
 */
public class BossTracker
{
	private List<String> bossNames;
	private String finalBoss;
	private final Map<String, BossRecord> open = new HashMap<>();

	public BossTracker(TfaSessionConfig config)
	{
		reloadConfig(config);
	}

	public void reloadConfig(TfaSessionConfig config)
	{
		// Jefes fijos dentro del plugin (no editables por el usuario)
		bossNames = LootValuator.splitLower(TfaConstants.DEFAULT_BOSSES);
		String f = TfaConstants.DEFAULT_FINAL_BOSS;
		finalBoss = f == null ? "" : f.trim().toLowerCase(Locale.ROOT);
		if (!finalBoss.isEmpty() && !bossNames.contains(finalBoss))
		{
			bossNames.add(finalBoss);
		}
	}

	public void reset()
	{
		open.clear();
	}

	/** @return nombre normalizado del jefe o null si no es un jefe de TFA. */
	private String match(String npcName)
	{
		if (npcName == null)
		{
			return null;
		}
		String n = npcName.toLowerCase(Locale.ROOT);
		for (String b : bossNames)
		{
			if (n.equals(b) || n.startsWith(b))
			{
				return b;
			}
		}
		return null;
	}

	public void onHit(String npcName, long now, RaidRecord raid)
	{
		String key = match(npcName);
		if (key == null || raid == null || open.containsKey(key))
		{
			return;
		}
		for (BossRecord b : raid.bosses)
		{
			if (b.name.equalsIgnoreCase(npcName) && b.finished())
			{
				return; // ya lo matamos en esta raid
			}
		}
		BossRecord rec = new BossRecord(npcName, now);
		raid.bosses.add(rec);
		open.put(key, rec);
	}

	/** @return el registro del jefe que murió (con tiempo cerrado) o null si no era un jefe abierto. */
	public BossRecord onDeath(String npcName, long now)
	{
		String key = match(npcName);
		if (key == null)
		{
			return null;
		}
		BossRecord rec = open.remove(key);
		if (rec != null)
		{
			rec.endMs = now;
		}
		return rec;
	}

	public boolean isFinalBoss(String npcName)
	{
		String key = match(npcName);
		return key != null && !finalBoss.isEmpty() && key.equals(finalBoss);
	}

	/** Clave estable para las estadísticas históricas. */
	public static String statKey(String npcName)
	{
		return npcName == null ? "" : npcName.trim().toLowerCase(Locale.ROOT);
	}

	/** Cierra jefes abiertos (por ejemplo al terminar la raid). */
	public void closeAll(long now)
	{
		for (BossRecord r : open.values())
		{
			if (!r.finished())
			{
				r.endMs = now;
			}
		}
		open.clear();
	}
}
