package com.tfasessiontracker;

import com.tfasessiontracker.model.PurpleEntry;
import com.tfasessiontracker.model.RaidRecord;
import com.tfasessiontracker.model.TrackerState;

/**
 * Dry streak rules (no RuneLite dependencies so they can be unit tested):
 * - Personal dry: consecutive completed KCs without YOUR own purple.
 * - Team dry: consecutive completed KCs without a purple for ANYONE on the team (including you).
 * - Global: does not reset per day or per session, only on a purple.
 * - Event order does not matter (the purple may arrive before or after the KC message).
 */
public final class DryLogic
{
	private DryLogic()
	{
	}

	/** Call once when a KC is completed. */
	public static void onKcCompleted(TrackerState st, RaidRecord r)
	{
		if (r.dryCounted)
		{
			return;
		}
		r.dryCounted = true;
		st.personalDry = r.hadUnique ? 0 : st.personalDry + 1;
		st.teamDry = (r.teamPurple || r.hadUnique) ? 0 : st.teamDry + 1;
		st.longestPersonalDry = Math.max(st.longestPersonalDry, st.personalDry);
		st.longestTeamDry = Math.max(st.longestTeamDry, st.teamDry);
	}

	/** Personal purple. @return the recorded entry, or null if already counted in this raid. */
	public static PurpleEntry onPersonalPurple(TrackerState st, RaidRecord r, String item, String who, String date, long now)
	{
		if (r != null && r.hadUnique)
		{
			return null;
		}
		PurpleEntry e = entry(st, r, item, who, true, date, now);
		if (r != null)
		{
			r.hadUnique = true;
			r.teamPurple = true;
		}
		if (r == null || r.dryCounted)
		{
			st.personalDry = 0;
			st.teamDry = 0;
		}
		return e;
	}

	/** Teammate's purple. @return the recorded entry, or null if a team purple was already recorded in this raid. */
	public static PurpleEntry onTeamPurple(TrackerState st, RaidRecord r, String item, String who, String date, long now)
	{
		if (r != null && r.teamPurple)
		{
			return null;
		}
		PurpleEntry e = entry(st, r, item, who, false, date, now);
		if (r != null)
		{
			r.teamPurple = true;
		}
		if (r == null || r.dryCounted)
		{
			st.teamDry = 0;
		}
		return e;
	}

	private static PurpleEntry entry(TrackerState st, RaidRecord r, String item, String who, boolean personal,
		String date, long now)
	{
		boolean counted = r == null || r.dryCounted;
		PurpleEntry e = new PurpleEntry();
		e.timeMs = now;
		e.date = date;
		e.item = item;
		e.who = who;
		e.personal = personal;
		// If the KC has not been counted yet, add 1 to include it
		e.personalDryAt = counted ? st.personalDry : st.personalDry + 1;
		e.teamDryAt = counted ? st.teamDry : st.teamDry + 1;
		e.kcTotal = r != null ? r.kcTotal : null;
		st.purples.add(e);
		return e;
	}
}
