package com.tfasessiontracker;

import com.tfasessiontracker.model.RaidRecord;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import javax.inject.Inject;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.components.LineComponent;
import net.runelite.client.ui.overlay.components.TitleComponent;

/**
 * On-screen game overlay box. Move it with Alt + drag
 * (RuneLite remembers the position). Each line can be toggled in configuration.
 */
public class TfaSessionOverlay extends OverlayPanel
{
	private static final Color PURPLE = new Color(0xB57EDC);
	private static final Color GREEN = new Color(0x3FBF5F);
	private static final Color RED = new Color(0xE05050);
	private static final Color ORANGE = new Color(0xFFB347);

	private final TfaSessionTrackerPlugin plugin;
	private final TfaSessionConfig config;

	@Inject
	TfaSessionOverlay(TfaSessionTrackerPlugin plugin, TfaSessionConfig config)
	{
		super(plugin);
		this.plugin = plugin;
		this.config = config;
		setPosition(OverlayPosition.TOP_LEFT);
		setMovable(true);
		setResizable(true); // Alt + drag edge to resize width (RuneLite remembers it)
		setPreferredSize(new Dimension(150, 0));
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		boolean debug = config.showRegionDebug();
		if (!config.showOverlay() && !debug)
		{
			return null;
		}
		TfaSessionTrackerPlugin.Location loc = plugin.getCurrentLocation();
		boolean nearTfa = loc != TfaSessionTrackerPlugin.Location.OUTSIDE;

		if (config.showOverlay() && (!config.ovOnlyNearTfa() || nearTfa || plugin.getCurrent() != null))
		{
			DayStats s = plugin.getLastStats();
			if (s != null)
			{
				panelComponent.getChildren().add(TitleComponent.builder().text("TFA today").color(PURPLE).build());
				if (config.ovKc())
				{
					line("KC", String.valueOf(s.kc), Color.WHITE);
				}
				if (config.ovNet())
				{
					line("Net", Format.signedGp(s.profit), s.profit >= 0 ? GREEN : RED);
				}
				if (config.ovGph())
				{
					line("GP/h", s.gpPerHour >= 0 ? Format.gp(s.gpPerHour) : "in " + Format.minutes(s.gpPendingMs), Color.WHITE);
				}
				if (config.ovSupplies())
				{
					long gastos = s.supplyCost + (config.includeDeathLoss() ? s.deathLoss : 0);
					line("Supplies", "-" + Format.gp(gastos), RED);
				}
				if (config.ovAvgKc())
				{
					line("Per KC", s.kc > 0 ? Format.signedGp(s.netPerKc) + (s.avgKcMs > 0 ? " · " + Format.duration(s.avgKcMs) : "") : "-",
						s.netPerKc >= 0 ? GREEN : RED);
				}
				if (config.ovAfk())
				{
					line("AFK", Format.duration(s.afkTfaMs)
						+ (s.afkGpLost > 0 ? " (-" + Format.gp(s.afkGpLost) + ")" : ""), ORANGE);
				}
				if (config.ovDeaths())
				{
					line("Your deaths", String.valueOf(s.deaths), s.deaths > 0 ? RED : Color.WHITE);
				}
				if (config.ovClean())
				{
					line("Clean raids", String.valueOf(s.cleanKc), s.cleanKc > 0 ? GREEN : Color.WHITE);
				}
				int goalKc = plugin.getGoalKc();
				if (config.ovGoal() && goalKc > 0)
				{
					KcGoal g = KcGoal.of(s, goalKc);
					line("Goal", g.reached ? "Done!" : g.done + "/" + g.goal + " KC", g.reached ? GREEN : ORANGE);
				}
				if (plugin.getState() != null)
				{
					if (config.ovUniques())
					{
						line("Your dry", String.valueOf(plugin.getState().personalDry), PURPLE);
					}
					if (config.ovTeamDry())
					{
						line("Team dry", String.valueOf(plugin.getState().teamDry), PURPLE);
					}
				}
				if (config.ovLastKc())
				{
					RaidRecord last = plugin.getLastRaid();
					if (last != null)
					{
						long net = last.profit(config.includeDeathLoss());
						line("Last KC", (last.noTiming ? "--:--" : Format.duration(last.durationMs(last.endMs)))
							+ " " + Format.signedGp(net), net >= 0 ? GREEN : RED);
					}
				}
				RaidRecord cur = plugin.getCurrent();
				if (config.ovRaidTimer() && cur != null)
				{
					line("Raid", Format.duration(cur.durationMs(System.currentTimeMillis()))
						+ "  -" + Format.gp(cur.supplyCost + (config.includeDeathLoss() ? cur.deathLoss : 0)), Color.YELLOW);
				}
			}
		}

		if (debug)
		{
			line("Region", String.valueOf(plugin.getCurrentRegion()), Color.CYAN);
			line("Zone", loc.name(), Color.CYAN);
			String chests = plugin.getNearbyChests();
			if (chests != null && !chests.isEmpty())
			{
				line("Chests", chests, Color.CYAN);
			}
		}
		return super.render(graphics);
	}

	private void line(String left, String right, Color color)
	{
		panelComponent.getChildren().add(LineComponent.builder()
			.left(left)
			.right(right)
			.rightColor(color)
			.build());
	}
}
