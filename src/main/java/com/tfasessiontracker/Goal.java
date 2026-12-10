package com.tfasessiontracker;

/** Progreso de la meta diaria y proyección a tu ritmo actual. */
public final class Goal
{
	public final long goal;
	public final long remaining;
	public final int percent;
	public final boolean reached;
	/** KC que faltan según tu neto medio por KC (0 si no hay datos). */
	public final int kcLeft;
	/** Tiempo que falta según tu GP/h neto (0 si no hay datos). */
	public final long timeLeftMs;

	private Goal(long goal, long profit, long avgNetPerKc, long gpPerHour)
	{
		this.goal = goal;
		this.remaining = Math.max(0, goal - profit);
		this.reached = goal > 0 && profit >= goal;
		this.percent = goal > 0 ? (int) Math.max(0, Math.min(100, profit * 100 / goal)) : 0;
		this.kcLeft = reached || avgNetPerKc <= 0 ? 0 : (int) Math.ceil((double) remaining / avgNetPerKc);
		this.timeLeftMs = reached || gpPerHour <= 0 ? 0 : (long) (remaining / (double) gpPerHour * 3_600_000L);
	}

	public static Goal of(DayStats s, long goal)
	{
		return new Goal(goal, s.profit, s.netPerKc, s.rateForEstimates);
	}
}
