package com.tfasessiontracker;

import com.tfasessiontracker.model.PurpleEntry;
import com.tfasessiontracker.model.RaidRecord;
import com.tfasessiontracker.model.TrackerState;

/**
 * Reglas del dry (sin dependencias de RuneLite, para poder probarlas):
 * - Dry personal: KC completados seguidos sin un purple TUYO.
 * - Dry de equipo: KC completados seguidos sin purple para NADIE del equipo (tú incluido).
 * - Es general: no se reinicia por día ni por sesión, solo con un purple.
 * - El orden de los eventos no importa (el purple puede llegar antes o después del mensaje de KC).
 */
public final class DryLogic
{
	private DryLogic()
	{
	}

	/** Llamar una vez al completar el KC. */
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

	/** Purple tuyo. @return la entrada registrada, o null si ya estaba contado en esta raid. */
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

	/** Purple de un compañero. @return la entrada registrada, o null si ya había purple de equipo en esta raid. */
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
		// Si el KC aún no se contó, se suma 1 para incluirlo
		e.personalDryAt = counted ? st.personalDry : st.personalDry + 1;
		e.teamDryAt = counted ? st.teamDry : st.teamDry + 1;
		e.kcTotal = r != null ? r.kcTotal : null;
		st.purples.add(e);
		return e;
	}
}
