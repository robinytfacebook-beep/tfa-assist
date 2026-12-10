package com.tfasessiontracker;

/** Meta de KC del día y proyección a tu ritmo actual. */
public final class KcGoal
{
	public final int goal;
	public final int done;
	public final int left;
	public final int percent;
	public final boolean reached;
	/** Tiempo estimado para los KC que faltan (tiempo medio por KC). 0 si no hay datos. */
	public final long timeLeftMs;
	/** Neto estimado que harás con los KC que faltan. */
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
