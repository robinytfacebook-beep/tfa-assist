package com.tfasessiontracker.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Everything that happened during a TFA attempt. */
public class RaidRecord
{
	/** Date (yyyy-MM-dd) of the session day this record belongs to. */
	public String day;
	/** Completed KC number within the day (0 if not completed). */
	public int kcDay;
	/** Total in-game KC from the chat message (may be null). */
	public Integer kcTotal;
	public long startMs;
	public long endMs;
	public boolean completed;
	/** The raid was left or failed without completing it. */
	public boolean abandoned;
	/** KC was detected without detecting the start (no timing/supply data). */
	public boolean noTiming;
	public int teamSize = 1;

	public List<BossRecord> bosses = new ArrayList<>();
	public List<ItemEntry> loot = new ArrayList<>();
	public Map<String, SupplyEntry> supplies = new LinkedHashMap<>();

	public long supplyCost;
	/** Your deaths inside the raid. */
	public int deaths;
	/** Deaths by anyone on the team (including you). Used only to determine whether the raid was clean. */
	public int teamDeaths;
	/** true if this record tracked team deaths (older records only tracked yours). */
	public boolean teamDeathsTracked;
	/** The entire team died and the raid ejected you (wipe fee applies). */
	public boolean wiped;
	/**
	 * true on records created with the current cost model (flat fee per wipe).
	 * Older records (false) summed the value of items lost on death and are corrected on load.
	 */
	public boolean feeModel;
	/** Coins observed leaving the inventory after dying (actual death fee paid). */
	public long feePaidObserved;
	/** Fee was set by the wipe rule (not an observed payment); replaced if the actual payment is seen later. */
	public boolean feeEstimated;
	/** Estimated value of items that disappeared from the inventory on death. */
	public long deathLoss;
	public long afkMs;
	/** Loot came from the official LootReceived event (more reliable than the inventory diff). */
	public boolean authoritativeLoot;
	public boolean hadUnique;
	/** Someone on the team (including you) received a purple in this raid. */
	public boolean teamPurple;
	/** Whether dry counters have already been updated with this KC. */
	public boolean dryCounted;
	/** Whether this KC was the fastest recorded. */
	public boolean pb;
	/** Official raid time ("Total completion time"), 0 if not received. */
	public long officialMs;

	/** Raid completed with zero team deaths. */
	public boolean clean()
	{
		int all = teamDeathsTracked ? Math.max(teamDeaths, deaths) : deaths;
		return completed && !wiped && all == 0;
	}

	/** Whether anyone on the team has died in this raid. */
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
