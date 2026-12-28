package com.tfasessiontracker.model;

/** Time spent on a boss within a raid (from the first hit until its death). */
public class BossRecord
{
	public String name;
	public long startMs;
	public long endMs;
	/** Historical average time for this boss before this kill (0 = first time). */
	public long avgBeforeMs;
	/** Personal best before this kill (0 = first time). */
	public long bestBeforeMs;
	/** Whether this kill broke the personal best. */
	public boolean pb;
	/** Official in-game time ("Challenge complete ... Duration"), 0 if not received. */
	public long officialMs;
	/** Whether this kill has already been added to historical stats (to avoid double counting). */
	public boolean statsRecorded;

	public BossRecord()
	{
	}

	public BossRecord(String name, long startMs)
	{
		this.name = name;
		this.startMs = startMs;
	}

	public boolean finished()
	{
		return endMs > 0;
	}

	public long durationMs()
	{
		if (officialMs > 0)
		{
			return officialMs;
		}
		return finished() ? endMs - startMs : 0;
	}
}
