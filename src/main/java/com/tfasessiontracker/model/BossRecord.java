package com.tfasessiontracker.model;

/** Tiempo de un jefe dentro de una raid (desde el primer golpe hasta su muerte). */
public class BossRecord
{
	public String name;
	public long startMs;
	public long endMs;
	/** Media histórica de este jefe antes de esta kill (0 = primera vez). */
	public long avgBeforeMs;
	/** Récord antes de esta kill (0 = primera vez). */
	public long bestBeforeMs;
	/** Esta kill batió el récord. */
	public boolean pb;
	/** Tiempo oficial del juego ("Challenge complete ... Duration"), 0 si no llegó. */
	public long officialMs;
	/** Ya se sumó a las estadísticas históricas (para no contarlo dos veces). */
	public boolean statsRecorded;

	public BossRecord()
	{
	}

	public BossRecord(String name, long startMs)
	{
		this.name = name;
		this.startMs = startMs;
	}

	public boolean finished()
	{
		return endMs > 0;
	}

	public long durationMs()
	{
		if (officialMs > 0)
		{
			return officialMs;
		}
		return finished() ? endMs - startMs : 0;
	}
}
