package com.tfasessiontracker;

import com.tfasessiontracker.model.SupplyCategory;
import java.util.Map;

/**
 * Distinguishes actual supply consumption from a bulk removal (death, banking/storing items, etc.).
 *
 * Consumption happens gradually: a dose, a piece of food, a few bolts per shot, or the runes for a spell.
 * On death, a lot disappears at once. A change is NOT consumption if in that same instant:
 * - 3 or more distinct non-rune supply families disappear, or
 * - more than 20 bolts/arrows/darts disappear, or
 * - more than 100 runes of a single type disappear.
 * No RuneLite dependencies so it can be unit tested.
 */
public final class ConsumptionRules
{
	static final int MAX_NON_RUNE_FAMILIES = 2;
	static final long MAX_AMMO_PER_CHANGE = 20;
	static final long MAX_RUNES_PER_CHANGE = 100;

	private ConsumptionRules()
	{
	}

	/**
	 * @param decreases  family -> units removed in this change
	 * @param categories family -> category
	 */
	public static boolean isBulkRemoval(Map<String, Long> decreases, Map<String, SupplyCategory> categories)
	{
		int nonRuneFamilies = 0;
		for (Map.Entry<String, Long> e : decreases.entrySet())
		{
			SupplyCategory c = categories.getOrDefault(e.getKey(), SupplyCategory.OTHER);
			long n = e.getValue();
			if (c == SupplyCategory.OTHER)
			{
				continue; // coins, gear, etc.: excluded from this rule
			}
			if (c == SupplyCategory.RUNES)
			{
				if (n > MAX_RUNES_PER_CHANGE)
				{
					return true;
				}
				continue;
			}
			if ((c == SupplyCategory.BOLTS || c == SupplyCategory.AMMO) && n > MAX_AMMO_PER_CHANGE)
			{
				return true;
			}
			nonRuneFamilies++;
		}
		return nonRuneFamilies > MAX_NON_RUNE_FAMILIES;
	}
}
