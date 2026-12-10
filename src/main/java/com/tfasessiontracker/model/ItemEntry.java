package com.tfasessiontracker.model;

/** Un ítem de loot con su valoración en el momento de recibirlo. */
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
