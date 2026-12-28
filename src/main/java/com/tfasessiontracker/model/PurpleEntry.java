package com.tfasessiontracker.model;

/** A recorded purple drop: who received it, what item it was, and after how many dry KC. */
public class PurpleEntry
{
	public long timeMs;
	public String date;
	public String item;
	/** Name of the player who received it (may be null if unknown). */
	public String who;
	/** true if you received it. */
	public boolean personal;
	/** Personal dry KC streak at the time of the drop, including this KC. */
	public int personalDryAt;
	/** Team dry KC streak at the time of the drop, including this KC. */
	public int teamDryAt;
	public Integer kcTotal;
}
