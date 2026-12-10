package com.tfasessiontracker.model;

import java.util.ArrayList;
import java.util.List;

/** Un día de sesión: raids + contadores de tiempo. Se guarda como day-yyyy-MM-dd.json */
public class DaySession
{
	public String date;
	public List<RaidRecord> raids = new ArrayList<>();

	/** Tiempo conectado con input (no AFK). */
	public long activeMs;
	public long afkRaidMs;
	public long afkLobbyMs;
	public long afkOutsideMs;
	/** Pausas largas (te fuiste del PC). No cuentan como AFK ni como tiempo perdido. */
	public long breakMs;
	/** Meta de KC del día (0 = sin meta). Se pone desde el panel. */
	public int goalKc;

	public DaySession()
	{
	}

	public DaySession(String date)
	{
		this.date = date;
	}

	public long afkMs()
	{
		return afkRaidMs + afkLobbyMs + afkOutsideMs;
	}

	/** AFK dentro de TFA (raid + lobby): es el que cuenta como tiempo perdido. */
	public long afkTfaMs()
	{
		return afkRaidMs + afkLobbyMs;
	}
}
