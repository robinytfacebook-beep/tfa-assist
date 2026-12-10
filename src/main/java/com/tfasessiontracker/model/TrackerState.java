package com.tfasessiontracker.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Estado general que NO depende del día y sobrevive a cerrar/abrir RuneLite (state.json):
 * contadores de dry, registro de purples, récords por jefe y raid en curso.
 */
public class TrackerState
{
	/** KC completados seguidos sin que TÚ recibas un purple. Solo se reinicia con un purple tuyo. */
	public int personalDry;
	/** KC completados seguidos sin purple para NADIE del equipo. Se reinicia con cualquier purple. */
	public int teamDry;
	public int longestPersonalDry;
	public int longestTeamDry;
	/** KC de TFA completados registrados por el plugin (todas las sesiones). */
	public int totalKc;

	/** Historial de purples (tuyos y del equipo), del más antiguo al más reciente. */
	public List<PurpleEntry> purples = new ArrayList<>();

	/** Récords por jefe (clave en minúsculas). */
	public Map<String, BossStat> bossStats = new HashMap<>();
	/** KC completo más rápido (ms). 0 = sin datos. */
	public long bestRaidMs;

	/** Raid en curso cuando se guardó por última vez (para retomarla si se cerró el cliente). */
	public RaidRecord inProgress;
	public long lastSeenMs;

	/** Versiones antiguas guardaban un único contador; se migra a personalDry al cargar. */
	@Deprecated
	public Integer dryStreak;
}
