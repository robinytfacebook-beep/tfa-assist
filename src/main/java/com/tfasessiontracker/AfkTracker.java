package com.tfasessiontracker;

/**
 * Classifies each tick as active, AFK, or break based on idle time (no mouse/keyboard input):
 * - Below the AFK threshold                       -> active
 * - Between the AFK threshold and break threshold -> AFK (wasted time)
 * - At or above the break threshold               -> break (away from PC; not counted as wasted time)
 *
 * When crossing each threshold, the previous idle stretch is reclassified in full so that
 * the entire period without input counts in a single bucket (with no leftover "active" or "AFK" slivers).
 */
public class AfkTracker
{
	public static final class Result
	{
		/** May be negative when previously counted time is reclassified. */
		public final long activeMs;
		public final long afkMs;
		public final long breakMs;

		Result(long activeMs, long afkMs, long breakMs)
		{
			this.activeMs = activeMs;
			this.afkMs = afkMs;
			this.breakMs = breakMs;
		}
	}

	private enum State
	{
		ACTIVE, AFK, BREAK
	}

	private State state = State.ACTIVE;
	/** AFK time accumulated in the current idle stretch (to reclassify as break if it continues). */
	private long stretchAfkMs;

	public Result tick(long idleMs, long elapsedMs, long afkThresholdMs, long breakThresholdMs)
	{
		State next = idleMs >= breakThresholdMs ? State.BREAK
			: idleMs >= afkThresholdMs ? State.AFK
			: State.ACTIVE;
		Result r;
		switch (next)
		{
			case BREAK:
				if (state == State.ACTIVE)
				{
					// direct jump (rare): idle wait time previously counted as active moves to break
					long retro = Math.max(0, breakThresholdMs - elapsedMs);
					r = new Result(-retro, 0, retro + elapsedMs);
				}
				else if (state == State.AFK)
				{
					// the AFK time in this stretch is reclassified in full as a break
					r = new Result(0, -stretchAfkMs, stretchAfkMs + elapsedMs);
				}
				else
				{
					r = new Result(0, 0, elapsedMs);
				}
				stretchAfkMs = 0;
				break;
			case AFK:
				if (state == State.ACTIVE)
				{
					long retro = Math.max(0, afkThresholdMs - elapsedMs);
					r = new Result(-retro, retro + elapsedMs, 0);
					stretchAfkMs = retro + elapsedMs;
				}
				else
				{
					// from AFK (or returning from break with no input, rare) keep adding AFK time
					r = new Result(0, elapsedMs, 0);
					stretchAfkMs += elapsedMs;
				}
				break;
			default:
				r = new Result(elapsedMs, 0, 0);
				stretchAfkMs = 0;
		}
		state = next;
		return r;
	}

	public boolean isAfk()
	{
		return state == State.AFK;
	}

	public void reset()
	{
		state = State.ACTIVE;
		stretchAfkMs = 0;
	}
}
