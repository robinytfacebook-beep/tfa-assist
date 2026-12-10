package com.tfasessiontracker;

import com.tfasessiontracker.model.RaidRecord;
import com.tfasessiontracker.model.SupplyCategory;
import com.tfasessiontracker.model.SupplyEntry;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.runelite.api.ItemComposition;
import net.runelite.client.game.ItemManager;

/**
 * Cuenta el consumo de supplies durante la raid.
 *
 * Cómo funciona:
 * - Se trabaja con inventario + equipo combinados (así equipar/desequipar no cuenta como gasto).
 * - Cada ítem se convierte en "familia" + unidades. Las pociones se cuentan por dosis:
 *   Super restore(4) x2 = familia "Super restore", 8 unidades.
 * - Al entrar se guarda un "presupuesto": lo que traes del banco. Solo lo consumido de ese
 *   presupuesto cuesta GP. Lo que la raid te da dentro (y luego consumes) se cuenta gratis.
 * - Tras una muerte, durante unos ticks, lo que desaparece cuenta como pérdida por muerte.
 *
 * Todas las llamadas deben hacerse en el client thread.
 */
public class SupplyTracker
{
	private static final Pattern DOSE = Pattern.compile("^(.*)\\((\\d)\\)$");

	private final ItemManager itemManager;
	private final LootValuator valuator;

	private final Map<String, Long> budget = new HashMap<>();
	private final Map<String, Long> unitPrice = new HashMap<>();
	private final Map<String, SupplyCategory> categories = new HashMap<>();
	private final Map<String, Integer> icons = new HashMap<>();
	private Map<String, Long> prevUnits = new HashMap<>();
	private boolean active;
	private int deathWindowTicks;

	public SupplyTracker(ItemManager itemManager, LootValuator valuator)
	{
		this.itemManager = itemManager;
		this.valuator = valuator;
	}

	/** Empieza a contar: lo que llevas encima ahora es el presupuesto traído del banco. */
	public void start(Map<Integer, Long> combined)
	{
		budget.clear();
		unitPrice.clear();
		categories.clear();
		icons.clear();
		prevUnits = toUnits(combined, true);
		budget.putAll(prevUnits);
		active = true;
		deathWindowTicks = 0;
	}

	public void stop()
	{
		active = false;
		deathWindowTicks = 0;
	}

	public boolean isActive()
	{
		return active;
	}

	public void beginDeathWindow()
	{
		deathWindowTicks = TfaConstants.DEATH_WINDOW_TICKS;
	}

	public void tick()
	{
		if (deathWindowTicks > 0)
		{
			deathWindowTicks--;
		}
	}

	/** Llamar cuando cambie el inventario o el equipo. */
	public void onChange(Map<Integer, Long> combined, RaidRecord raid)
	{
		if (!active || raid == null)
		{
			return;
		}
		Map<String, Long> now = toUnits(combined, false);
		Map<String, Long> decreases = new HashMap<>();
		Set<String> families = new HashSet<>(prevUnits.keySet());
		for (String fam : families)
		{
			long diff = prevUnits.getOrDefault(fam, 0L) - now.getOrDefault(fam, 0L);
			if (diff > 0)
			{
				decreases.put(fam, diff);
			}
		}
		// Tras una muerte, o si desaparece mucho de golpe (muerte no detectada, guardar objetos...),
		// no es gasto: los objetos se fueron a la retrieval o a otro sitio.
		if (deathWindowTicks > 0 || ConsumptionRules.isBulkRemoval(decreases, categories))
		{
			for (Map.Entry<String, Long> e : decreases.entrySet())
			{
				registerDeathLoss(e.getKey(), e.getValue(), raid);
			}
			// Lo que desapareció ya no es presupuesto: si vuelve (al recuperarlo) no se cobra al gastarlo
			for (Map.Entry<String, Long> e : decreases.entrySet())
			{
				budget.put(e.getKey(), Math.max(0, budget.getOrDefault(e.getKey(), 0L) - e.getValue()));
			}
		}
		else
		{
			for (Map.Entry<String, Long> e : decreases.entrySet())
			{
				consume(e.getKey(), e.getValue(), raid);
			}
		}
		prevUnits = now;
	}

	private void consume(String fam, long diff, RaidRecord raid)
	{
		// Solo cuentan los supplies de verdad. Coins, equipo y objetos varios (categoría Otros)
		// pueden salir del inventario por otros motivos (pagar, guardar, tirar) y no son gasto.
		if (categories.getOrDefault(fam, SupplyCategory.OTHER) == SupplyCategory.OTHER)
		{
			return;
		}
		long b = budget.getOrDefault(fam, 0L);
		long billable = Math.min(diff, b);
		budget.put(fam, b - billable);
		long free = diff - billable;
		long cost = billable * unitPrice.getOrDefault(fam, 0L);

		SupplyEntry e = raid.supplies.get(fam);
		if (e == null)
		{
			e = new SupplyEntry(fam, categories.getOrDefault(fam, SupplyCategory.OTHER));
			e.iconId = icons.getOrDefault(fam, 0);
			raid.supplies.put(fam, e);
		}
		e.units += billable;
		e.freeUnits += free;
		e.cost += cost;
		raid.supplyCost += cost;
	}

	private void registerDeathLoss(String fam, long diff, RaidRecord raid)
	{
		if (fam.equalsIgnoreCase("Coins") || fam.equalsIgnoreCase("Platinum token"))
		{
			return;
		}
		// Al morir, los objetos que desaparecen van a la retrieval y no son gasto de supplies.
		// El coste de la muerte es la tarifa fija (Death fee) que suma el plugin al detectar la muerte.
	}

	/**
	 * Convierte ítems a familias/unidades. Con register=true guarda precio unitario
	 * y categoría de cada familia (solo al empezar: es lo traído del banco).
	 */
	private Map<String, Long> toUnits(Map<Integer, Long> combined, boolean register)
	{
		Map<String, Long> units = new HashMap<>();
		Map<String, Integer> bestDose = new HashMap<>();
		for (Map.Entry<Integer, Long> it : combined.entrySet())
		{
			int id = it.getKey();
			long qty = it.getValue();
			ItemComposition comp = itemManager.getItemComposition(id);
			String name = comp.getName();
			if (name == null || name.equalsIgnoreCase("null"))
			{
				continue;
			}

			String fam = name;
			int dose = 1;
			Matcher m = DOSE.matcher(name);
			if (m.matches())
			{
				fam = m.group(1).trim();
				dose = Integer.parseInt(m.group(2));
			}
			units.merge(fam, qty * dose, Long::sum);

			if (register)
			{
				// Precio por unidad: se toma de la variante con más dosis (la más líquida en el GE)
				if (dose >= bestDose.getOrDefault(fam, 0))
				{
					bestDose.put(fam, dose);
					unitPrice.put(fam, Math.max(0, valuator.price(id)) / Math.max(1, dose));
				}
				categories.putIfAbsent(fam, categorize(fam, comp));
				icons.putIfAbsent(fam, id);
			}
		}
		return units;
	}

	static SupplyCategory categorize(String fam, ItemComposition comp)
	{
		String n = fam.toLowerCase(Locale.ROOT);
		if (n.contains("restore") || n.contains("prayer potion") || n.contains("prayer regeneration")
			|| n.contains("sanfew"))
		{
			return SupplyCategory.RESTORES;
		}
		if (n.contains("brew"))
		{
			return SupplyCategory.BREWS;
		}
		if (n.contains("bolts"))
		{
			return SupplyCategory.BOLTS;
		}
		if (n.endsWith("arrow") || n.endsWith("arrows") || n.contains("dart") || n.contains("javelin")
			|| n.contains("knife") || n.contains("thrownaxe") || n.contains("chinchompa"))
		{
			return SupplyCategory.AMMO;
		}
		if (n.endsWith(" rune"))
		{
			return SupplyCategory.RUNES;
		}
		if (n.contains("zulrah's scales") || n.contains("charge") || n.contains("blood rune"))
		{
			return SupplyCategory.CHARGES;
		}
		String[] actions = comp.getInventoryActions();
		if (actions != null)
		{
			for (String a : actions)
			{
				if ("Eat".equalsIgnoreCase(a))
				{
					return SupplyCategory.FOOD;
				}
				if ("Drink".equalsIgnoreCase(a))
				{
					return SupplyCategory.BOOSTS;
				}
			}
		}
		return SupplyCategory.OTHER;
	}
}
