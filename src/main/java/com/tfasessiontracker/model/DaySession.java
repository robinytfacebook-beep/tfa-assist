package com.tfasessiontracker.model;

import java.util.ArrayList;
import java.util.List;

/** One day's session: raids plus time counters. Saved as day-yyyy-MM-dd.json */
public class DaySession
{
	public String date;
	public List<RaidRecord> raids = new ArrayList<>();

	/** Logged-in time with input (not AFK). */
	public long activeMs;
	public long afkRaidMs;
	public long afkLobbyMs;
	public long afkOutsideMs;
	/** Long breaks (stepped away from the PC). Not counted as AFK or wasted time. */
	public long breakMs;
	/** Daily KC goal (0 = no goal). Set from the panel. */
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

	/** AFK time inside TFA (raid + lobby): counts as wasted time. */
	public long afkTfaMs()
	{
		return afkRaidMs + afkLobbyMs;
	}
}
