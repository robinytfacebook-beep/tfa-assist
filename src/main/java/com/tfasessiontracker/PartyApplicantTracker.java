package com.tfasessiontracker;

import com.tfasessiontracker.model.PartyApplicant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * State and pure logic for TFA party applicants:
 * - Parses rows from the TFA party board (TFA_PARTYDETAILS = 976).
 * - History of the last 5 lobby messages per player (ascending order [0]..[4]).
 * - Caches visible gear even if the player temporarily moves away.
 * No RuneLite or Swing dependencies so it can be unit-tested.
 */
public class PartyApplicantTracker
{
	public static final int MAX_MESSAGES = 5;
	public static final long STALE_APPLICANT_MS = 90_000L;
	private static final int MAX_LOBBY_PLAYERS = 60;
	private static final Pattern TAG_PATTERN = Pattern.compile("<[^>]*>");
	private static final Pattern WHITESPACE_PATTERN = Pattern.compile("\\s+");
	private static final Pattern NUMERIC_ONLY_PATTERN = Pattern.compile("^[\\d,./\\-+]+$");
	private static final Pattern LINE_BREAK_PATTERN = Pattern.compile("(?i)<br\\s*/?>|\\r?\\n");

	public static final class WidgetCell
	{
		public final int x;
		public final int y;
		public final boolean isText;
		public final String text;
		public final String nameAttr;
		public final String[] actions;

		public WidgetCell(int x, int y, boolean isText, String text, String nameAttr, String[] actions)
		{
			this.x = x;
			this.y = y;
			this.isText = isText;
			this.text = text;
			this.nameAttr = nameAttr;
			this.actions = actions;
		}
	}

	public static final class ParsedRow
	{
		public final String name;
		public final Integer combatLevel;
		public final Integer normalKc;
		public final Integer practiceKc;

		public ParsedRow(String name, Integer combatLevel, Integer normalKc, Integer practiceKc)
		{
			this.name = name;
			this.combatLevel = combatLevel;
			this.normalKc = normalKc;
			this.practiceKc = practiceKc;
		}
	}

	public static final class SyncResult
	{
		public final boolean changed;
		public final boolean hasNewApplicant;

		public SyncResult(boolean changed, boolean hasNewApplicant)
		{
			this.changed = changed;
			this.hasNewApplicant = hasNewApplicant;
		}
	}

	private final Map<String, PartyApplicant> applicants = new LinkedHashMap<>();
	private final Map<String, Deque<String>> lobbyMessages = new LinkedHashMap<>();
	private boolean previewMode;
	private boolean inspectingOtherParty;
	private boolean appliedToOtherParty;

	public static String stripTags(String s)
	{
		return s == null ? "" : TAG_PATTERN.matcher(s).replaceAll("");
	}

	public static String cleanDisplayName(String raw)
	{
		String s = stripTags(raw).replace('\u00A0', ' ');
		return WHITESPACE_PATTERN.matcher(s).replaceAll(" ").trim();
	}

	public static String normalizeName(String raw)
	{
		return cleanDisplayName(raw).toLowerCase(Locale.ROOT);
	}

	public static String extractAppliedPlayer(String normalizedChatMsg)
	{
		if (normalizedChatMsg == null)
		{
			return null;
		}
		Matcher m = TfaConstants.APPLIED_PATTERN.matcher(normalizedChatMsg);
		if (!m.find())
		{
			return null;
		}
		String name = cleanDisplayName(m.group(1));
		return name.isEmpty() ? null : name;
	}

	public static String extractJoinedPlayer(String normalizedChatMsg)
	{
		if (normalizedChatMsg == null)
		{
			return null;
		}
		Matcher m = TfaConstants.JOINED_PARTY_PATTERN.matcher(normalizedChatMsg);
		if (!m.find())
		{
			return null;
		}
		String name = cleanDisplayName(m.group(1));
		return name.isEmpty() ? null : name;
	}

	public static String extractWithdrewPlayer(String normalizedChatMsg)
	{
		if (normalizedChatMsg == null)
		{
			return null;
		}
		Matcher m = TfaConstants.WITHDREW_APPLICATION_PATTERN.matcher(normalizedChatMsg);
		if (!m.find())
		{
			return null;
		}
		String name = cleanDisplayName(m.group(1));
		return name.isEmpty() ? null : name;
	}

	public static boolean isPartyClearedMessage(String normalizedChatMsg)
	{
		return normalizedChatMsg != null && TfaConstants.PARTY_CLEARED_PATTERN.matcher(normalizedChatMsg).find();
	}

	public static boolean isSelfAppliedMessage(String normalizedChatMsg)
	{
		return normalizedChatMsg != null && TfaConstants.SELF_APPLIED_PATTERN.matcher(normalizedChatMsg).find();
	}

	public static boolean isSelfApplicationEndedMessage(String normalizedChatMsg)
	{
		return normalizedChatMsg != null && TfaConstants.SELF_APPLICATION_ENDED_PATTERN.matcher(normalizedChatMsg).find();
	}

	/** Extracts clean player names from the live top-left TFA lobby Party HUD widget text. */
	public static List<String> parsePartyHudNames(List<String> rawTexts)
	{
		if (rawTexts == null || rawTexts.isEmpty())
		{
			return new ArrayList<>();
		}
		Map<String, String> byKey = new LinkedHashMap<>();
		for (String raw : rawTexts)
		{
			if (raw == null || raw.isEmpty())
			{
				continue;
			}
			for (String seg : LINE_BREAK_PATTERN.split(raw))
			{
				String clean = cleanDisplayName(seg);
				if (clean.isEmpty() || "party".equalsIgnoreCase(clean) || "-".equals(clean) || "--".equals(clean)
					|| isPlaceholderOrHeader(clean))
				{
					continue;
				}
				String key = normalizeName(clean);
				if (!key.isEmpty())
				{
					byKey.putIfAbsent(key, clean);
				}
			}
		}
		return new ArrayList<>(byKey.values());
	}

	public static List<ParsedRow> parseApplicantRows(List<WidgetCell> cells)
	{
		Map<String, ParsedRow> byKey = new LinkedHashMap<>();
		if (cells == null || cells.isEmpty())
		{
			return new ArrayList<>();
		}

		List<WidgetCell> textCells = new ArrayList<>();
		for (WidgetCell c : cells)
		{
			if (c != null && c.isText && !cleanDisplayName(c.text).isEmpty())
			{
				textCells.add(c);
			}
		}

		textCells.sort(Comparator.comparingInt((WidgetCell c) -> c.y).thenComparingInt(c -> c.x));
		List<List<WidgetCell>> rows = new ArrayList<>();
		for (WidgetCell c : textCells)
		{
			List<WidgetCell> targetRow = null;
			for (int i = rows.size() - 1; i >= 0; i--)
			{
				List<WidgetCell> row = rows.get(i);
				if (Math.abs(row.get(0).y - c.y) <= 4)
				{
					targetRow = row;
					break;
				}
			}
			if (targetRow == null)
			{
				targetRow = new ArrayList<>();
				rows.add(targetRow);
			}
			targetRow.add(c);
		}

		for (List<WidgetCell> row : rows)
		{
			row.sort(Comparator.comparingInt(c -> c.x));
			String candidate = cleanDisplayName(row.get(0).text);
			if (isPlaceholderOrHeader(candidate))
			{
				continue;
			}
			Integer combat = null;
			if (row.size() > 1)
			{
				Integer cmb = parseIntOrNull(row.get(1).text);
				if (cmb != null && cmb >= 3 && cmb <= 126)
				{
					combat = cmb;
				}
			}
			// Columns in TFA_PARTYDETAILS: [0]=Name, [1]=Cmb, [2..8]=Stats, [9]=NormalKC, [10]=PracticeKC
			Integer normalKc = row.size() >= 10 ? parseIntOrNull(row.get(9).text) : null;
			Integer practiceKc = row.size() >= 11 ? parseIntOrNull(row.get(10).text) : null;
			String key = normalizeName(candidate);
			byKey.putIfAbsent(key, new ParsedRow(candidate, combat, normalKc, practiceKc));
		}

		// Fallback: interactive rows with Accept / Reject actions and widget name attribute
		for (WidgetCell c : cells)
		{
			if (c == null || c.actions == null || c.nameAttr == null || c.nameAttr.isEmpty())
			{
				continue;
			}
			if (!hasApplicantAction(c.actions))
			{
				continue;
			}
			String candidate = cleanDisplayName(c.nameAttr);
			if (isPlaceholderOrHeader(candidate))
			{
				continue;
			}
			String key = normalizeName(candidate);
			byKey.putIfAbsent(key, new ParsedRow(candidate, null, null, null));
		}

		return new ArrayList<>(byKey.values());
	}

	private static boolean hasApplicantAction(String[] actions)
	{
		for (String a : actions)
		{
			if (a == null)
			{
				continue;
			}
			String low = a.toLowerCase(Locale.ROOT);
			if (low.contains("accept") || low.contains("reject") || low.contains("kick"))
			{
				return true;
			}
		}
		return false;
	}

	private static boolean isPlaceholderOrHeader(String text)
	{
		if (text == null || text.isEmpty() || text.length() > 12)
		{
			return true;
		}
		String low = text.toLowerCase(Locale.ROOT);
		return "name".equals(low)
			|| "loading".equals(low)
			|| low.startsWith("no current")
			|| low.startsWith("no applicant")
			|| NUMERIC_ONLY_PATTERN.matcher(text).matches();
	}

	private static Integer parseIntOrNull(String raw)
	{
		String s = cleanDisplayName(raw).replace(",", "");
		if (s.isEmpty() || "-".equals(s))
		{
			return null;
		}
		try
		{
			return Integer.parseInt(s);
		}
		catch (NumberFormatException ex)
		{
			return null;
		}
	}

	public boolean recordLobbyMessage(String senderRaw, String messageRaw)
	{
		String sender = cleanDisplayName(senderRaw);
		String msg = stripTags(messageRaw).replace('\u00A0', ' ').trim();
		if (sender.isEmpty() || msg.isEmpty())
		{
			return false;
		}
		String key = normalizeName(sender);
		Deque<String> deque = lobbyMessages.remove(key);
		if (deque == null)
		{
			deque = new ArrayDeque<>();
		}
		if (deque.size() >= MAX_MESSAGES)
		{
			deque.removeFirst();
		}
		deque.addLast(msg);
		lobbyMessages.put(key, deque);

		while (lobbyMessages.size() > MAX_LOBBY_PLAYERS)
		{
			Iterator<String> it = lobbyMessages.keySet().iterator();
			if (it.hasNext())
			{
				it.next();
				it.remove();
			}
		}

		boolean updatedAny = false;
		List<String> updated = new ArrayList<>(deque);
		if (!previewMode)
		{
			PartyApplicant a = applicants.get(key);
			if (a != null && !Objects.equals(a.messages, updated))
			{
				a.messages = new ArrayList<>(updated);
				updatedAny = true;
			}
		}
		return updatedAny;
	}

	public SyncResult syncFromBoard(List<ParsedRow> rows, long now)
	{
		List<ParsedRow> safeRows = rows == null ? new ArrayList<>() : rows;
		if (previewMode)
		{
			if (safeRows.isEmpty())
			{
				return new SyncResult(false, false);
			}
			previewMode = false;
			applicants.clear();
		}
		if (inspectingOtherParty)
		{
			inspectingOtherParty = false;
			appliedToOtherParty = false;
			applicants.clear();
		}

		boolean hasNew = false;
		Map<String, PartyApplicant> next = new LinkedHashMap<>();
		for (ParsedRow row : safeRows)
		{
			String key = normalizeName(row.name);
			if (key.isEmpty())
			{
				continue;
			}
			PartyApplicant existing = applicants.get(key);
			PartyApplicant updated;
			if (existing != null)
			{
				updated = existing.copy();
			}
			else
			{
				updated = new PartyApplicant(row.name, key);
				updated.appliedMs = now;
				Deque<String> msgs = lobbyMessages.get(key);
				if (msgs != null)
				{
					updated.messages = new ArrayList<>(msgs);
				}
				hasNew = true;
			}
			updated.role = PartyApplicant.Role.APPLICANT;
			updated.lastSeenMs = now;
			if (row.combatLevel != null)
			{
				updated.combatLevel = row.combatLevel;
			}
			if (row.normalKc != null)
			{
				updated.normalKc = row.normalKc;
			}
			if (row.practiceKc != null)
			{
				updated.practiceKc = row.practiceKc;
			}
			next.put(key, updated);
		}

		boolean changed = mapsDiffer(applicants, next);
		if (changed)
		{
			applicants.clear();
			applicants.putAll(next);
		}
		return new SyncResult(changed, hasNew);
	}

	/** Tracks members of another player's party while inspecting/applying to it without a party of your own. */
	public SyncResult syncInspectedParty(List<ParsedRow> memberRows, String localPlayerKey, long now)
	{
		List<ParsedRow> filtered = new ArrayList<>();
		if (memberRows != null)
		{
			for (ParsedRow row : memberRows)
			{
				if (row == null || row.name == null)
				{
					continue;
				}
				String key = normalizeName(row.name);
				if (!key.isEmpty() && (localPlayerKey == null || !localPlayerKey.equals(key)))
				{
					filtered.add(row);
				}
			}
		}
		if (previewMode)
		{
			if (filtered.isEmpty())
			{
				return new SyncResult(false, false);
			}
			previewMode = false;
			applicants.clear();
		}

		boolean hasNew = false;
		boolean overlapsPrevious = false;
		Map<String, PartyApplicant> next = new LinkedHashMap<>();
		for (ParsedRow row : filtered)
		{
			String key = normalizeName(row.name);
			PartyApplicant existing = inspectingOtherParty ? applicants.get(key) : null;
			PartyApplicant updated;
			if (existing != null)
			{
				overlapsPrevious = true;
				updated = existing.copy();
			}
			else
			{
				updated = new PartyApplicant(row.name, key);
				updated.appliedMs = now;
				Deque<String> msgs = lobbyMessages.get(key);
				if (msgs != null)
				{
					updated.messages = new ArrayList<>(msgs);
				}
				hasNew = true;
			}
			updated.role = PartyApplicant.Role.MEMBER;
			updated.lastSeenMs = now;
			if (row.combatLevel != null)
			{
				updated.combatLevel = row.combatLevel;
			}
			if (row.normalKc != null)
			{
				updated.normalKc = row.normalKc;
			}
			if (row.practiceKc != null)
			{
				updated.practiceKc = row.practiceKc;
			}
			next.put(key, updated);
		}

		boolean wasInspecting = inspectingOtherParty;
		boolean changed = !wasInspecting || mapsDiffer(applicants, next);
		if (changed)
		{
			if (!overlapsPrevious)
			{
				appliedToOtherParty = false;
			}
			applicants.clear();
			applicants.putAll(next);
		}
		inspectingOtherParty = !next.isEmpty();
		if (!inspectingOtherParty)
		{
			appliedToOtherParty = false;
		}
		return new SyncResult(changed, hasNew);
	}

	public boolean markAppliedToOtherParty()
	{
		if (inspectingOtherParty && !appliedToOtherParty)
		{
			appliedToOtherParty = true;
			return true;
		}
		return false;
	}

	public boolean clearInspectedIfNotApplied()
	{
		if (inspectingOtherParty && !appliedToOtherParty)
		{
			return clear();
		}
		return false;
	}

	public boolean clearInspectedParty()
	{
		if (inspectingOtherParty)
		{
			return clear();
		}
		return false;
	}

	public boolean isInspectingOtherParty()
	{
		return inspectingOtherParty;
	}

	public boolean isAppliedToOtherParty()
	{
		return appliedToOtherParty;
	}

	public boolean removeAcceptedMembers(List<ParsedRow> memberRows)
	{
		if (previewMode || memberRows == null || memberRows.isEmpty() || applicants.isEmpty())
		{
			return false;
		}
		Set<String> names = new LinkedHashSet<>();
		for (ParsedRow row : memberRows)
		{
			if (row != null && row.name != null)
			{
				names.add(row.name);
			}
		}
		return removeAcceptedNames(names);
	}

	public boolean removeAcceptedNames(Collection<String> memberNames)
	{
		if (previewMode || memberNames == null || memberNames.isEmpty() || applicants.isEmpty())
		{
			return false;
		}
		boolean removed = false;
		for (String name : memberNames)
		{
			String key = normalizeName(name);
			if (!key.isEmpty() && applicants.remove(key) != null)
			{
				removed = true;
			}
		}
		return removed;
	}

	/** Removes applicants who have been unseen and unconfirmed past maxAgeMs while the board is closed. */
	public boolean pruneStale(long now, long maxAgeMs)
	{
		if (previewMode || applicants.isEmpty() || maxAgeMs <= 0)
		{
			return false;
		}
		boolean removed = false;
		Iterator<Map.Entry<String, PartyApplicant>> it = applicants.entrySet().iterator();
		while (it.hasNext())
		{
			PartyApplicant a = it.next().getValue();
			long last = Math.max(a.lastSeenMs, a.appliedMs);
			if (!a.nearby && now - last >= maxAgeMs)
			{
				it.remove();
				removed = true;
			}
		}
		return removed;
	}

	public boolean onChatApplied(String playerNameRaw, long now)
	{
		String name = cleanDisplayName(playerNameRaw);
		if (name.isEmpty())
		{
			return false;
		}
		if (previewMode)
		{
			applicants.clear();
			previewMode = false;
		}
		if (inspectingOtherParty)
		{
			applicants.clear();
			inspectingOtherParty = false;
			appliedToOtherParty = false;
		}
		String key = normalizeName(name);
		if (applicants.containsKey(key))
		{
			PartyApplicant existing = applicants.get(key);
			existing.lastSeenMs = now;
			return false;
		}
		PartyApplicant a = new PartyApplicant(name, key);
		a.role = PartyApplicant.Role.APPLICANT;
		a.appliedMs = now;
		a.lastSeenMs = now;
		Deque<String> msgs = lobbyMessages.get(key);
		if (msgs != null)
		{
			a.messages = new ArrayList<>(msgs);
		}
		applicants.put(key, a);
		return true;
	}

	public boolean removeApplicant(String playerNameRaw)
	{
		String key = normalizeName(playerNameRaw);
		if (key.isEmpty())
		{
			return false;
		}
		return applicants.remove(key) != null;
	}

	public boolean onChatJoined(String playerNameRaw)
	{
		return removeApplicant(playerNameRaw);
	}

	public boolean onChatWithdrew(String playerNameRaw)
	{
		return removeApplicant(playerNameRaw);
	}

	public boolean updateNearbyGear(Map<String, List<PartyApplicant.GearItem>> nearbyByKey, long now)
	{
		if (previewMode || applicants.isEmpty())
		{
			return false;
		}
		return updateGearMap(applicants, nearbyByKey, now);
	}

	private static boolean updateGearMap(Map<String, PartyApplicant> map,
		Map<String, List<PartyApplicant.GearItem>> nearbyByKey, long now)
	{
		boolean changed = false;
		for (PartyApplicant a : map.values())
		{
			List<PartyApplicant.GearItem> seen = nearbyByKey == null ? null : nearbyByKey.get(a.key);
			if (seen != null)
			{
				a.lastSeenMs = now;
				long total = 0;
				for (PartyApplicant.GearItem g : seen)
				{
					if (g.value > 0)
					{
						total += g.value;
					}
				}
				if (!a.nearby || !a.gearSeen || !Objects.equals(a.gear, seen) || a.totalGearValue != total)
				{
					a.nearby = true;
					a.gearSeen = true;
					a.gear = new ArrayList<>(seen);
					a.totalGearValue = total;
					changed = true;
				}
			}
			else if (a.nearby)
			{
				// Moved away: keep cached gear and only set nearby=false
				a.nearby = false;
				changed = true;
			}
		}
		return changed;
	}

	public void setPreviewApplicants(List<PartyApplicant> samples)
	{
		previewMode = true;
		inspectingOtherParty = false;
		appliedToOtherParty = false;
		applicants.clear();
		if (samples != null)
		{
			for (PartyApplicant a : samples)
			{
				if (a != null)
				{
					applicants.put(a.key, a.copy());
				}
			}
		}
	}

	public boolean clear()
	{
		if (applicants.isEmpty() && !previewMode && !inspectingOtherParty && !appliedToOtherParty)
		{
			return false;
		}
		applicants.clear();
		previewMode = false;
		inspectingOtherParty = false;
		appliedToOtherParty = false;
		return true;
	}

	public boolean hasApplicant(String normalizedKey)
	{
		return normalizedKey != null && applicants.containsKey(normalizedKey);
	}

	public int size()
	{
		return applicants.size();
	}

	public boolean isPreviewMode()
	{
		return previewMode;
	}

	public List<PartyApplicant> snapshot()
	{
		List<PartyApplicant> out = new ArrayList<>(applicants.size());
		for (PartyApplicant a : applicants.values())
		{
			out.add(a.copy());
		}
		return out;
	}

	private static boolean mapsDiffer(Map<String, PartyApplicant> a, Map<String, PartyApplicant> b)
	{
		if (a.size() != b.size())
		{
			return true;
		}
		Iterator<Map.Entry<String, PartyApplicant>> ia = a.entrySet().iterator();
		Iterator<Map.Entry<String, PartyApplicant>> ib = b.entrySet().iterator();
		while (ia.hasNext() && ib.hasNext())
		{
			Map.Entry<String, PartyApplicant> ea = ia.next();
			Map.Entry<String, PartyApplicant> eb = ib.next();
			if (!ea.getKey().equals(eb.getKey()) || !ea.getValue().visualEquals(eb.getValue()))
			{
				return true;
			}
		}
		return false;
	}
}
