package com.tfasessiontracker.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Snapshot of a player who applied to the TFA party: name, board statistics,
 * visible equipped gear, and their recent messages in the lobby.
 */
public class PartyApplicant
{
	public enum Role
	{
		APPLICANT,
		MEMBER
	}

	public static final class GearItem
	{
		public final String slot;
		public final int itemId;
		public final String name;
		public final long value;

		public GearItem(String slot, int itemId, String name, long value)
		{
			this.slot = slot;
			this.itemId = itemId;
			this.name = name;
			this.value = value;
		}

		@Override
		public boolean equals(Object obj)
		{
			if (this == obj)
			{
				return true;
			}
			if (!(obj instanceof GearItem))
			{
				return false;
			}
			GearItem o = (GearItem) obj;
			return itemId == o.itemId && value == o.value
				&& Objects.equals(slot, o.slot) && Objects.equals(name, o.name);
		}

		@Override
		public int hashCode()
		{
			return Objects.hash(slot, itemId, name, value);
		}
	}

	public final String name;
	public final String key;
	public Role role = Role.APPLICANT;
	public Integer combatLevel;
	public Integer normalKc;
	public Integer practiceKc;
	public boolean nearby;
	public boolean gearSeen;
	public long appliedMs;
	public long lastSeenMs;
	public List<GearItem> gear = new ArrayList<>();
	public long totalGearValue;
	public List<String> messages = new ArrayList<>();

	public PartyApplicant(String name, String key)
	{
		this.name = name;
		this.key = key;
	}

	public PartyApplicant copy()
	{
		PartyApplicant c = new PartyApplicant(name, key);
		c.role = role;
		c.combatLevel = combatLevel;
		c.normalKc = normalKc;
		c.practiceKc = practiceKc;
		c.nearby = nearby;
		c.gearSeen = gearSeen;
		c.appliedMs = appliedMs;
		c.lastSeenMs = lastSeenMs;
		c.gear = new ArrayList<>(gear);
		c.totalGearValue = totalGearValue;
		c.messages = new ArrayList<>(messages);
		return c;
	}

	/** Compares only visual fields (ignoring timestamps) to avoid repainting the panel without real changes. */
	public boolean visualEquals(PartyApplicant o)
	{
		if (o == null)
		{
			return false;
		}
		return role == o.role
			&& nearby == o.nearby
			&& gearSeen == o.gearSeen
			&& totalGearValue == o.totalGearValue
			&& Objects.equals(name, o.name)
			&& Objects.equals(key, o.key)
			&& Objects.equals(combatLevel, o.combatLevel)
			&& Objects.equals(normalKc, o.normalKc)
			&& Objects.equals(practiceKc, o.practiceKc)
			&& Objects.equals(gear, o.gear)
			&& Objects.equals(messages, o.messages);
	}
}
