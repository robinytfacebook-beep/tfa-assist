package com.tfasessiontracker.model;

/** Categorías en las que se agrupa el gasto. */
public enum SupplyCategory
{
	// Icono = item id del juego que representa la categoría
	RESTORES("Restores", 3024),      // Super restore(4)
	BREWS("Brews", 6685),            // Saradomin brew(4)
	BOLTS("Bolts", 21905),           // Dragon bolts
	AMMO("Ammo", 11212),         // Dragon arrow
	FOOD("Food", 13441),           // Anglerfish
	BOOSTS("Boosts", 23733),  // Divine ranging potion(4)
	RUNES("Runes", 560),             // Death rune
	CHARGES("Charges", 12934),        // Zulrah's scales
	DEATHS("Wipes", 964),          // Skull
	OTHER("Other", 995);             // Coins

	private final String label;
	private final int iconItemId;

	SupplyCategory(String label, int iconItemId)
	{
		this.label = label;
		this.iconItemId = iconItemId;
	}

	public int getIconItemId()
	{
		return iconItemId;
	}

	public String getLabel()
	{
		return label;
	}
}
