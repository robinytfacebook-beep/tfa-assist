package com.tfasessiontracker.model;

/**
 * Consumption of a supply "family" within a raid.
 * For potions, the unit is a dose (Super restore(4) -> 4 units).
 */
public class SupplyEntry
{
	public String name;
	public SupplyCategory category = SupplyCategory.OTHER;
	/** Units brought from the bank that were consumed (cost GP). */
	public long units;
	/** Units consumed that were provided by the raid itself (cost 0). */
	public long freeUnits;
	/** Total GP cost of the paid units. */
	public long cost;
	/** Item id used as the icon in the panel. */
	public int iconId;

	public SupplyEntry()
	{
	}

	public SupplyEntry(String name, SupplyCategory category)
	{
		this.name = name;
		this.category = category;
	}
}
