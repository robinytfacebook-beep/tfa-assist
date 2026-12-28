package com.tfasessiontracker;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.runelite.api.ItemComposition;
import net.runelite.client.game.ItemManager;

/** Values items (GE or High Alch) and identifies uniques. Must be called on the client thread. */
public class LootValuator
{
	private final ItemManager itemManager;
	private final TfaSessionConfig config;
	private List<String> uniques = new ArrayList<>();

	public LootValuator(ItemManager itemManager, TfaSessionConfig config)
	{
		this.itemManager = itemManager;
		this.config = config;
		reloadConfig();
	}

	public void reloadConfig()
	{
		uniques = splitLower(TfaConstants.UNIQUES);
	}

	/** Unit price of the item per config, ignoring unique overrides. */
	public long price(int itemId)
	{
		int id = itemManager.canonicalize(itemId);
		if (id == 995) // Coins
		{
			return 1;
		}
		if (config.priceMode() == TfaSessionConfig.PriceMode.HIGH_ALCH)
		{
			return itemManager.getItemComposition(id).getHaPrice();
		}
		return itemManager.getItemPrice(id);
	}

	/** Loot value: if it is a unique with no price, uses the configured fallback value. */
	public long lootValue(int itemId, String name)
	{
		long p = price(itemId);
		if (p <= 0 && isUnique(name))
		{
			return config.untradeableUniqueValue();
		}
		return p;
	}

	public String name(int itemId)
	{
		ItemComposition c = itemManager.getItemComposition(itemManager.canonicalize(itemId));
		return c.getName();
	}

	public boolean isUnique(String name)
	{
		if (name == null)
		{
			return false;
		}
		String n = name.toLowerCase(Locale.ROOT);
		for (String u : uniques)
		{
			if (n.contains(u))
			{
				return true;
			}
		}
		return false;
	}

	static List<String> splitLower(String csv)
	{
		List<String> out = new ArrayList<>();
		if (csv == null)
		{
			return out;
		}
		for (String s : csv.split(","))
		{
			String t = s.trim().toLowerCase(Locale.ROOT);
			if (!t.isEmpty())
			{
				out.add(t);
			}
		}
		return out;
	}
}
