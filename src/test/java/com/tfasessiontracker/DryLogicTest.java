package com.tfasessiontracker;

import com.tfasessiontracker.model.PurpleEntry;
import com.tfasessiontracker.model.RaidRecord;
import com.tfasessiontracker.model.TrackerState;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import org.junit.Test;

public class DryLogicTest
{
	private static RaidRecord kc(TrackerState st)
	{
		RaidRecord r = new RaidRecord();
		DryLogic.onKcCompleted(st, r);
		return r;
	}

	@Test
	public void sinPurpleSumaAmbos()
	{
		TrackerState st = new TrackerState();
		kc(st);
		kc(st);
		kc(st);
		assertEquals(3, st.personalDry);
		assertEquals(3, st.teamDry);
	}

	@Test
	public void purpleDeCompaneroDespuesDelKc()
	{
		TrackerState st = new TrackerState();
		kc(st);
		RaidRecord r = kc(st);
		PurpleEntry e = DryLogic.onTeamPurple(st, r, "Rondache", "Nutri", "d", 0);
		assertEquals(2, st.personalDry); // your dry streak continues
		assertEquals(0, st.teamDry);     // the team streak resets
		assertEquals(2, e.teamDryAt);
		kc(st);
		assertEquals(3, st.personalDry);
		assertEquals(1, st.teamDry);
	}

	@Test
	public void purpleDeCompaneroAntesDelKc()
	{
		TrackerState st = new TrackerState();
		kc(st);
		RaidRecord r = new RaidRecord();
		PurpleEntry e = DryLogic.onTeamPurple(st, r, "Rondache", "Big siu", "d", 0);
		DryLogic.onKcCompleted(st, r);
		assertEquals(2, st.personalDry);
		assertEquals(0, st.teamDry);
		assertEquals(2, e.teamDryAt);
	}

	@Test
	public void purpleTuyoReiniciaAmbos()
	{
		TrackerState st = new TrackerState();
		kc(st);
		kc(st);
		RaidRecord r = kc(st);
		PurpleEntry e = DryLogic.onPersonalPurple(st, r, "Zorya's tome", "Yo", "d", 0);
		assertEquals(0, st.personalDry);
		assertEquals(0, st.teamDry);
		assertEquals(3, e.personalDryAt);
		assertEquals(3, st.longestPersonalDry);
	}

	@Test
	public void purpleTuyoAntesDelKcYLuegoLoot()
	{
		TrackerState st = new TrackerState();
		kc(st);
		RaidRecord r = new RaidRecord();
		DryLogic.onPersonalPurple(st, r, "Obligator", "Yo", "d", 0); // game message
		DryLogic.onKcCompleted(st, r);
		assertNull(DryLogic.onPersonalPurple(st, r, "Obligator", "Yo", "d", 0)); // loot: not duplicated
		assertEquals(0, st.personalDry);
		assertEquals(0, st.teamDry);
		assertEquals(1, st.purples.size());
	}

	@Test
	public void kcNoSeCuentaDosVeces()
	{
		TrackerState st = new TrackerState();
		RaidRecord r = kc(st);
		DryLogic.onKcCompleted(st, r);
		assertEquals(1, st.personalDry);
	}

	@Test
	public void dosPurplesDeEquipoEnLaMismaRaidSoloUnRegistroDeEquipo()
	{
		TrackerState st = new TrackerState();
		RaidRecord r = kc(st);
		DryLogic.onTeamPurple(st, r, "Rondache", "A", "d", 0);
		assertNull(DryLogic.onTeamPurple(st, r, "Obligator", "B", "d", 0));
		assertEquals(1, st.personalDry);
		assertEquals(0, st.teamDry);
	}

	@Test
	public void purpleDetectadoPorCofreAntesDeAbrirYLuegoMensajeOLoot()
	{
		TrackerState st = new TrackerState();
		kc(st);
		kc(st);
		RaidRecord r = kc(st); // 3 KC without a purple -> personalDry=3, teamDry=3
		assertEquals(3, st.personalDry);
		// Unique chest without own chest: not opened yet, item == null
		PurpleEntry e = DryLogic.onPersonalPurple(st, r, null, "Yo", "d", 0);
		assertEquals(0, st.personalDry);
		assertEquals(0, st.teamDry);
		assertEquals(3, e.personalDryAt);
		// Later when opening the chest, the message/loot arrives with the item name: neither the celebration nor the entry is duplicated
		assertNull(DryLogic.onPersonalPurple(st, r, "Obligator", "Yo", "d", 1));
		assertEquals(1, st.purples.size());
	}
}
