package com.tfasessiontracker.model;

/**
 * Consumo de una "familia" de supply dentro de una raid.
 * Para pociones la unidad es la dosis (Super restore(4) -> 4 unidades).
 */
public class SupplyEntry
{
	public String name;
	public SupplyCategory category = SupplyCategory.OTHER;
	/** Unidades traídas del banco que se consumieron (cuestan GP). */
	public long units;
	/** Unidades consumidas que dio la propia raid (coste 0). */
	public long freeUnits;
	/** Coste total en GP de las unidades pagadas. */
	public long cost;
	/** Item id usado como icono en el panel. */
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
