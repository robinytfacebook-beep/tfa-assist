package com.tfasessiontracker.model;

/** A loot item with its valuation at the time it was received. */
public class ItemEntry
{
	public int id;
	public String name;
	public long qty;
	public long unitValue;
	public boolean unique;

	public ItemEntry()
	{
	}

	public ItemEntry(int id, String name, long qty, long unitValue, boolean unique)
	{
		this.id = id;
		this.name = name;
		this.qty = qty;
		this.unitValue = unitValue;
		this.unique = unique;
	}

	public long total()
	{
		return qty * unitValue;
	}
}
