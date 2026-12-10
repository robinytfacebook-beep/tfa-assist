package com.tfasessiontracker;

import com.tfasessiontracker.model.SupplyCategory;
import java.util.HashMap;
import java.util.Map;
import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class ConsumptionRulesTest
{
	private static final Map<String, SupplyCategory> CATS = new HashMap<>();
	static
	{
		CATS.put("Saradomin brew", SupplyCategory.BREWS);
		CATS.put("Super restore", SupplyCategory.RESTORES);
		CATS.put("Anglerfish", SupplyCategory.FOOD);
		CATS.put("Cooked karambwan", SupplyCategory.FOOD);
		CATS.put("Divine ranging potion", SupplyCategory.BOOSTS);
		CATS.put("Ruby dragon bolts (e)", SupplyCategory.BOLTS);
		CATS.put("Death rune", SupplyCategory.RUNES);
		CATS.put("Blood rune", SupplyCategory.RUNES);
		CATS.put("Soul rune", SupplyCategory.RUNES);
		CATS.put("Coins", SupplyCategory.OTHER);
	}

	private static Map<String, Long> m(Object... kv)
	{
		Map<String, Long> r = new HashMap<>();
		for (int i = 0; i < kv.length; i += 2)
		{
			r.put((String) kv[i], ((Number) kv[i + 1]).longValue());
		}
		return r;
	}

	@Test
	public void beberUnaDosisEsGasto()
	{
		assertEquals(false, ConsumptionRules.isBulkRemoval(m("Saradomin brew", 1), CATS));
	}

	@Test
	public void comboComidaYPocionEsGasto()
	{
		assertEquals(false, ConsumptionRules.isBulkRemoval(m("Anglerfish", 1, "Cooked karambwan", 1), CATS));
	}

	@Test
	public void dispararUnosBoltsEsGasto()
	{
		assertEquals(false, ConsumptionRules.isBulkRemoval(m("Ruby dragon bolts (e)", 2), CATS));
	}

	@Test
	public void hechizoDeTresRunasEsGasto()
	{
		assertEquals(false, ConsumptionRules.isBulkRemoval(m("Death rune", 1, "Blood rune", 1, "Soul rune", 1), CATS));
	}

	@Test
	public void morirConTodoNoEsGasto()
	{
		assertEquals(true, ConsumptionRules.isBulkRemoval(
			m("Saradomin brew", 16, "Super restore", 12, "Anglerfish", 4, "Divine ranging potion", 4,
				"Ruby dragon bolts (e)", 4000, "Death rune", 500), CATS));
	}

	@Test
	public void quitarTodosLosBoltsNoEsGasto()
	{
		assertEquals(true, ConsumptionRules.isBulkRemoval(m("Ruby dragon bolts (e)", 4000), CATS));
	}

	@Test
	public void muchasRunasDeGolpeNoEsGasto()
	{
		assertEquals(true, ConsumptionRules.isBulkRemoval(m("Death rune", 1000), CATS));
	}

	@Test
	public void tresTiposDeSuppliesDeGolpeNoEsGasto()
	{
		assertEquals(true, ConsumptionRules.isBulkRemoval(m("Saradomin brew", 4, "Super restore", 4, "Anglerfish", 1), CATS));
	}
}
