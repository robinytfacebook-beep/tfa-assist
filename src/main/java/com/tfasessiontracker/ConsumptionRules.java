package com.tfasessiontracker;

import com.tfasessiontracker.model.SupplyCategory;
import java.util.Map;

/**
 * Distingue gasto real de supplies de una retirada en bloque (muerte, guardar objetos...).
 *
 * Gastar es poco a poco: una dosis, una comida, unos bolts por disparo o las runas de un hechizo.
 * Al morir desaparece mucho de golpe. Un cambio NO es gasto si en ese mismo instante:
 * - desaparecen 3 o más tipos distintos de supplies que no son runas, o
 * - desaparecen más de 20 bolts/flechas/dardos, o
 * - desaparecen más de 100 runas de un tipo.
 * Sin dependencias de RuneLite para poder probarlo.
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
	 * @param decreases familia -> unidades que desaparecieron en este cambio
	 * @param categories familia -> categoría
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
				continue; // coins, equipo, etc.: no cuentan para la regla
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
