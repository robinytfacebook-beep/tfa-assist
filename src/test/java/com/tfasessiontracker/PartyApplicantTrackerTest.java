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

		// Mr Nose walks away temporarily -> nearby=false but gearSeen stays true and cached gear is preserved
		assertTrue(tracker.updateNearbyGear(Collections.emptyMap(), 3000L));
		PartyApplicant mrNose = tracker.snapshot().get(0);
		assertFalse(mrNose.nearby);
		assertTrue(mrNose.gearSeen);
		assertEquals(2, mrNose.gear.size());
		assertEquals(1_630_000_000L, mrNose.totalGearValue);

		// ZLS leaves the applicant board -> removed, Mr Nose remains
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

		// Additional message while already an applicant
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
	public void removesAcceptedApplicantWhenPresentInMembersBoardOrJoinedChat()
	{
		PartyApplicantTracker tracker = new PartyApplicantTracker();
		tracker.syncFromBoard(
			Arrays.asList(new ParsedRow("Mr Nose", 124, 596, 0), new ParsedRow("Yeffe", 125, 19, 13)), 1000L);
		assertEquals(2, tracker.size());

		// Accepted player appears on the Members board -> removed from Applicants; other members are never added
		assertTrue(tracker.removeAcceptedMembers(
			Arrays.asList(new ParsedRow("Th3GoS", 123, 201, 2), new ParsedRow("Yeffe", 125, 19, 13))));
		assertEquals(1, tracker.size());
		assertEquals("Mr Nose", tracker.snapshot().get(0).name);
		assertEquals(PartyApplicant.Role.APPLICANT, tracker.snapshot().get(0).role);

		// Calling again with no matching applicants returns false
		assertFalse(tracker.removeAcceptedMembers(
			Arrays.asList(new ParsedRow("Th3GoS", 123, 201, 2), new ParsedRow("Yeffe", 125, 19, 13))));

		// Accepted via chat message -> removed immediately
		assertTrue(tracker.onChatJoined("Mr\u00A0Nose"));
		assertEquals(0, tracker.size());
	}

	@Test
	public void removesAllApplicantsWhenBoardBecomesEmptyAndOnWithdrewOrDisband()
	{
		PartyApplicantTracker tracker = new PartyApplicantTracker();
		tracker.syncFromBoard(
			Arrays.asList(new ParsedRow("Mr Nose", 124, 596, 0), new ParsedRow("ZLS", 126, 189, 0)), 1000L);
		assertEquals(2, tracker.size());

		assertEquals("Mr Nose", PartyApplicantTracker.extractWithdrewPlayer("Mr\u00A0Nose has withdrawn their application."));
		assertTrue(tracker.onChatWithdrew("Mr Nose"));
		assertEquals(1, tracker.size());
		assertEquals("ZLS", tracker.snapshot().get(0).name);

		// Empty applicant board removes remaining withdrawn/rejected applicant
		SyncResult emptyRes = tracker.syncFromBoard(Collections.emptyList(), 2000L);
		assertTrue(emptyRes.changed);
		assertFalse(emptyRes.hasNewApplicant);
		assertEquals(0, tracker.size());

		// Party disbanded/left message clears any remaining applicants
		assertTrue(tracker.onChatApplied("BkZasker", 3000L));
		assertTrue(PartyApplicantTracker.isPartyClearedMessage("Your party has been disbanded."));
		assertTrue(tracker.clear());
		assertEquals(0, tracker.size());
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

	@Test
	public void parsesPartyHudNamesAndRemovesAcceptedApplicants()
	{
		PartyApplicantTracker tracker = new PartyApplicantTracker();
		tracker.onChatApplied("Yeffe", 1000L);
		tracker.onChatApplied("Mr Nose", 1000L);
		assertEquals(2, tracker.size());

		List<String> hudNames = PartyApplicantTracker.parsePartyHudNames(
			Collections.singletonList("Party<br>Th3GoS<br><col=ffffff>Yeffe</col><br>-<br>-"));
		assertEquals(Arrays.asList("Th3GoS", "Yeffe"), hudNames);

		assertTrue(tracker.removeAcceptedNames(hudNames));
		assertEquals(1, tracker.size());
		assertEquals("Mr Nose", tracker.snapshot().get(0).name);
	}

	@Test
	public void prunesStaleOffscreenApplicantsWhileKeepingNearbyOnes()
	{
		PartyApplicantTracker tracker = new PartyApplicantTracker();
		tracker.onChatApplied("NearbyGuy", 1000L);
		tracker.onChatApplied("GhostGuy", 1000L);

		Map<String, List<PartyApplicant.GearItem>> nearby = new HashMap<>();
		nearby.put("nearbyguy", Collections.singletonList(
			new PartyApplicant.GearItem("Weapon", 20997, "Twisted bow", 1_600_000_000L)));
		assertTrue(tracker.updateNearbyGear(nearby, 50_000L));

		// Past 90s: GhostGuy expires, NearbyGuy remains
		assertTrue(tracker.pruneStale(100_000L, PartyApplicantTracker.STALE_APPLICANT_MS));
		assertEquals(1, tracker.size());
		assertEquals("NearbyGuy", tracker.snapshot().get(0).name);
		assertFalse(tracker.pruneStale(120_000L, PartyApplicantTracker.STALE_APPLICANT_MS));
	}

	@Test
	public void inspectsOtherPartyWhileBoardOpenAndClearsWhenBackingOutWithoutApplying()
	{
		PartyApplicantTracker tracker = new PartyApplicantTracker();
		SyncResult r1 = tracker.syncInspectedParty(
			Collections.singletonList(new ParsedRow("GoLiftBro", 126, 353, 0)), "clks", 1000L);
		assertTrue(r1.changed);
		assertTrue(r1.hasNewApplicant);
		assertTrue(tracker.isInspectingOtherParty());
		assertEquals(1, tracker.size());
		assertEquals(PartyApplicant.Role.MEMBER, tracker.snapshot().get(0).role);
		assertEquals("GoLiftBro", tracker.snapshot().get(0).name);

		// Closing board or returning to Party List without applying clears immediately
		assertTrue(tracker.clearInspectedIfNotApplied());
		assertFalse(tracker.isInspectingOtherParty());
		assertEquals(0, tracker.size());
	}

	@Test
	public void keepsInspectedPartyAfterApplyingUntilAcceptedOrWithdrawn()
	{
		PartyApplicantTracker tracker = new PartyApplicantTracker();
		tracker.syncInspectedParty(
			Collections.singletonList(new ParsedRow("GoLiftBro", 126, 353, 0)), "clks", 1000L);
		assertTrue(tracker.markAppliedToOtherParty());
		assertTrue(tracker.isAppliedToOtherParty());

		// Closing the board while waiting keeps the inspected party visible
		assertFalse(tracker.clearInspectedIfNotApplied());
		assertEquals(1, tracker.size());

		// Withdrawing/rejection/joining own party clears it cleanly
		assertTrue(tracker.clearInspectedParty());
		assertEquals(0, tracker.size());
		assertFalse(tracker.isInspectingOtherParty());
		assertFalse(tracker.isAppliedToOtherParty());

		assertTrue(PartyApplicantTracker.isSelfAppliedMessage("You have applied to join GoLiftBro's party."));
		assertTrue(PartyApplicantTracker.isSelfApplicationEndedMessage("You have withdrawn your application."));
		assertTrue(PartyApplicantTracker.isSelfApplicationEndedMessage("Your application has been rejected."));
		assertFalse(PartyApplicantTracker.isSelfAppliedMessage("Welcome to Old School RuneScape."));
	}
}
