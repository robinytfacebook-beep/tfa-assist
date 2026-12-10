package com.tfasessiontracker.model;

/** Estadística histórica de un jefe. */
public class BossStat
{
	public long totalMs;
	public int kills;
	public long bestMs;

	public long avgMs()
	{
		return kills > 0 ? totalMs / kills : 0;
	}
}
