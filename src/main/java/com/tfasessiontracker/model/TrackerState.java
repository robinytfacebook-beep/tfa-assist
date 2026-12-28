package com.tfasessiontracker.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * General state that does NOT depend on the day and persists across RuneLite restarts (state.json):
 * dry counters, purple log, per-boss records, and in-progress raid.
 */
public class TrackerState
{
	/** Consecutive completed KC without YOU receiving a purple. Only resets on your own purple. */
	public int personalDry;
	/** Consecutive completed KC without a purple for ANYONE on the team. Resets on any purple. */
	public int teamDry;
	public int longestPersonalDry;
	public int longestTeamDry;
	/** Total completed TFA KC recorded by the plugin (all sessions). */
	public int totalKc;

	/** Purple history (personal and team), ordered oldest to newest. */
	public List<PurpleEntry> purples = new ArrayList<>();

	/** Records per boss (lowercase key). */
	public Map<String, BossStat> bossStats = new HashMap<>();
	/** Fastest full KC (ms). 0 = no data. */
	public long bestRaidMs;

	/** Raid in progress when last saved (to resume it if the client closed). */
	public RaidRecord inProgress;
	public long lastSeenMs;

	/** Older versions stored a single counter; migrated to personalDry on load. */
	@Deprecated
	public Integer dryStreak;
}
