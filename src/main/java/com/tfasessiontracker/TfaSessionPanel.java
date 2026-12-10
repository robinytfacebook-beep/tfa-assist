package com.tfasessiontracker;

import com.tfasessiontracker.model.BossRecord;
import com.tfasessiontracker.model.BossStat;
import com.tfasessiontracker.model.DaySession;
import com.tfasessiontracker.model.ItemEntry;
import com.tfasessiontracker.model.PartyApplicant;
import com.tfasessiontracker.model.PurpleEntry;
import com.tfasessiontracker.model.RaidRecord;
import com.tfasessiontracker.model.SupplyCategory;
import com.tfasessiontracker.model.TrackerState;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.GridLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.ImageIcon;
import javax.swing.SwingUtilities;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.border.EmptyBorder;
import net.runelite.client.game.ItemManager;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.util.AsyncBufferedImage;
import net.runelite.client.util.Filepath;
import net.runelite.client.util.ImageUtil;

/**
 * Panel lateral. Solo pinta: los datos llegan ya calculados en un {@link View} (copia inmutable),
 * así el hilo de Swing nunca toca los objetos que modifica el client thread.
 */
public class TfaSessionPanel extends PluginPanel
{
	private static final String TODAY = "Today";
	private static final Color PURPLE = new Color(0xB57EDC);
	private static final Color GREEN = new Color(0x3FBF5F);
	private static final Color RED = new Color(0xE05050);
	private static final Color MUTED = new Color(0xA0A0A0);
	private static final int TEXT_WIDTH = 160;

	/** Datos ya calculados para pintar. */
	public static final class View
	{
		final DaySession day;
		final DayStats stats;
		final RaidRecord live;
		final TrackerState st;
		final boolean isToday;
		final boolean regionsConfigured;
		final boolean includeDeath;
		final long now;

		View(DaySession day, DayStats stats, RaidRecord live, TrackerState st, boolean isToday,
			boolean regionsConfigured, boolean includeDeath, long now)
		{
			this.day = day;
			this.stats = stats;
			this.live = live;
			this.st = st;
			this.isToday = isToday;
			this.regionsConfigured = regionsConfigured;
			this.includeDeath = includeDeath;
			this.now = now;
		}
	}

	private final TfaSessionTrackerPlugin plugin;
	private final JPanel content = new JPanel();
	private final JComboBox<String> daySelector = new JComboBox<>();
	private final Set<String> collapsed = new HashSet<>();
	private final Set<String> expandedCategories = new HashSet<>();
	private final Set<Long> expandedRaids = new HashSet<>();
	private boolean updatingSelector;
	private View lastView;
	/** Barra de meta visible ahora mismo (se repinta para animarla). */
	private GoalBar animatedBar;
	/** Repinta la barra de meta ~25 veces por segundo solo mientras el panel se ve. */
	private final javax.swing.Timer animTimer = new javax.swing.Timer(40, e ->
	{
		GoalBar b = animatedBar;
		if (b != null && b.isShowing())
		{
			b.repaint();
		}
	});
	/** false = tarjeta compacta (por defecto), true = vista con todo el detalle. */
	private boolean detailMode;
	private static final String CARD_SESSION = "session";
	private static final String CARD_APPLICANTS = "applicants";
	private final CardLayout cardLayout = new CardLayout();
	private final JPanel cards = new JPanel(cardLayout);
	private final PartyGearPanel partyGearPanel;
	private final JButton sessionTabBtn = new JButton("Session");
	private final JButton applicantsTabBtn = new JButton("Applicants");
	private boolean applicantsTab;
	private int applicantCount;
	private final JPanel controls = new JPanel(new BorderLayout(0, 6));
	private final JButton toggle = new JButton();
	/** Iconos de ítems ya escalados (item id -> icono). null = cargando. */
	private final Map<String, Icon> iconCache = new HashMap<>();
	private final Set<String> iconsLoading = new HashSet<>();

	// Iconos del juego para las casillas de la tarjeta compacta (item ids)
	private static final int ICON_KC = 34646;       // Orion (pet de TFA, mini Ocellus)
	private static final int ICON_COINS = 995;      // Coins (el sprite cambia según la cantidad)
	private static final int ICON_SUPPLIES = 6685;  // Saradomin brew(4)
	private static final int ICON_TIME = 2575;      // Watch
	private static final int ICON_AFK = 712;        // Cup of tea
	private static final int ICON_UNIQUE = 34669;   // Ascension shards
	private static final int ICON_DEATHS = 964;     // Skull
	private static final int ICON_CLEAN = 1718;     // Holy symbol
	private static final int TILE_ICON_W = 24;
	private static final int TILE_ICON_H = 21;
	private static final int ICON_W = 18;
	private static final int ICON_H = 16;

	public TfaSessionPanel(TfaSessionTrackerPlugin plugin)
	{
		this.plugin = plugin;
		this.partyGearPanel = new PartyGearPanel(plugin);
		setLayout(new BorderLayout(0, 8));
		setBorder(new EmptyBorder(8, 8, 8, 8));
		setBackground(ColorScheme.DARK_GRAY_COLOR);

		JPanel top = new JPanel(new BorderLayout(0, 6));
		top.setOpaque(false);

		JLabel title = new JLabel("TFA Assist");
		title.setFont(FontManager.getRunescapeBoldFont());
		title.setForeground(PURPLE);
		toggle.setFocusPainted(false);
		toggle.setMargin(new java.awt.Insets(1, 6, 1, 6));
		toggle.setFont(FontManager.getRunescapeSmallFont());
		toggle.addActionListener(e ->
		{
			if (applicantsTab)
			{
				plugin.clearApplicants();
				return;
			}
			detailMode = !detailMode;
			if (!detailMode && daySelector.getSelectedIndex() != 0)
			{
				daySelector.setSelectedIndex(0); // la tarjeta compacta siempre muestra hoy
			}
			repaintLast();
		});
		JPanel titleRow = new JPanel(new BorderLayout());
		titleRow.setOpaque(false);
		titleRow.add(title, BorderLayout.WEST);
		titleRow.add(toggle, BorderLayout.EAST);

		JPanel tabsRow = new JPanel(new GridLayout(1, 2, 4, 0));
		tabsRow.setOpaque(false);
		styleTabButton(sessionTabBtn);
		styleTabButton(applicantsTabBtn);
		sessionTabBtn.addActionListener(e -> setApplicantsTab(false));
		applicantsTabBtn.addActionListener(e -> setApplicantsTab(true));
		tabsRow.add(sessionTabBtn);
		tabsRow.add(applicantsTabBtn);

		JPanel headerBlock = new JPanel(new BorderLayout(0, 6));
		headerBlock.setOpaque(false);
		headerBlock.add(titleRow, BorderLayout.NORTH);
		headerBlock.add(tabsRow, BorderLayout.CENTER);
		top.add(headerBlock, BorderLayout.NORTH);
		controls.setOpaque(false);

		daySelector.addItem(TODAY);
		daySelector.addActionListener(e ->
		{
			if (updatingSelector)
			{
				return;
			}
			String s = (String) daySelector.getSelectedItem();
			plugin.selectViewDay(s == null || TODAY.equals(s) ? null : s);
		});
		controls.add(daySelector, BorderLayout.CENTER);

		JPanel buttons = new JPanel(new GridLayout(1, 2, 6, 0));
		buttons.setOpaque(false);
		JButton reset = new JButton("Reset");
		reset.setToolTipText("Delete today's data");
		reset.addActionListener(e ->
		{
			confirmResetDay();
		});
		JButton export = new JButton("CSV");
		export.setToolTipText("Export the day to CSV");
		export.addActionListener(e -> exportCsv());
		buttons.add(reset);
		buttons.add(export);
		controls.add(buttons, BorderLayout.SOUTH);
		top.add(controls, BorderLayout.CENTER);

		add(top, BorderLayout.NORTH);

		content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
		content.setOpaque(false);

		cards.setOpaque(false);
		cards.add(content, CARD_SESSION);
		cards.add(partyGearPanel, CARD_APPLICANTS);
		add(cards, BorderLayout.CENTER);
		applyMode();

		JLabel waiting = new JLabel("Log in to start tracking.");
		waiting.setForeground(MUTED);
		content.add(waiting);
	}

	/** Confirmación común para reiniciar el día (panel compacto y vista de detalle). */
	private void confirmResetDay()
	{
		int ok = JOptionPane.showConfirmDialog(this,
			"Reset today's KC, net profit, supplies and history?\nYour dry streaks, purples and records are kept.",
			"Reset day", JOptionPane.YES_NO_OPTION);
		if (ok == JOptionPane.YES_OPTION)
		{
			plugin.resetToday();
		}
	}

	@Override
	public void addNotify()
	{
		super.addNotify();
		animTimer.start();
	}

	@Override
	public void removeNotify()
	{
		animTimer.stop();
		super.removeNotify();
	}

	public void stopAnimations()
	{
		animTimer.stop();
	}

	private void exportCsv()
	{
		String date = lastView != null ? lastView.day.date : "tfa";
		List<Filepath> chosen = new Filepath.Chooser()
			.setIsSave()
			.setAcceptsFiles()
			.setDialogTitle("Export CSV")
			.setFileName("tfa-" + date + ".csv")
			.setDefaultExtension("csv")
			.addExtensionFilter("CSV (*.csv)", "csv")
			.showDialog(this);
		if (chosen != null && !chosen.isEmpty())
		{
			plugin.exportCsv(chosen.get(0));
		}
	}

	public void setDays(List<String> days, String selected)
	{
		updatingSelector = true;
		daySelector.removeAllItems();
		daySelector.addItem(TODAY);
		String todayKey = plugin.dayKey();
		for (String d : days)
		{
			if (!d.equals(todayKey))
			{
				daySelector.addItem(d);
			}
		}
		daySelector.setSelectedItem(selected == null ? TODAY : selected);
		updatingSelector = false;
	}

	private static void styleTabButton(JButton b)
	{
		b.setFocusPainted(false);
		b.setFont(FontManager.getRunescapeSmallFont());
		b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		b.setBackground(ColorScheme.DARKER_GRAY_COLOR);
	}

	private void setApplicantsTab(boolean show)
	{
		if (applicantsTab != show)
		{
			applicantsTab = show;
			applyMode();
		}
	}

	public void updateApplicants(List<PartyApplicant> list, boolean autoSwitch)
	{
		applicantCount = list == null ? 0 : list.size();
		partyGearPanel.setApplicants(list);
		if (autoSwitch && applicantCount > 0)
		{
			applicantsTab = true;
		}
		applyMode();
	}

	public void openApplicantsTab()
	{
		if (!applicantsTab)
		{
			applicantsTab = true;
			applyMode();
		}
	}

	public void showSessionTab()
	{
		if (applicantsTab)
		{
			applicantsTab = false;
			applyMode();
		}
	}

	private void applyMode()
	{
		applicantsTabBtn.setText(applicantCount > 0 ? "Applicants (" + applicantCount + ")" : "Applicants");
		if (applicantsTab)
		{
			toggle.setText("Clear");
			toggle.setEnabled(applicantCount > 0);
		}
		else
		{
			toggle.setText(detailMode ? "◂ Summary" : "Details ▸");
			toggle.setEnabled(true);
		}
		applyTabStyle(sessionTabBtn, !applicantsTab, false);
		applyTabStyle(applicantsTabBtn, applicantsTab, applicantCount > 0);
		controls.setVisible(!applicantsTab && detailMode);
		cardLayout.show(cards, applicantsTab ? CARD_APPLICANTS : CARD_SESSION);
	}

	private static void applyTabStyle(JButton b, boolean active, boolean highlight)
	{
		if (active)
		{
			b.setForeground(Color.WHITE);
			b.setFont(FontManager.getRunescapeBoldFont());
			b.setBackground(new Color(0x331D47));
			b.setBorder(BorderFactory.createCompoundBorder(
				BorderFactory.createMatteBorder(0, 0, 2, 0, PURPLE),
				new EmptyBorder(4, 4, 3, 4)));
		}
		else
		{
			b.setForeground(highlight ? PURPLE : MUTED);
			b.setFont(highlight ? FontManager.getRunescapeBoldFont() : FontManager.getRunescapeSmallFont());
			b.setBackground(ColorScheme.DARKER_GRAY_COLOR);
			b.setBorder(BorderFactory.createCompoundBorder(
				BorderFactory.createLineBorder(new Color(0x3A3A3A), 1),
				new EmptyBorder(3, 4, 3, 4)));
		}
	}

	public void update(View v)
	{
		lastView = v;
		animatedBar = null;
		applyMode();
		content.removeAll();
		if (detailMode)
		{
			buildDetail(v);
		}
		else
		{
			buildCompact(v);
		}
		content.revalidate();
		content.repaint();
	}

	// ---------------------------------------------------------------- vista compacta

	/** Tarjeta pequeña con solo lo principal. */
	private void buildCompact(View v)
	{
		DayStats s = v.stats;
		if (v.isToday && !v.regionsConfigured)
		{
			JLabel warn = wrapLabel("⚠ TFA regions are not configured (see README).", new Color(0xFFB347));
			warn.setBorder(new EmptyBorder(0, 0, 6, 0));
			content.add(warn);
		}

		JPanel card = new JPanel(new BorderLayout(0, 6));
		card.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		card.setBorder(new EmptyBorder(8, 8, 8, 8));
		card.setAlignmentX(Component.LEFT_ALIGNMENT);

		// Cabecera: ganancia neta del día en grande (loot - supplies - muertes)
		long gastos = s.supplyCost + (v.includeDeath ? s.deathLoss : 0); // neto = loot - gastos, exacto
		JPanel hero = new JPanel();
		hero.setLayout(new BoxLayout(hero, BoxLayout.Y_AXIS));
		hero.setBackground(ColorScheme.DARK_GRAY_COLOR);
		hero.setBorder(new EmptyBorder(6, 8, 6, 8));
		JLabel heroTitle = new JLabel("Net today", icon(ICON_COINS, 10_000_000, TILE_ICON_W, TILE_ICON_H), JLabel.LEFT);
		heroTitle.setIconTextGap(5);
		heroTitle.setFont(FontManager.getRunescapeSmallFont());
		heroTitle.setForeground(MUTED);
		heroTitle.setAlignmentX(Component.CENTER_ALIGNMENT);
		JLabel heroValue = new JLabel((s.profit >= 0 ? "+" : "") + Format.gpPrecise(s.profit));
		heroValue.setFont(FontManager.getRunescapeBoldFont().deriveFont(26f));
		heroValue.setForeground(s.profit >= 0 ? GREEN : RED);
		heroValue.setAlignmentX(Component.CENTER_ALIGNMENT);
		JLabel heroSub = new JLabel("Loot " + Format.gpPrecise(s.lootValue) + "  -  Costs " + Format.gpPrecise(gastos));
		heroSub.setFont(FontManager.getRunescapeSmallFont());
		heroSub.setForeground(MUTED);
		heroSub.setAlignmentX(Component.CENTER_ALIGNMENT);
		hero.add(heroTitle);
		hero.add(heroValue);
		hero.add(heroSub);
		if (v.isToday)
		{
			hero.add(v.day.goalKc > 0 ? kcGoalBlock(KcGoal.of(s, v.day.goalKc)) : addGoalButton());
		}
		card.add(hero, BorderLayout.NORTH);

		JPanel grid = new JPanel(new GridLayout(0, 2, 6, 6));
		grid.setOpaque(false);
		grid.add(tile("KC today", String.valueOf(s.kc), Color.WHITE, null,
			icon(ICON_KC, 1, TILE_ICON_W, TILE_ICON_H)));
		grid.add(tile("Net GP/h", s.gpPerHour >= 0 ? Format.gp(s.gpPerHour) : "—", Color.WHITE,
			s.gpPerHour >= 0 ? null : "in " + Format.minutes(s.gpPendingMs), icon(ICON_COINS, 250, TILE_ICON_W, TILE_ICON_H), MUTED));
		// El total ya incluye la tarifa de wipe; el nombre va en dos líneas para que quepa
		grid.add(tile("<html>Supplies &amp;<br>deaths</html>", "-" + Format.gp(gastos), RED, null,
			icon(ICON_SUPPLIES, 1, TILE_ICON_W, TILE_ICON_H)));
		grid.add(tile("Per KC", s.kc > 0 ? Format.signedGp(s.netPerKc) : "-", s.netPerKc >= 0 ? GREEN : RED,
			s.avgKcMs > 0 ? Format.duration(s.avgKcMs) : null, icon(ICON_TIME, 1, TILE_ICON_W, TILE_ICON_H), MUTED));
		grid.add(tile("AFK at TFA", Format.duration(s.afkTfaMs), s.afkTfaMs > 0 ? new Color(0xFFB347) : Color.WHITE,
			s.afkGpLost > 0 ? "-" + Format.gp(s.afkGpLost) : null, icon(ICON_AFK, 1, TILE_ICON_W, TILE_ICON_H)));
		grid.add(tile("Your dry", String.valueOf(v.st.personalDry), PURPLE,
			"Team " + v.st.teamDry,
			icon(ICON_UNIQUE, 1, TILE_ICON_W, TILE_ICON_H), MUTED));
		grid.add(tile("My deaths", String.valueOf(s.deaths), s.deaths > 0 ? RED : Color.WHITE,
			"In raid", icon(ICON_DEATHS, 1, TILE_ICON_W, TILE_ICON_H), MUTED));
		grid.add(tile("Clean raids", String.valueOf(s.cleanKc), s.cleanKc > 0 ? GREEN : Color.WHITE,
			"No deaths", icon(ICON_CLEAN, 1, TILE_ICON_W, TILE_ICON_H), MUTED));
		card.add(grid, BorderLayout.CENTER);

		// Pie: solo si estás en una raid
		if (v.live != null)
		{
			JLabel live = new JLabel("▶ In raid " + Format.duration(v.live.durationMs(v.now))
				+ "  ·  -" + Format.gp(v.live.supplyCost + (v.includeDeath ? v.live.deathLoss : 0))
				+ (v.live.deaths > 0 ? "  ·  " + v.live.deaths + " death" + (v.live.deaths > 1 ? "s" : "") : "")
				+ (v.live.anyDeath() ? "" : "  ·  clean"));
			live.setFont(FontManager.getRunescapeSmallFont());
			live.setForeground(Color.YELLOW);
			card.add(live, BorderLayout.SOUTH);
		}
		content.add(card);

		// Botón para reiniciar el día directamente desde el panel (conserva drys, purples, récords y meta)
		if (v.isToday)
		{
			JButton resetDay = new JButton("Reset day");
			resetDay.setFont(FontManager.getRunescapeBoldFont());
			resetDay.setPreferredSize(new Dimension(10, 32));
			resetDay.setForeground(RED);
			resetDay.setFocusPainted(false);
			resetDay.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
			resetDay.setToolTipText("Restart today's KC count. Your dry streaks are kept");
			resetDay.addActionListener(e -> confirmResetDay());
			JPanel rp = new JPanel(new BorderLayout());
			rp.setOpaque(false);
			rp.setBorder(new EmptyBorder(6, 0, 0, 0));
			rp.setAlignmentX(Component.LEFT_ALIGNMENT);
			rp.add(resetDay, BorderLayout.CENTER);
			rp.setMaximumSize(new Dimension(Integer.MAX_VALUE, resetDay.getPreferredSize().height + 6));
			content.add(rp);
		}
	}

	private static JPanel tile(String label, String value, Color valueColor, String sub, Icon icon)
	{
		return tile(label, value, valueColor, sub, icon, RED);
	}

	private static JPanel tile(String label, String value, Color valueColor, String sub, Icon icon, Color subColor)
	{
		JPanel outer = new JPanel(new BorderLayout(5, 0));
		outer.setBackground(ColorScheme.DARK_GRAY_COLOR);
		outer.setBorder(new EmptyBorder(4, 5, 4, 5));
		JLabel ic = new JLabel(icon);
		ic.setPreferredSize(new Dimension(TILE_ICON_W, TILE_ICON_H));
		ic.setVerticalAlignment(JLabel.CENTER);
		outer.add(ic, BorderLayout.WEST);

		JPanel t = new JPanel();
		t.setLayout(new BoxLayout(t, BoxLayout.Y_AXIS));
		t.setOpaque(false);
		outer.add(t, BorderLayout.CENTER);
		JLabel l = new JLabel(label);
		l.setFont(FontManager.getRunescapeSmallFont());
		l.setForeground(MUTED);
		JLabel val = new JLabel(value);
		val.setFont(FontManager.getRunescapeBoldFont());
		val.setForeground(valueColor);
		t.add(l);
		t.add(val);
		if (sub != null)
		{
			JLabel sl = new JLabel(sub);
			sl.setFont(FontManager.getRunescapeSmallFont());
			sl.setForeground(subColor);
			t.add(sl);
		}
		return outer;
	}

	// ---------------------------------------------------------------- vista detallada

	private void buildDetail(View v)
	{
		DayStats s = v.stats;

		if (v.isToday && !v.regionsConfigured)
		{
			JLabel warn = wrapLabel("⚠ TFA regions are not configured. Enable 'Show region (debug)' "
				+ "inside the raid and add the region in the plugin settings.", new Color(0xFFB347));
			warn.setBorder(new EmptyBorder(0, 0, 6, 0));
			content.add(warn);
		}

		content.add(section("summary", v.isToday ? "Today's summary" : "Summary " + v.day.date, summary(v)));
		content.add(section("costs", "Costs  " + Format.gp(totalCosts(s)), costs(s)));
		content.add(section("afk", "AFK at TFA  " + Format.duration(s.afkTfaMs), afk(s)));
		content.add(section("raids", "History (" + s.attempts + ")", history(v)));
		content.add(section("purples", "Dry & purples", purples(v)));
		content.add(section("records", "Records", records(v)));
	}

	// ---------------------------------------------------------------- secciones

	private JPanel summary(View v)
	{
		DayStats s = v.stats;
		JPanel p = body();
		p.add(row("KC TFA", String.valueOf(s.kc), Color.WHITE));
		if (s.abandoned > 0)
		{
			p.add(row("Abandoned", String.valueOf(s.abandoned), MUTED));
		}
		p.add(row("Net profit", Format.signedGp(s.profit), s.profit >= 0 ? GREEN : RED));
		p.add(row("Gross loot", Format.gp(s.lootValue), Color.WHITE));
		p.add(row("Net GP/h", s.gpPerHour >= 0 ? Format.gp(s.gpPerHour) : "in " + Format.minutes(s.gpPendingMs), Color.WHITE));
		p.add(row("Net per KC", s.kc > 0 ? Format.signedGp(s.netPerKc) : "-", s.netPerKc >= 0 ? GREEN : RED));
		p.add(row("Time in raid", Format.duration(s.raidMs), MUTED));
		p.add(row("Active time", Format.duration(s.activeMs), Color.WHITE));
		p.add(row("AFK at TFA", Format.duration(s.afkTfaMs) + " (" + Format.percent(s.afkTfaMs, s.activeMs + s.afkMs) + ")", MUTED));
		p.add(row("Avg time per KC", s.avgKcMs > 0 ? Format.duration(s.avgKcMs) : "-", Color.WHITE));
		p.add(row("Uniques", String.valueOf(s.uniques), s.uniques > 0 ? PURPLE : Color.WHITE));
		p.add(row("Your deaths", String.valueOf(s.deaths), s.deaths > 0 ? RED : Color.WHITE));
		p.add(row("Clean raids", String.valueOf(s.cleanKc), s.cleanKc > 0 ? GREEN : Color.WHITE));
		p.add(row("Your dry", String.valueOf(v.st.personalDry), PURPLE));
		p.add(row("Team dry", String.valueOf(v.st.teamDry), PURPLE));
		if (s.best != null)
		{
			long bp = s.best.profit(v.includeDeath);
			p.add(row("Best KC", "#" + s.best.kcDay + " " + Format.signedGp(bp), bp >= 0 ? GREEN : RED));
		}
		if (s.worst != null && s.worst != s.best)
		{
			long wp = s.worst.profit(v.includeDeath);
			p.add(row("Worst KC", "#" + s.worst.kcDay + " " + Format.signedGp(wp), wp >= 0 ? Color.WHITE : RED));
		}
		if (s.fastest != null)
		{
			p.add(row("Fastest", "#" + s.fastest.kcDay + " " + Format.duration(s.fastest.durationMs(v.now)), Color.WHITE));
		}
		if (s.slowestBoss != null)
		{
			p.add(row("Slowest boss", s.slowestBoss + " " + Format.duration(s.slowestBossAvg), MUTED));
		}
		if (v.live != null)
		{
			RaidRecord r = v.live;
			p.add(spacer());
			p.add(row("In raid", Format.duration(r.durationMs(v.now)), Color.YELLOW));
			p.add(row("Raid supplies", "-" + Format.gp(r.supplyCost + (v.includeDeath ? r.deathLoss : 0)), RED));
		}
		return p;
	}

	private JPanel costs(DayStats s)
	{
		JPanel p = body();
		p.add(row("Avg per KC", Format.gp(s.avgSupplyPerKc), MUTED));
		boolean any = false;
		for (SupplyCategory c : SupplyCategory.values())
		{
			Long cost = s.categoryCost.get(c);
			Map<String, long[]> items = s.categoryItems.get(c);
			if ((cost == null || cost == 0) && (items == null || items.isEmpty()))
			{
				continue;
			}
			any = true;
			String key = c.name();
			boolean expandable = items != null && !items.isEmpty();
			boolean open = expandable && expandedCategories.contains(key);
			String label = c.getLabel() + (expandable ? (open ? "  ▾" : "  ▸") : "");
			JPanel r = row(label, "-" + Format.gp(cost == null ? 0 : cost), RED, icon(c.getIconItemId()));
			p.add(r);
			if (!expandable)
			{
				continue;
			}
			r.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
			r.addMouseListener(new MouseAdapter()
			{
				@Override
				public void mouseClicked(MouseEvent e)
				{
					if (!expandedCategories.remove(key))
					{
						expandedCategories.add(key);
					}
					repaintLast();
				}
			});
			if (open)
			{
				for (Map.Entry<String, long[]> it : items.entrySet())
				{
					long[] v = it.getValue();
					String qty = v[0] + (v[2] > 0 ? " (+" + v[2] + " raid)" : "");
					JPanel line = row(it.getKey(), qty + " · " + Format.gp(v[1]), MUTED, icon((int) v[3]));
					line.setBorder(new EmptyBorder(1, 14, 1, 0));
					p.add(line);
				}
			}
		}
		if (!any)
		{
			p.add(wrapLabel("No costs recorded.", MUTED));
		}
		return p;
	}

	/** Botón para poner la meta de KC del día. */
	private JPanel addGoalButton()
	{
		JPanel p = new JPanel(new BorderLayout());
		p.setOpaque(false);
		p.setBorder(new EmptyBorder(8, 0, 0, 0));
		p.setAlignmentX(Component.CENTER_ALIGNMENT);
		JButton b = new JButton("+ Set today's KC goal");
		b.setFont(FontManager.getRunescapeBoldFont());
		b.setForeground(PURPLE);
		b.setFocusPainted(false);
		b.setMargin(new java.awt.Insets(8, 8, 8, 8));
		b.setPreferredSize(new Dimension(10, 34));
		b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		b.addActionListener(e -> askGoalKc(0));
		p.add(b, BorderLayout.CENTER);
		p.setMaximumSize(new Dimension(Integer.MAX_VALUE, 34 + 8));
		return p;
	}

	private void askGoalKc(int current)
	{
		Integer n = askInt("How many KC do you want to do today? (0 = remove goal)", current);
		if (n != null)
		{
			plugin.setGoalKc(n);
		}
	}

	/** Progreso de la meta de KC: barra + KC que faltan, tiempo y neto estimado. Clic para cambiarla. */
	private JPanel kcGoalBlock(KcGoal g)
	{
		JPanel p = new JPanel();
		p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
		p.setOpaque(false);
		p.setBorder(new EmptyBorder(6, 0, 0, 0));
		p.setAlignmentX(Component.CENTER_ALIGNMENT);
		p.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		p.setToolTipText("Click to change the goal");

		JLabel top = new JLabel(g.reached
			? "Goal " + g.goal + " KC · Done!"
			: "Goal " + g.done + "/" + g.goal + " KC · " + g.percent + "%");
		top.setFont(FontManager.getRunescapeSmallFont());
		top.setForeground(g.reached ? GREEN : Color.WHITE);
		top.setAlignmentX(Component.CENTER_ALIGNMENT);
		p.add(top);

		GoalBar bar = new GoalBar(g.goal, g.done, FontManager.getRunescapeBoldFont());
		bar.setAlignmentX(Component.CENTER_ALIGNMENT);
		animatedBar = bar;
		p.add(Box.createVerticalStrut(4));
		p.add(bar);

		if (!g.reached)
		{
			String proj = g.left + " KC left"
				+ (g.timeLeftMs > 0 ? " ≈ " + Format.duration(g.timeLeftMs) : "")
				+ (g.netLeft != 0 ? " ≈ " + Format.signedGp(g.netLeft) : "");
			JLabel pl = new JLabel(proj);
			pl.setFont(FontManager.getRunescapeSmallFont());
			pl.setForeground(MUTED);
			pl.setAlignmentX(Component.CENTER_ALIGNMENT);
			p.add(Box.createVerticalStrut(3));
			p.add(pl);
		}
		final int goal = g.goal;
		p.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				askGoalKc(goal);
			}
		});

		// Botón visible para editar la meta (además del clic en la barra)
		JButton edit = new JButton("Edit goal");
		edit.setFont(FontManager.getRunescapeSmallFont());
		edit.setForeground(PURPLE);
		edit.setFocusPainted(false);
		edit.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		edit.setAlignmentX(Component.CENTER_ALIGNMENT);
		edit.addActionListener(e -> askGoalKc(goal));
		p.add(Box.createVerticalStrut(5));
		p.add(edit);
		return p;
	}

	/** Dry personal/equipo (general, no por día) y registro de purples. */
	private JPanel purples(View v)
	{
		TrackerState st = v.st;
		JPanel p = body();
		p.add(row("Your dry", st.personalDry + " KC", PURPLE));
		p.add(row("Team dry", st.teamDry + " KC", PURPLE));
		p.add(row("Longest personal dry", String.valueOf(st.longestPersonalDry), MUTED));
		p.add(row("Longest team dry", String.valueOf(st.longestTeamDry), MUTED));
		p.add(row("KC tracked", String.valueOf(st.totalKc), MUTED));

		List<PurpleEntry> list = st.purples == null ? new ArrayList<>() : new ArrayList<>(st.purples);
		long mine = list.stream().filter(e -> e.personal).count();
		p.add(row("Purples", "Yours " + mine + " · Team " + (list.size() - mine), Color.WHITE));
		p.add(spacer());
		if (list.isEmpty())
		{
			p.add(wrapLabel("No purples recorded yet.", MUTED));
		}
		for (int i = list.size() - 1, shown = 0; i >= 0 && shown < 10; i--, shown++)
		{
			PurpleEntry e = list.get(i);
			String who = e.personal ? "You" : (e.who != null ? e.who : "Team");
			String item = e.item != null && !e.item.isEmpty() ? e.item : "Purple";
			JLabel l = wrapLabel("★ " + item + " · " + who + " · dry " + (e.personal ? e.personalDryAt : e.teamDryAt)
				+ " · " + shortDate(e.date), e.personal ? PURPLE : Color.WHITE);
			l.setFont(FontManager.getRunescapeSmallFont());
			p.add(l);
		}

		JButton edit = new JButton("Edit dry");
		edit.setFont(FontManager.getRunescapeSmallFont());
		edit.setAlignmentX(Component.LEFT_ALIGNMENT);
		edit.setToolTipText("Set the dry you had before installing the plugin");
		edit.addActionListener(e -> editDry(st));
		JButton test = new JButton("Test celebration");
		test.setFont(FontManager.getRunescapeSmallFont());
		test.setToolTipText("Shows the 'BYE DRYS!' animation and plays the sound");
		test.addActionListener(e -> plugin.testCelebration());
		JPanel btns = new JPanel(new GridLayout(1, 2, 4, 0));
		btns.setOpaque(false);
		btns.setAlignmentX(Component.LEFT_ALIGNMENT);
		btns.add(edit);
		btns.add(test);
		btns.setMaximumSize(new Dimension(Integer.MAX_VALUE, btns.getPreferredSize().height));
		p.add(Box.createVerticalStrut(4));
		p.add(btns);
		return p;
	}

	private void editDry(TrackerState st)
	{
		Integer personal = askInt("Your dry (KC without a purple for you):", st.personalDry);
		if (personal == null)
		{
			return;
		}
		Integer team = askInt("Team dry (KC without a purple for anyone):", st.teamDry);
		if (team == null)
		{
			return;
		}
		plugin.setDry(personal, team);
	}

	private Integer askInt(String msg, int current)
	{
		String s = JOptionPane.showInputDialog(this, msg, current);
		if (s == null)
		{
			return null;
		}
		try
		{
			return Math.max(0, Integer.parseInt(s.trim()));
		}
		catch (NumberFormatException ex)
		{
			JOptionPane.showMessageDialog(this, "Please enter a number.");
			return null;
		}
	}

	/** Récord de raid y récord/media por jefe (histórico). */
	private JPanel records(View v)
	{
		TrackerState st = v.st;
		JPanel p = body();
		p.add(row("Fastest KC", st.bestRaidMs > 0 ? Format.duration(st.bestRaidMs) : "-", PURPLE));
		if (st.bossStats == null || st.bossStats.isEmpty())
		{
			p.add(wrapLabel("Boss records appear after your first KC.", MUTED));
			return p;
		}
		List<Map.Entry<String, BossStat>> bosses = new ArrayList<>(st.bossStats.entrySet());
		bosses.sort(Map.Entry.comparingByKey());
		for (Map.Entry<String, BossStat> e : bosses)
		{
			BossStat b = e.getValue();
			p.add(row(capitalize(e.getKey()), "★ " + Format.duration(b.bestMs) + " · ø " + Format.duration(b.avgMs()), Color.WHITE));
		}
		return p;
	}

	/** 2026-11-28 -> 28/11 */
	private static String shortDate(String d)
	{
		if (d == null || d.length() < 10)
		{
			return d == null ? "" : d;
		}
		return d.substring(8, 10) + "/" + d.substring(5, 7);
	}

	private static String capitalize(String s)
	{
		StringBuilder sb = new StringBuilder();
		for (String w : s.split(" "))
		{
			if (!w.isEmpty())
			{
				sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1)).append(' ');
			}
		}
		return sb.toString().trim();
	}

	private JPanel afk(DayStats s)
	{
		JPanel p = body();
		p.add(row("AFK at TFA", Format.duration(s.afkTfaMs), new Color(0xFFB347)));
		p.add(row("  In raid", Format.duration(s.afkRaidMs), MUTED));
		p.add(row("  In lobby", Format.duration(s.afkLobbyMs), MUTED));
		p.add(row("GP lost", "-" + Format.gp(s.afkGpLost), RED));
		p.add(row("KC you could have done", String.format(java.util.Locale.US, "%.1f", s.raidsLost), RED));
		p.add(spacer());
		p.add(row("AFK outside TFA", Format.duration(s.afkOutsideMs) + " (not counted)", MUTED));
		p.add(row("Long breaks", Format.duration(s.breakMs) + " (not counted)", MUTED));
		if (s.gpPerHour < 0 && s.afkGpLost > 0)
		{
			p.add(wrapLabel("GP lost is an estimate until you reach 1 h of raid time.", MUTED));
		}
		return p;
	}

	private JPanel history(View v)
	{
		JPanel p = body();
		List<RaidRecord> raids = new ArrayList<>(v.day.raids);
		if (v.live != null)
		{
			raids.add(v.live);
		}
		raids.sort(Comparator.comparingLong((RaidRecord r) -> r.startMs).reversed());
		if (raids.isEmpty())
		{
			p.add(wrapLabel("No raids yet today.", MUTED));
		}
		for (RaidRecord r : raids)
		{
			p.add(raidRow(r, v));
		}
		return p;
	}

	private JPanel raidRow(RaidRecord r, View v)
	{
		JPanel wrap = new JPanel();
		wrap.setLayout(new BoxLayout(wrap, BoxLayout.Y_AXIS));
		wrap.setOpaque(false);
		wrap.setAlignmentX(Component.LEFT_ALIGNMENT);
		wrap.setBorder(new EmptyBorder(2, 0, 2, 0));

		boolean live = r == v.live;
		String head;
		Color color;
		if (live)
		{
			head = "▶ TFA (" + r.teamSize + ") · " + Format.duration(r.durationMs(v.now)) + " · in progress";
			color = Color.YELLOW;
		}
		else if (r.completed)
		{
			head = "#" + r.kcDay + " TFA (" + r.teamSize + ") · "
				+ (r.noTiming ? "--:--" : Format.duration(r.durationMs(v.now))) + " · "
				+ Format.signedGp(r.lootValue()) + " · -" + Format.gp(r.supplyCost);
			color = r.hadUnique ? PURPLE : Color.WHITE;
		}
		else
		{
			head = "✗ TFA (" + r.teamSize + ") · " + Format.duration(r.durationMs(v.now)) + (r.wiped ? " · wiped · -" : " · abandoned · -")
				+ Format.gp(r.supplyCost + (v.includeDeath ? r.deathLoss : 0));
			color = MUTED;
		}

		JLabel headLabel = wrapLabel(head, color);
		headLabel.setFont(FontManager.getRunescapeSmallFont());
		if (r.hadUnique)
		{
			for (ItemEntry it : r.loot)
			{
				if (it.unique)
				{
					headLabel.setIcon(icon(it.id));
					headLabel.setIconTextGap(4);
					break;
				}
			}
		}
		headLabel.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		wrap.add(headLabel);

		boolean open = expandedRaids.contains(r.startMs);
		if (open)
		{
			for (int i = 0; i < r.bosses.size(); i++)
			{
				BossRecord b = r.bosses.get(i);
				String time = b.finished() ? Format.duration(b.durationMs()) : "…";
				Color c = Color.WHITE;
				if (b.pb)
				{
					time = time + "  PB";
					c = PURPLE;
				}
				JPanel br = row("   " + (i + 1) + ". " + b.name, time, c);
				wrap.add(br);
			}
			wrap.add(detail("Loot: " + lootLine(r)));
			wrap.add(detail("Supplies: -" + Format.gp(r.supplyCost)
				+ (r.freeSupplyUnits() > 0 ? " (+" + r.freeSupplyUnits() + " from raid)" : "")));
			if (r.clean())
			{
				wrap.add(detail("Clean raid · nobody died"));
			}
			else if (r.completed || r.deaths > 0 || r.wiped)
			{
				wrap.add(detail((r.deaths > 0 ? "Your deaths: " + r.deaths : "Not clean")
					+ (r.wiped ? " · Wipe fee -" + Format.gp(r.deathLoss) : "")));
			}
			if (r.completed)
			{
				wrap.add(detail("Profit: " + Format.signedGp(r.profit(v.includeDeath))
					+ (r.kcTotal != null ? " · KC total " + r.kcTotal : "")
					+ (r.afkMs > 0 ? " · AFK " + Format.duration(r.afkMs) : "")));
			}
			// Borrar una raid con datos incorrectos (solo hoy y no la que está en curso)
			if (!live && v.isToday)
			{
				JButton del = new JButton("Delete raid");
				del.setFont(FontManager.getRunescapeSmallFont());
				del.setForeground(RED);
				del.setFocusPainted(false);
				del.setAlignmentX(Component.LEFT_ALIGNMENT);
				final long start = r.startMs;
				del.addActionListener(e ->
				{
					int ok = JOptionPane.showConfirmDialog(this,
						"Delete this raid from today's history?\nIts loot and costs will be removed. Your dry is not changed.",
						"Delete raid", JOptionPane.YES_NO_OPTION);
					if (ok == JOptionPane.YES_OPTION)
					{
						expandedRaids.remove(start);
						plugin.deleteRaid(start);
					}
				});
				JPanel dp = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 10, 2));
				dp.setOpaque(false);
				dp.setAlignmentX(Component.LEFT_ALIGNMENT);
				dp.add(del);
				wrap.add(dp);
			}
		}

		headLabel.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				if (!expandedRaids.remove(r.startMs))
				{
					expandedRaids.add(r.startMs);
				}
				repaintLast();
			}
		});
		return wrap;
	}

	/** Loot en una sola línea: los 3 ítems de más valor + "y N más". */
	private static String lootLine(RaidRecord r)
	{
		if (r.loot.isEmpty())
		{
			return "-";
		}
		List<ItemEntry> sorted = new ArrayList<>(r.loot);
		sorted.sort(Comparator.comparingLong(ItemEntry::total).reversed());
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < Math.min(3, sorted.size()); i++)
		{
			ItemEntry e = sorted.get(i);
			if (i > 0)
			{
				sb.append(", ");
			}
			sb.append(e.qty >= 10_000 ? Format.qty(e.qty) + " " : e.qty > 1 ? e.qty + "x " : "").append(e.name);
			if (e.unique)
			{
				sb.append(" ★");
			}
		}
		if (sorted.size() > 3)
		{
			sb.append(" +").append(sorted.size() - 3).append(" more");
		}
		return sb.toString();
	}

	// ---------------------------------------------------------------- helpers de UI

	/**
	 * Icono real del ítem del juego, escalado para el panel. Se carga una sola vez:
	 * la primera vez devuelve null y, cuando el sprite está listo, se repinta el panel.
	 */
	private Icon icon(int itemId)
	{
		return icon(itemId, 1, ICON_W, ICON_H);
	}

	/** Igual que icon(id) pero con cantidad (para el montón de coins) y tamaño propio. */
	private Icon icon(int itemId, int quantity, int w, int h)
	{
		if (itemId <= 0)
		{
			return null;
		}
		String key = itemId + ":" + quantity + ":" + w;
		Icon cached = iconCache.get(key);
		if (cached != null || iconsLoading.contains(key))
		{
			return cached;
		}
		ItemManager im = plugin.getItemManager();
		if (im == null)
		{
			return null;
		}
		iconsLoading.add(key);
		AsyncBufferedImage img = quantity > 1 ? im.getImage(itemId, quantity, true) : im.getImage(itemId);
		img.onLoaded(() -> SwingUtilities.invokeLater(() ->
		{
			iconCache.put(key, new ImageIcon(ImageUtil.resizeImage(img, w, h)));
			iconsLoading.remove(key);
			repaintLast();
		}));
		return null;
	}

	private void repaintLast()
	{
		if (lastView != null)
		{
			update(lastView);
		}
	}

	private static long totalCosts(DayStats s)
	{
		long t = 0;
		for (Long v : s.categoryCost.values())
		{
			t += v;
		}
		return t;
	}

	private JPanel section(String key, String title, JPanel body)
	{
		JPanel box = new JPanel(new BorderLayout(0, 4));
		box.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		box.setBorder(new EmptyBorder(6, 6, 6, 6));

		boolean isCollapsed = collapsed.contains(key);
		JLabel header = new JLabel((isCollapsed ? "▸ " : "▾ ") + title);
		header.setFont(FontManager.getRunescapeBoldFont());
		header.setForeground(PURPLE);
		header.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		header.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				if (!collapsed.remove(key))
				{
					collapsed.add(key);
				}
				repaintLast();
			}
		});
		box.add(header, BorderLayout.NORTH);
		body.setVisible(!isCollapsed);
		box.add(body, BorderLayout.CENTER);

		JPanel outer = new JPanel(new BorderLayout());
		outer.setOpaque(false);
		outer.setBorder(new EmptyBorder(0, 0, 6, 0));
		outer.setAlignmentX(Component.LEFT_ALIGNMENT);
		outer.add(box, BorderLayout.CENTER);
		return outer;
	}

	private static JPanel body()
	{
		JPanel p = new JPanel();
		p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
		p.setOpaque(false);
		return p;
	}

	private static JPanel row(String left, String right, Color rightColor)
	{
		return row(left, right, rightColor, null);
	}

	private static JPanel row(String left, String right, Color rightColor, Icon icon)
	{
		JPanel r = new JPanel(new BorderLayout(6, 0));
		r.setOpaque(false);
		r.setAlignmentX(Component.LEFT_ALIGNMENT);
		r.setBorder(new EmptyBorder(1, 0, 1, 0));
		JLabel l = new JLabel(left);
		l.setFont(FontManager.getRunescapeSmallFont());
		l.setForeground(MUTED);
		if (icon != null)
		{
			l.setIcon(icon);
			l.setIconTextGap(4);
		}
		JLabel rr = new JLabel(right);
		rr.setFont(FontManager.getRunescapeSmallFont());
		rr.setForeground(rightColor);
		r.add(l, BorderLayout.WEST);
		r.add(rr, BorderLayout.EAST);
		r.setMaximumSize(new Dimension(Integer.MAX_VALUE, r.getPreferredSize().height));
		return r;
	}

	private static JLabel detail(String text)
	{
		JLabel l = wrapLabel(text, MUTED, TEXT_WIDTH - 25);
		l.setFont(FontManager.getRunescapeSmallFont());
		l.setBorder(new EmptyBorder(0, 10, 0, 0));
		return l;
	}

	private static JLabel wrapLabel(String text, Color color)
	{
		return wrapLabel(text, color, TEXT_WIDTH);
	}

	private static JLabel wrapLabel(String text, Color color, int width)
	{
		String safe = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
		JLabel l = new JLabel("<html><body style='width:" + width + "px'>" + safe + "</body></html>");
		l.setForeground(color);
		l.setAlignmentX(Component.LEFT_ALIGNMENT);
		return l;
	}

	private static JPanel spacer()
	{
		JPanel s = new JPanel();
		s.setOpaque(false);
		s.setPreferredSize(new Dimension(1, 6));
		s.setMaximumSize(new Dimension(Integer.MAX_VALUE, 6));
		s.setAlignmentX(Component.LEFT_ALIGNMENT);
		return s;
	}
}
