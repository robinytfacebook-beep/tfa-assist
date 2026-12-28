package com.tfasessiontracker;

/**
 * Determines whose purple it is by inspecting only the already-visible in-game vault chest NPCs
 * in the reward room (no hidden or pre-vault data is accessed):
 * - Unique chest (north platform) + NO normal chest of yours -> YOUR purple
 *   (the player receiving the unique has no normal chest, so you cannot open one)
 * - Unique chest + your normal chest                         -> a teammate's purple
 * - No unique chest visible                                  -> keep waiting
 *
 * Both MINE and TEAM wait {@link #SETTLE_TICKS} after the unique chest appears:
 * this avoids false positives (normal chests that finish loading 1 tick later) and false negatives
 * (a previous personal-chest varbit taking 1 tick to clear), celebrating ~1.2s after the unique
 * chest becomes visible in the vault, before opening it.
 * No RuneLite dependencies so it can be unit tested.
 */
public final class ChestLogic
{
	/** Ticks to wait after the unique vault chest NPC becomes visible so all chest NPCs load and settle. */
	public static final int SETTLE_TICKS = 2;

	public enum Result
	{
		/** Cannot decide yet (or no unique chest is visible yet). */
		WAIT,
		MINE,
		TEAM
	}

	private ChestLogic()
	{
	}

	/**
	 * Decisions are based strictly on already-visible in-game vault chest NPCs (no hidden pre-vault data).
	 *
	 * @param unique             the unique vault chest NPC is visible
	 * @param mine               your normal vault chest NPC is visible (closed or open)
	 * @param ticksSinceUnique   ticks elapsed since the unique chest NPC became visible (-1 if not yet seen)
	 */
	public static Result decide(boolean unique, boolean mine, int ticksSinceUnique)
	{
		if (!unique || ticksSinceUnique < SETTLE_TICKS)
		{
			return Result.WAIT;
		}
		return mine ? Result.TEAM : Result.MINE;
	}
}
