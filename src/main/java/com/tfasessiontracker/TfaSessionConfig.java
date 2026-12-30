package com.tfasessiontracker;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import net.runelite.client.config.Range;
import net.runelite.client.config.Units;

@ConfigGroup(TfaSessionConfig.GROUP)
public interface TfaSessionConfig extends Config
{
	String GROUP = "tfasessiontracker";

	enum PriceMode
	{
		GE,
		HIGH_ALCH
	}

	enum SoundChoice
	{
		DEFAULT("Default", "bye-drys.wav"),
		CUSTOM("Custom (your file)", null);

		private final String label;
		private final String resource;

		SoundChoice(String label, String resource)
		{
			this.label = label;
			this.resource = resource;
		}

		/** File bundled inside the plugin (null = user's custom sound). */
		public String getResource()
		{
			return resource;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	@ConfigSection(name = "Detection", description = "How the raid is detected", position = 0)
	String detection = "detection";

	@ConfigSection(name = "Values", description = "How loot and supplies are valued", position = 1)
	String values = "values";

	@ConfigSection(name = "Interface", description = "Panel, overlay and chat", position = 3)
	String ui = "ui";

	@ConfigSection(name = "Goals & records", description = "Daily goal, boss records and purples", position = 2)
	String goals = "goals";

	// ---------------- Goals & records ----------------

	@ConfigItem(keyName = "afkBreakMinutes", name = "Long break (min)", position = 7, section = detection,
		description = "Idle longer than this means you left the PC: it counts as a break, not as AFK")
	@Range(min = 2, max = 120)
	default int afkBreakMinutes()
	{
		return 15;
	}

	@ConfigItem(keyName = "goalReminder", name = "Goal reminder on login", position = 0, section = goals,
		description = "After CLICK HERE TO PLAY, shows a short notice: a reminder to set your goal, or your progress if it is set")
	default boolean goalReminder()
	{
		return true;
	}

	@ConfigItem(keyName = "bossChat", name = "Boss times in chat", position = 1, section = goals,
		description = "After each boss, posts its time compared to your average and whether it is a personal best")
	default boolean bossChat()
	{
		return true;
	}

	@ConfigItem(keyName = "celebration", name = "Dry-break celebration", position = 3, section = goals,
		description = "Shows the 'BYE DRYS! See you later!!!' animation when you get a purple")
	default boolean celebration()
	{
		return true;
	}

	@ConfigItem(keyName = "celebrationSeconds", name = "Celebration duration", position = 4, section = goals,
		description = "How long the animation lasts")
	@Range(min = 2, max = 15)
	@Units(Units.SECONDS)
	default int celebrationSeconds()
	{
		return 6;
	}

	@ConfigItem(keyName = "celebrationSound", name = "Celebration sound", position = 5, section = goals,
		description = "Plays a sound when your personal dry ends")
	default boolean celebrationSound()
	{
		return true;
	}

	@ConfigItem(keyName = "celebrationVolume", name = "Volume", position = 6, section = goals,
		description = "Celebration sound volume (0-100)")
	@Range(min = 0, max = 100)
	default int celebrationVolume()
	{
		return 70;
	}

	@ConfigItem(keyName = "soundChoice", name = "Sound", position = 7, section = goals,
		description = "Default sound, or your own WAV file chosen with 'Choose custom sound'")
	default SoundChoice soundChoice()
	{
		return SoundChoice.DEFAULT;
	}

	@ConfigItem(keyName = "chooseCustomSound", name = "Choose custom sound", position = 8, section = goals,
		description = "Turn on to pick a WAV file from your PC. It is copied to the plugin folder and the switch turns off by itself")
	default boolean chooseCustomSound()
	{
		return false;
	}

	@ConfigItem(keyName = "testCelebration", name = "Test celebration", position = 9, section = goals,
		description = "Turn on to preview the celebration and sound. It turns off by itself")
	default boolean testCelebration()
	{
		return false;
	}

	@ConfigItem(keyName = "kcPopup", name = "KC progress popup", position = 10, section = goals,
		description = "After each KC, shows your KC progress bar and goal for a few seconds")
	default boolean kcPopup()
	{
		return true;
	}

	@ConfigItem(keyName = "testKcPopup", name = "Test KC popup", position = 11, section = goals,
		description = "Turn on to preview the KC progress popup ('Keep it up, gamer!'). It turns off by itself")
	default boolean testKcPopup()
	{
		return false;
	}

	// ---------------- Detection ----------------

	@ConfigItem(keyName = "resetDay", name = "Reset today", position = -1, section = detection,
		description = "Turn on to restart today's KC count, net profit, supplies and history. Dry streaks, purples and records are kept. It turns off by itself")
	default boolean resetDay()
	{
		return false;
	}

	@ConfigItem(keyName = "afkThreshold", name = "AFK threshold", position = 0, section = detection,
		description = "Seconds without mouse or keyboard input before you count as AFK")
	@Range(min = 10, max = 900)
	@Units(Units.SECONDS)
	default int afkThresholdSeconds()
	{
		return 60;
	}

	@ConfigItem(keyName = "resetHour", name = "Day reset hour", position = 1, section = detection,
		description = "Local hour (0-23) when a new session day starts")
	@Range(min = 0, max = 23)
	default int resetHour()
	{
		return 0;
	}

	@ConfigItem(keyName = "lootWindowMinutes", name = "Loot window (min)", position = 6, section = detection,
		description = "Minutes after leaving the raid during which new inventory items count as loot (lobby wheelbarrow)")
	@Range(min = 1, max = 30)
	default int lootWindowMinutes()
	{
		return 5;
	}

	// ---------------- Values ----------------

	@ConfigItem(keyName = "priceMode", name = "Price", position = 0, section = values,
		description = "Value items at GE price or High Alch")
	default PriceMode priceMode()
	{
		return PriceMode.GE;
	}

	@ConfigItem(keyName = "untradeableUniqueValue", name = "Untradeable unique value", position = 2, section = values,
		description = "GP value for each untradeable unique (fragments, folio...). 0 = adds nothing to profit")
	default int untradeableUniqueValue()
	{
		return 0;
	}

	@ConfigItem(keyName = "deathFee", name = "Wipe fee", position = 4, section = values,
		description = "GP paid when the whole team dies and the raid sends you out. Dying inside the raid is free. Added to your supplies/costs")
	@Range(min = 0, max = 100_000_000)
	default int deathFee()
	{
		return 500_000;
	}

	@ConfigItem(keyName = "includeDeathLoss", name = "Subtract wipes from profit", position = 3, section = values,
		description = "Counts the wipe fee as a cost (included in Supplies)")
	default boolean includeDeathLoss()
	{
		return true;
	}

	// ---------------- Interface ----------------

	@ConfigItem(keyName = "showOverlay", name = "Show overlay", position = 0, section = ui,
		description = "In-game box. Move it with Alt + drag")
	default boolean showOverlay()
	{
		return true;
	}

	@ConfigItem(keyName = "ovKc", name = "Overlay: KC", position = 1, section = ui, description = "KC completed today")
	default boolean ovKc()
	{
		return true;
	}

	@ConfigItem(keyName = "ovNet", name = "Overlay: Net today", position = 2, section = ui, description = "Net profit today (loot - costs)")
	default boolean ovNet()
	{
		return true;
	}

	@ConfigItem(keyName = "ovGph", name = "Overlay: GP/h", position = 3, section = ui, description = "Net GP/h")
	default boolean ovGph()
	{
		return true;
	}

	@ConfigItem(keyName = "ovSupplies", name = "Overlay: Supplies", position = 4, section = ui, description = "Total supply cost today")
	default boolean ovSupplies()
	{
		return false;
	}

	@ConfigItem(keyName = "ovAvgKc", name = "Overlay: Per KC", position = 5, section = ui, description = "Average net and time per KC")
	default boolean ovAvgKc()
	{
		return false;
	}

	@ConfigItem(keyName = "ovAfk", name = "Overlay: AFK", position = 6, section = ui, description = "AFK time and GP lost")
	default boolean ovAfk()
	{
		return false;
	}

	@ConfigItem(keyName = "ovGoal", name = "Overlay: Goal", position = 7, section = ui, description = "Progress towards today's KC goal")
	default boolean ovGoal()
	{
		return true;
	}

	@ConfigItem(keyName = "ovUniques", name = "Overlay: Personal dry", position = 8, section = ui, description = "KC without a personal purple")
	default boolean ovUniques()
	{
		return true;
	}

	@ConfigItem(keyName = "ovTeamDry", name = "Overlay: Team dry", position = 9, section = ui, description = "KC without a purple for anyone in the team")
	default boolean ovTeamDry()
	{
		return true;
	}

	@ConfigItem(keyName = "ovDeaths", name = "Overlay: Your deaths", position = 10, section = ui, description = "Your deaths inside the raid today")
	default boolean ovDeaths()
	{
		return true;
	}

	@ConfigItem(keyName = "ovClean", name = "Overlay: Clean raids", position = 11, section = ui, description = "Raids completed today where nobody in the team died")
	default boolean ovClean()
	{
		return true;
	}

	@ConfigItem(keyName = "ovLastKc", name = "Overlay: Last KC", position = 12, section = ui, description = "Time and net of your last KC")
	default boolean ovLastKc()
	{
		return false;
	}

	@ConfigItem(keyName = "ovRaidTimer", name = "Overlay: Current raid", position = 13, section = ui, description = "Timer and supply cost of the current raid")
	default boolean ovRaidTimer()
	{
		return true;
	}

	@ConfigItem(keyName = "ovOnlyNearTfa", name = "Overlay only at TFA", position = 14, section = ui,
		description = "Only show the overlay inside the raid or in the lobby")
	default boolean ovOnlyNearTfa()
	{
		return false;
	}

	@ConfigItem(keyName = "chatSummary", name = "Chat summary", position = 15, section = ui,
		description = "After each KC, posts time, KC net and today's net in chat")
	default boolean chatSummary()
	{
		return true;
	}

	@ConfigItem(keyName = "showRegionDebug", name = "Show region (debug)", position = 16, section = ui,
		description = "Shows the current region ID and nearby chests in the overlay")
	default boolean showRegionDebug()
	{
		return false;
	}

	// ---------------- Party gear ----------------

	@ConfigSection(name = "Party gear", description = "Inspect worn gear of players applying to your TFA party", position = 4)
	String party = "party";

	@ConfigItem(keyName = "autoSwitchApplicants", name = "Auto-open Applicants tab", position = 0, section = party,
		description = "Automatically open the TFA sidebar on the Applicants tab when you open the TFA party board or when someone applies (returns to Session on raid entry)")
	default boolean autoSwitchApplicants()
	{
		return true;
	}

	@ConfigItem(keyName = "testApplicants", name = "Test applicants", position = 1, section = party,
		description = "Turn on to preview sample party applicants and their gear. It turns off by itself")
	default boolean testApplicants()
	{
		return false;
	}
}
