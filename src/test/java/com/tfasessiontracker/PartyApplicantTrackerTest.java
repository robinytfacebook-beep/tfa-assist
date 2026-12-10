package com.tfasessiontracker;

import com.tfasessiontracker.PartyApplicantTracker.ParsedRow;
import com.tfasessiontracker.PartyApplicantTracker.SyncResult;
import com.tfasessiontracker.PartyApplicantTracker.WidgetCell;
import com.tfasessiontracker.model.PartyApplicant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class PartyApplicantTrackerTest
{
	private static WidgetCell textCell(int x, int y, String text)
	{
		return new WidgetCell(x, y, true, text, "", null);
	}

	@Test
	public void parsesApplicantRowsIgnoringHeadersAndEmptyPlaceholders()
	{
		List<WidgetCell> cells = new ArrayList<>();
		// Header row (y=0)
		cells.add(textCell(10, 0, "NAME"));
		cells.add(textCell(80, 0, "CMB"));
		// Placeholder row (y=20)
		cells.add(textCell(10, 20, "No current applicants."));
		// Real applicant row (y=40) with color tags + nbsp + 11 columns
		cells.add(textCell(10, 40, "<col=ffffff>Mr\u00A0Nose</col>"));
		cells.add(textCell(90, 40, "124"));
		cells.add(textCell(120, 40, "99"));
		cells.add(textCell(140, 40, "99"));
		cells.add(textCell(160, 40, "99"));
		cells.add(textCell(180, 40, "99"));
		cells.add(textCell(200, 40, "99"));
		cells.add(textCell(220, 40, "99"));
		cells.add(textCell(240, 40, "82"));
		cells.add(textCell(270, 40, "596"));
		cells.add(textCell(310, 40, "12"));

		List<ParsedRow> rows = PartyApplicantTracker.parseApplicantRows(cells);
		assertEquals(1, rows.size());
		assertEquals("Mr Nose", rows.get(0).name);
		assertEquals(Integer.valueOf(124), rows.get(0).combatLevel);
		assertEquals(Integer.valueOf(596), rows.get(0).normalKc);
		assertEquals(Integer.valueOf(12), rows.get(0).practiceKc);
	}

	@Test
	public void parsesApplicantViaActionRowFallback()
	{
		List<WidgetCell> cells = Collections.singletonList(
			new WidgetCell(0, 20, false, null, "<col=ff9040>BkZasker</col>", new String[]{"Accept", "Reject"})
		);
		List<ParsedRow> rows = PartyApplicantTracker.parseApplicantRows(cells);
		assertEquals(1, rows.size());
		assertEquals("BkZasker", rows.get(0).name);
		assertNull(rows.get(0).combatLevel);
	}

	@Test
	public void preservesCachedGearWhenApplicantLeavesRangeAndRemovesWhenGoneFromBoard()
	{
		PartyApplicantTracker tracker = new PartyApplicantTracker();
		SyncResult r1 = tracker.syncFromBoard(
			Arrays.asList(new ParsedRow("Mr Nose", 124, 596, 0), new ParsedRow("ZLS", 126, 189, 0)), 1000L);
		assertTrue(r1.changed);
		assertTrue(r1.hasNewApplicant);
		assertEquals(2, tracker.size());

		Map<String, List<PartyApplicant.GearItem>> nearby = new HashMap<>();
		nearby.put("mr nose", Arrays.asList(
			new PartyApplicant.GearItem("Head", 27235, "Masori mask (f)", 30_000_000L),
			new PartyApplicant.GearItem("Weapon", 20997, "Twisted bow", 1_600_000_000L)
		));
		assertTrue(tracker.updateNearbyGear(nearby, 2000L));

		// Mr Nose se aleja temporalmente -> nearby=false pero gearSeen sigue true y conserva su equipo
		assertTrue(tracker.updateNearbyGear(Collections.emptyMap(), 3000L));
		PartyApplicant mrNose = tracker.snapshot().get(0);
		assertFalse(mrNose.nearby);
		assertTrue(mrNose.gearSeen);
		assertEquals(2, mrNose.gear.size());
		assertEquals(1_630_000_000L, mrNose.totalGearValue);

		// ZLS sale del tablero de aplicantes -> se elimina, Mr Nose se mantiene
		SyncResult r2 = tracker.syncFromBoard(
			Collections.singletonList(new ParsedRow("Mr Nose", 124, 596, 0)), 4000L);
		assertTrue(r2.changed);
		assertFalse(r2.hasNewApplicant);
		assertEquals(1, tracker.size());
		assertEquals("Mr Nose", tracker.snapshot().get(0).name);
	}

	@Test
	public void tracksLastFiveLobbyMessagesInAscendingOrder()
	{
		PartyApplicantTracker tracker = new PartyApplicantTracker();
		for (int i = 1; i <= 7; i++)
		{
			tracker.recordLobbyMessage("Mr\u00A0Nose", "msg " + i);
		}
		assertTrue(tracker.onChatApplied("Mr Nose", 1000L));
		List<String> msgs = tracker.snapshot().get(0).messages;
		assertEquals(Arrays.asList("msg 3", "msg 4", "msg 5", "msg 6", "msg 7"), msgs);

		// Mensaje adicional mientras ya es aplicante
		assertTrue(tracker.recordLobbyMessage("Mr Nose", "Rdps"));
		assertEquals(Arrays.asList("msg 4", "msg 5", "msg 6", "msg 7", "Rdps"),
			tracker.snapshot().get(0).messages);
	}

	@Test
	public void extractsAppliedAndJoinedNamesFromGameMessages()
	{
		assertEquals("Mr Nose", PartyApplicantTracker.extractAppliedPlayer("Mr\u00A0Nose has applied to join your party."));
		assertEquals("BkZasker", PartyApplicantTracker.extractJoinedPlayer("BkZasker has joined your party."));
		assertNull(PartyApplicantTracker.extractAppliedPlayer("Welcome to Old School RuneScape."));
	}

	@Test
	public void syncsPartyMembersExcludingLocalPlayerAndListsApplicantsFirst()
	{
		PartyApplicantTracker tracker = new PartyApplicantTracker();
		tracker.syncFromBoard(Collections.singletonList(new ParsedRow("Mr Nose", 124, 596, 0)), 1000L);
		SyncResult memberRes = tracker.syncMembersFromBoard(
			Arrays.asList(new ParsedRow("Clks", 126, 200, 0), new ParsedRow("BkZasker", 126, 401, 2)),
			"clks", 1500L);
		assertTrue(memberRes.changed);
		assertTrue(memberRes.hasNewApplicant);
		assertEquals(2, tracker.size());

		List<PartyApplicant> snap = tracker.snapshot();
		assertEquals(PartyApplicant.Role.APPLICANT, snap.get(0).role);
		assertEquals("Mr Nose", snap.get(0).name);
		assertEquals(PartyApplicant.Role.MEMBER, snap.get(1).role);
		assertEquals("BkZasker", snap.get(1).name);

		Map<String, List<PartyApplicant.GearItem>> nearby = new HashMap<>();
		nearby.put("bkzasker", Collections.singletonList(
			new PartyApplicant.GearItem("Weapon", 22325, "Scythe of vitur", 1_400_000_000L)));
		assertTrue(tracker.updateNearbyGear(nearby, 2000L));
		assertTrue(tracker.snapshot().get(1).gearSeen);
		assertEquals(1_400_000_000L, tracker.snapshot().get(1).totalGearValue);
	}

	@Test
	public void parsesMemberViaKickActionFallback()
	{
		List<WidgetCell> cells = Collections.singletonList(
			new WidgetCell(0, 20, false, null, "<col=ffffff>ZLS</col>", new String[]{"Kick"})
		);
		List<ParsedRow> rows = PartyApplicantTracker.parseApplicantRows(cells);
		assertEquals(1, rows.size());
		assertEquals("ZLS", rows.get(0).name);
	}
}
