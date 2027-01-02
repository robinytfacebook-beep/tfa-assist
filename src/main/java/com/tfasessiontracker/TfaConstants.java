package com.tfasessiontracker;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * IDs and text patterns for The Fractured Archive.
 *
 * TFA launched on 2026-10-20: region IDs are NOT yet verified.
 * Fill them in here or (easier) from the plugin settings without recompiling.
 * See README -> "In-game verification".
 */
public final class TfaConstants
{
	private TfaConstants()
	{
	}

	/**
	 * Known raid regions (verified in-game). Not all need to be listed:
	 * when moving from the lobby into the raid instance, the plugin knows you are inside
	 * until you leave the instance.
	 */
	public static final Set<Integer> RAID_REGIONS = Collections.unmodifiableSet(new HashSet<>(java.util.Arrays.asList(16471)));

	/** TFA lobby in the Chasm of Tears (verified in-game). */
	public static final Set<Integer> LOBBY_REGIONS = Collections.unmodifiableSet(new HashSet<>(java.util.Arrays.asList(16470)));

	/** TFA bosses (wiki). Used if the user does not change the list in configuration. */
	public static final String DEFAULT_BOSSES =
		"Archive Guardian, Ezekiel, Bork, Moia, Dreadnoth, Jelly, The Dagon'hai, Dagon'hai, Xarth, Ocellus";
	public static final String DEFAULT_FINAL_BOSS = "Ocellus";

	/** Purples from the unique chest (not editable). Pets and collection log items do not count. */
	public static final String UNIQUES =
		"Rondache, Zorya's tome, Ascension crossbow, Obligator, Fragment of, Archivist's folio";

	/** Text used to identify the raid in messages and in LootReceived. */
	public static final String RAID_KEY = "fractured archive";

	/**
	 * KC message, same format as other raids:
	 * "Your completed Fractured Archive count is: 123." or "Your completed The Fractured Archive count is: 123."
	 */
	public static final Pattern KC_PATTERN =
		Pattern.compile("Your\\s+completed\\s+(.+?)\\s+count\\s+is:?\\s*([\\d,]+)", Pattern.CASE_INSENSITIVE);

	/** Final combat phase of Ocellus (P3: TFA_OCELLUS_P3). */
	public static final int OCELLUS_FINAL_NPC_ID = 16677;
	/** Ocellus IDs that do NOT correspond to the final raid death (pet, intro, P1, P2, sword hitbox). */
	public static final Set<Integer> OCELLUS_NON_FINAL_IDS = Collections.unmodifiableSet(new HashSet<>(
		java.util.Arrays.asList(16631, 16632, 16671, 16672, 16673, 16674, 16675, 16676)));

	/** Ticks after Ocellus P3 dies waiting for the official KC message before falling back. */
	public static final int FINAL_BOSS_FALLBACK_TICKS = 8;
	/** Ticks outside the raid area before closing an already-completed raid (avoids cutting off on a 1-tick load). */
	public static final int COMPLETED_EXIT_TICKS = 3;

	public static boolean isNonFinalOcellus(int npcId)
	{
		return OCELLUS_NON_FINAL_IDS.contains(npcId);
	}

	public static boolean isFinalBossDeath(int npcId, boolean isFinalBossName)
	{
		if (!isFinalBossName || OCELLUS_NON_FINAL_IDS.contains(npcId))
		{
			return false;
		}
		return npcId == OCELLUS_FINAL_NPC_ID || npcId < 0;
	}

	public static String normalizeSpaces(String s)
	{
		return s == null ? "" : s.replace('\u00A0', ' ').trim();
	}

	public static final String DEATH_MESSAGE = "Oh dear, you are dead!";

	/** Purple for any player (verified): "Eztopa found something special: Ascension crossbows" */
	public static final Pattern PURPLE_PATTERN =
		Pattern.compile("^(?<who>.+?) found something special: (?<item>.+?)\\.?$", Pattern.CASE_INSENSITIVE);

	/** Leaving the raid (verified): "You leave the Fractured Archive." */
	public static final String LEAVE_MESSAGE = "You leave the Fractured Archive";

	/** Official time for each boss (verified): "Challenge complete: Ocellus. Duration: 8:50.40. Total: ..." */
	public static final Pattern CHALLENGE_PATTERN =
		Pattern.compile("Challenge complete: (.+?)\\. Duration: ([\\d:.]+)", Pattern.CASE_INSENSITIVE);

	/** Official raid time (verified): "The Fractured Archive: Total completion time: 21:16.20. ..." */
	public static final Pattern TOTAL_TIME_PATTERN =
		Pattern.compile("Fractured Archive: Total completion time: ([\\d:.]+)", Pattern.CASE_INSENSITIVE);

	/** If a boss's "Challenge complete" does not arrive within these ticks after its death, use our own timer. */
	public static final int OFFICIAL_TIME_WAIT_TICKS = 4;

	// Container IDs (stable for years)
	public static final int INVENTORY = 93;
	public static final int EQUIPMENT = 94;
	public static final int BANK = 95;

	// ---------------- Reward room ----------------
	// TFA chests are NPCs (wiki: "Chest (The Fractured Archive)"). TODO verify in-game
	// with "Show region (debug)", which lists nearby chest IDs.

	/** Your regular chest: closed (16733) and open/rift (16735). */
	public static final Set<Integer> CHEST_MINE = Collections.unmodifiableSet(new HashSet<>(java.util.Arrays.asList(16733, 16735)));
	/** Teammates' regular chests: closed (16732) and open/rift (16734). */
	public static final Set<Integer> CHEST_NOT_MINE = Collections.unmodifiableSet(new HashSet<>(java.util.Arrays.asList(16732, 16734)));
	/** Unique chest on the north platform: closed (16730) and open (16731). */
	public static final Set<Integer> CHEST_UNIQUE = Collections.unmodifiableSet(new HashSet<>(java.util.Arrays.asList(16730, 16731)));
	/** Base IDs of the vault chest multi-NPCs (slots 1..8 closed/open). */
	public static final int CHEST_BASE_MIN = 16736;
	public static final int CHEST_BASE_MAX = 16751;
	/** Varbits controlling reward chest states and which one is yours. */
	public static final int VARBIT_VAULT_CHEST_STATE_MIN = 16397;
	public static final int VARBIT_VAULT_CHEST_STATE_MAX = 16404;
	public static final int VARBIT_VAULT_OWN_CHEST = 16433;
	/** After a celebration, do not repeat it during this window (same purple detected via multiple paths). */
	public static final long CELEBRATION_COOLDOWN_MS = 5 * 60_000L;

	public static boolean isVaultChestVarbit(int varbitId)
	{
		return (varbitId >= VARBIT_VAULT_CHEST_STATE_MIN && varbitId <= VARBIT_VAULT_CHEST_STATE_MAX)
			|| varbitId == VARBIT_VAULT_OWN_CHEST;
	}

	// ---------------- Rune pouch ----------------
	// Same varbits used by RuneLite's official RunepouchOverlay.
	// Slot 4 only exists in the Divine rune pouch.

	/** Rune type in each slot (index mapped to item id via the RUNEPOUCH_RUNE enum). */
	public static final int[] RUNE_POUCH_TYPE_VARBITS = {29, 1622, 1623, 14285};
	/** Rune quantity in each slot. */
	public static final int[] RUNE_POUCH_AMOUNT_VARBITS = {1624, 1625, 1626, 14286};
	/** Game enum: rune index -> item id. */
	public static final int RUNE_POUCH_ENUM = 982;

	/** Welcome screen interface ("CLICK HERE TO PLAY"). */
	public static final int WELCOME_SCREEN_GROUP = 378;

	/** Client idle counters are measured in client ticks (20 ms). */
	public static final int CLIENT_TICK_MS = 20;

	/** Game ticks outside the raid before marking it as abandoned (~30 s). */
	public static final int ABANDON_TICKS = 50;

	/** If the client closed mid-raid, resume if you return within this window. */
	public static final long RESUME_WINDOW_MS = 10 * 60 * 1000L;

	/** After dying, if coins leave the inventory within this window, treat it as the death payment. */
	public static final long DEATH_PAYMENT_WINDOW_MS = 10 * 60_000L;
	public static final int COINS = 995;

	/** Default wipe fee (used to fix data saved by older versions). */
	public static final long DEFAULT_WIPE_FEE = 500_000L;

	/** If the raid ends without completion up to 3 min after your death, it is a wipe (whole team died). */
	public static final long WIPE_WINDOW_MS = 3 * 60_000L;

	/** Ticks after dying during which items leaving the inventory do not count as spending (sent to retrieval). */
	public static final int DEATH_WINDOW_TICKS = 20;

	// ---------------- Party board (TFA_PARTYDETAILS = 976) ----------------
	public static final int WIDGET_TFA_PARTY_GROUP = 976;
	public static final int WIDGET_TFA_MEMBERS_PANEL = 63963155;             // 976:19
	public static final int WIDGET_TFA_MEMBERS_LIST_CONTAINER = 63963170;    // 976:34
	public static final int WIDGET_TFA_MEMBERS_LIST = 63963171;              // 976:35
	public static final int WIDGET_TFA_APPLICANTS_PANEL = 63963172;          // 976:36
	public static final int WIDGET_TFA_APPLICANTS_LIST_CONTAINER = 63963187; // 976:51
	public static final int WIDGET_TFA_APPLICANTS_LIST = 63963188;           // 976:52
	public static final int WIDGET_TFA_PARTYLIST_GROUP = 977;                // InterfaceID.TfaPartylist
	public static final int WIDGET_TFA_LOBBY_NAMES = 63897605;               // InterfaceID.TfaLobby.NAMES (975:5)

	public static final Pattern APPLIED_PATTERN =
		Pattern.compile("^(.+?)\\s+has\\s+applied\\s+to\\s+join\\s+your\\s+party\\.?$", Pattern.CASE_INSENSITIVE);
	public static final Pattern JOINED_PARTY_PATTERN =
		Pattern.compile("^(.+?)\\s+has\\s+joined\\s+your\\s+party\\.?$", Pattern.CASE_INSENSITIVE);
	public static final Pattern WITHDREW_APPLICATION_PATTERN =
		Pattern.compile("^(.+?)\\s+has\\s+(?:withdrawn|cancelled|canceled)\\s+(?:their|the)\\s+application.*$", Pattern.CASE_INSENSITIVE);
	public static final Pattern PARTY_CLEARED_PATTERN =
		Pattern.compile("^(?:Your\\s+party\\s+has\\s+been\\s+disbanded|You\\s+have\\s+left\\s+the\\s+party|You\\s+are\\s+no\\s+longer\\s+in\\s+a\\s+party|You\\s+have\\s+been\\s+removed\\s+from\\s+the\\s+party).*$", Pattern.CASE_INSENSITIVE);
	public static final Pattern SELF_APPLIED_PATTERN =
		Pattern.compile("^You\\s+have\\s+applied\\s+to\\s+join\\b.*$", Pattern.CASE_INSENSITIVE);
	public static final Pattern SELF_APPLICATION_ENDED_PATTERN =
		Pattern.compile("^(?:You\\s+have\\s+(?:withdrawn|cancelled|canceled)\\s+your\\s+application|Your\\s+application\\s+(?:has\\s+been\\s+(?:rejected|declined|cancelled|canceled)|was\\s+(?:rejected|declined))|You\\s+have\\s+been\\s+(?:accepted|rejected)).*$", Pattern.CASE_INSENSITIVE);
}
