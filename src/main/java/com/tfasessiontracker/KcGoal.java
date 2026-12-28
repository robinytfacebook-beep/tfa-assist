package com.tfasessiontracker;

/** Daily KC goal and projection at your current pace. */
public final class KcGoal
{
	public final int goal;
	public final int done;
	public final int left;
	public final int percent;
	public final boolean reached;
	/** Estimated time for the remaining KCs (average time per KC). 0 if no data. */
	public final long timeLeftMs;
	/** Estimated net profit from the remaining KCs. */
	public final long netLeft;

	private KcGoal(int goal, int done, long avgKcMs, long netPerKc)
	{
		this.goal = goal;
		this.done = done;
		this.left = Math.max(0, goal - done);
		this.reached = goal > 0 && done >= goal;
		this.percent = goal > 0 ? Math.min(100, done * 100 / goal) : 0;
		this.timeLeftMs = avgKcMs > 0 ? left * avgKcMs : 0;
		this.netLeft = done > 0 ? left * netPerKc : 0;
	}

	public static KcGoal of(DayStats s, int goal)
	{
		return new KcGoal(goal, s.kc, s.avgKcMs, s.netPerKc);
	}
}
