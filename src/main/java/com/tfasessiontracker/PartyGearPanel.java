package com.tfasessiontracker;

import com.tfasessiontracker.model.PartyApplicant;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.ImageIcon;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import net.runelite.client.game.ItemManager;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.util.AsyncBufferedImage;
import net.runelite.client.util.ImageUtil;

/**
 * Vista de aplicantes a la party de TFA al estilo del inspector de ToB:
 * - Chips clicables con el nombre (y KC) para alternar entre aplicantes.
 * - Tarjeta con resumen (nivel de combate, KC, estado Nearby/Cached y valor visible).
 * - Lista de los 9 slots visibles de equipo con iconos reales del juego.
 * - Últimos 5 mensajes en el lobby en orden ascendente [0]..[4].
 */
public class PartyGearPanel extends JPanel
{
	private static final Color PURPLE = new Color(0xB57EDC);
	private static final Color MEMBER_TAG = new Color(0x64B5F6);
	private static final Color ACCENT = new Color(0xA64DFF);
	private static final Color ACTIVE_BG = new Color(0x331D47);
	private static final Color CHIP_BG = ColorScheme.DARKER_GRAY_COLOR;
	private static final Color CHIP_HOVER = new Color(0x3A3A3A);
	private static final Color CHIP_BORDER = new Color(0x4A4A4A);
	private static final Color GREEN = new Color(0x3FBF5F);
	private static final Color ORANGE = new Color(0xFFB347);
	private static final Color GOLD = new Color(0xFFC83C);
	private static final Color MUTED = new Color(0xA0A0A0);
	private static final Color TEXT = new Color(0xEAEAEA);
	private static final Color ITEM_TEXT = new Color(0xEFEFEF);
	private static final int GEAR_ICON_W = 28;
	private static final int GEAR_ICON_H = 24;

	private final TfaSessionTrackerPlugin plugin;
	private final List<String> uniqueKeywords = LootValuator.splitLower(TfaConstants.UNIQUES);
	private final Map<Integer, Icon> iconCache = new HashMap<>();
	private final Set<Integer> iconsLoading = new HashSet<>();

	private List<PartyApplicant> applicants = Collections.emptyList();
	private String selectedKey;

	public PartyGearPanel(TfaSessionTrackerPlugin plugin)
	{
		this.plugin = plugin;
		setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
		setOpaque(false);
		rebuild();
	}

	public void setApplicants(List<PartyApplicant> list)
	{
		this.applicants = list == null ? Collections.emptyList() : list;
		if (applicants.isEmpty())
		{
			selectedKey = null;
		}
		else if (findSelected() == null)
		{
			selectedKey = applicants.get(0).key;
		}
		rebuild();
	}

	private PartyApplicant findSelected()
	{
		if (selectedKey == null)
		{
			return null;
		}
		for (PartyApplicant a : applicants)
		{
			if (selectedKey.equals(a.key))
			{
				return a;
			}
		}
		return null;
	}

	private void rebuild()
	{
		removeAll();

		if (applicants.isEmpty())
		{
			add(emptyCard());
			revalidate();
			repaint();
			return;
		}

		PartyApplicant selected = findSelected();
		if (selected == null)
		{
			selected = applicants.get(0);
			selectedKey = selected.key;
		}

		add(chipsBar(selected.key));
		add(Box.createVerticalStrut(6));
		add(summaryCard(selected));
		add(Box.createVerticalStrut(6));
		add(gearCard(selected));
		add(Box.createVerticalStrut(6));
		add(messagesCard(selected));

		revalidate();
		repaint();
	}

	private JPanel emptyCard()
	{
		JPanel card = new JPanel();
		card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
		card.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		card.setBorder(new EmptyBorder(10, 10, 10, 10));
		card.setAlignmentX(Component.LEFT_ALIGNMENT);

		JLabel title = new JLabel("No party applicants");
		title.setFont(FontManager.getRunescapeBoldFont());
		title.setForeground(PURPLE);
		title.setAlignmentX(Component.LEFT_ALIGNMENT);
		card.add(title);
		card.add(Box.createVerticalStrut(6));

		JLabel info = wrapLabel(
			"When someone applies to your TFA party or when you open the Party Board (Applicants or Members tab), "
				+ "their name, worn gear and recent lobby messages appear here automatically.",
			MUTED, 185);
		info.setFont(FontManager.getRunescapeSmallFont());
		card.add(info);
		card.add(Box.createVerticalStrut(6));

		JLabel hint = wrapLabel("Tip: turn on 'Test applicants' in Party gear settings to preview.", MUTED, 185);
		hint.setFont(FontManager.getRunescapeSmallFont());
		card.add(hint);
		card.setMaximumSize(new Dimension(Integer.MAX_VALUE, card.getPreferredSize().height));
		return card;
	}

	private JPanel chipsBar(String activeKey)
	{
		WrapPanel bar = new WrapPanel(4, 4);
		bar.setOpaque(false);
		bar.setAlignmentX(Component.LEFT_ALIGNMENT);
		for (PartyApplicant a : applicants)
		{
			bar.add(applicantChip(a, a.key.equals(activeKey)));
		}
		return bar;
	}

	private JPanel applicantChip(PartyApplicant a, boolean active)
	{
		JPanel chip = new JPanel(new BorderLayout(5, 0));
		chip.setBackground(active ? ACTIVE_BG : CHIP_BG);
		chip.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createLineBorder(active ? ACCENT : CHIP_BORDER, 1),
			new EmptyBorder(4, 7, 4, 7)));
		chip.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

		Color dotColor = a.nearby ? GREEN : (a.gearSeen ? ORANGE : MUTED);
		JLabel dot = new JLabel(new StatusDotIcon(dotColor));
		chip.add(dot, BorderLayout.WEST);

		String suffix = a.normalKc != null
			? " [" + a.normalKc + "]"
			: (a.role == PartyApplicant.Role.MEMBER ? " [M]" : "");
		String labelText = a.name + suffix;
		JLabel name = new JLabel(labelText);
		name.setFont(active ? FontManager.getRunescapeBoldFont() : FontManager.getRunescapeFont());
		name.setForeground(active ? Color.WHITE : TEXT);
		chip.add(name, BorderLayout.CENTER);

		String roleTip = a.role == PartyApplicant.Role.MEMBER ? "Party member" : "Applicant";
		chip.setToolTipText(roleTip + " · " + (a.nearby ? "Nearby in lobby (live gear)" : (a.gearSeen ? "Gear cached" : "Waiting to see player nearby")));
		chip.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				if (!a.key.equals(selectedKey))
				{
					selectedKey = a.key;
					rebuild();
				}
			}

			@Override
			public void mouseEntered(MouseEvent e)
			{
				if (!a.key.equals(selectedKey))
				{
					chip.setBackground(CHIP_HOVER);
				}
			}

			@Override
			public void mouseExited(MouseEvent e)
			{
				chip.setBackground(a.key.equals(selectedKey) ? ACTIVE_BG : CHIP_BG);
			}
		});
		return chip;
	}

	private JPanel summaryCard(PartyApplicant a)
	{
		JPanel card = new JPanel();
		card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
		card.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		card.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createMatteBorder(0, 3, 0, 0, ACCENT),
			new EmptyBorder(6, 8, 6, 8)));
		card.setAlignmentX(Component.LEFT_ALIGNMENT);

		JPanel topRow = new JPanel(new BorderLayout(6, 0));
		topRow.setOpaque(false);
		topRow.setAlignmentX(Component.LEFT_ALIGNMENT);

		JLabel name = new JLabel(a.name);
		name.setFont(FontManager.getRunescapeBoldFont().deriveFont(15f));
		name.setForeground(Color.WHITE);
		topRow.add(name, BorderLayout.WEST);

		String statusText = a.nearby ? "Nearby" : (a.gearSeen ? "Cached" : "Not nearby");
		Color statusColor = a.nearby ? GREEN : (a.gearSeen ? ORANGE : MUTED);
		JLabel status = new JLabel(statusText);
		status.setFont(FontManager.getRunescapeSmallFont());
		status.setForeground(statusColor);
		topRow.add(status, BorderLayout.EAST);
		topRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, topRow.getPreferredSize().height));
		card.add(topRow);

		boolean isMember = a.role == PartyApplicant.Role.MEMBER;
		StringBuilder meta = new StringBuilder();
		meta.append(isMember ? "Member" : "Applicant");
		if (a.combatLevel != null)
		{
			meta.append(" · Cmb ").append(a.combatLevel);
		}
		if (a.normalKc != null)
		{
			meta.append(" · ").append(a.normalKc).append(" KC");
		}
		if (a.practiceKc != null && a.practiceKc > 0)
		{
			meta.append(" · ").append(a.practiceKc).append(" prac");
		}

		card.add(Box.createVerticalStrut(3));
		JPanel subRow = new JPanel(new BorderLayout(6, 0));
		subRow.setOpaque(false);
		subRow.setAlignmentX(Component.LEFT_ALIGNMENT);

		JLabel left = new JLabel(meta.toString());
		left.setFont(FontManager.getRunescapeSmallFont());
		left.setForeground(isMember ? MEMBER_TAG : MUTED);
		subRow.add(left, BorderLayout.WEST);

		if (a.totalGearValue > 0)
		{
			JLabel right = new JLabel("~" + Format.gp(a.totalGearValue));
			right.setFont(FontManager.getRunescapeSmallFont());
			right.setForeground(GOLD);
			subRow.add(right, BorderLayout.EAST);
		}
		subRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, subRow.getPreferredSize().height));
		card.add(subRow);

		card.setMaximumSize(new Dimension(Integer.MAX_VALUE, card.getPreferredSize().height));
		return card;
	}

	private JPanel gearCard(PartyApplicant a)
	{
		JPanel card = new JPanel();
		card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
		card.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		card.setBorder(new EmptyBorder(6, 6, 6, 6));
		card.setAlignmentX(Component.LEFT_ALIGNMENT);

		if (!a.gearSeen)
		{
			JLabel msg = wrapLabel(
				"Player not nearby yet. Their worn gear will appear automatically when they are in the lobby.",
				MUTED, 185);
			msg.setFont(FontManager.getRunescapeSmallFont());
			card.add(msg);
		}
		else if (a.gear.isEmpty())
		{
			JLabel msg = wrapLabel("No visible equipment.", MUTED, 185);
			msg.setFont(FontManager.getRunescapeSmallFont());
			card.add(msg);
		}
		else
		{
			for (int i = 0; i < a.gear.size(); i++)
			{
				if (i > 0)
				{
					card.add(Box.createVerticalStrut(3));
				}
				card.add(gearRow(a.gear.get(i)));
			}
		}

		card.setMaximumSize(new Dimension(Integer.MAX_VALUE, card.getPreferredSize().height));
		return card;
	}

	private JPanel gearRow(PartyApplicant.GearItem item)
	{
		JPanel row = new JPanel(new BorderLayout(8, 0));
		row.setBackground(ColorScheme.DARK_GRAY_COLOR);
		row.setBorder(new EmptyBorder(3, 6, 3, 6));
		row.setAlignmentX(Component.LEFT_ALIGNMENT);

		JLabel ic = new JLabel(icon(item.itemId));
		ic.setPreferredSize(new Dimension(GEAR_ICON_W, GEAR_ICON_H));
		ic.setHorizontalAlignment(JLabel.CENTER);
		ic.setVerticalAlignment(JLabel.CENTER);
		row.add(ic, BorderLayout.WEST);

		JLabel name = new JLabel(item.name);
		name.setFont(FontManager.getRunescapeFont());
		name.setForeground(isUniqueName(item.name) ? PURPLE : ITEM_TEXT);
		row.add(name, BorderLayout.CENTER);

		String tip = item.slot + ": " + item.name + (item.value > 0 ? " (~" + Format.gp(item.value) + ")" : "");
		row.setToolTipText(tip);
		row.setMaximumSize(new Dimension(Integer.MAX_VALUE, Math.max(GEAR_ICON_H + 6, row.getPreferredSize().height)));
		return row;
	}

	private JPanel messagesCard(PartyApplicant a)
	{
		JPanel card = new JPanel();
		card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
		card.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		card.setBorder(new EmptyBorder(6, 8, 6, 8));
		card.setAlignmentX(Component.LEFT_ALIGNMENT);

		JLabel header = new JLabel("[Ascending order of messages]");
		header.setFont(FontManager.getRunescapeSmallFont());
		header.setForeground(MUTED);
		header.setAlignmentX(Component.LEFT_ALIGNMENT);
		card.add(header);
		card.add(Box.createVerticalStrut(4));

		for (int i = 0; i < PartyApplicantTracker.MAX_MESSAGES; i++)
		{
			if (i < a.messages.size())
			{
				JLabel line = wrapLabel("[" + i + "] " + a.messages.get(i), TEXT, 178);
				line.setFont(FontManager.getRunescapeSmallFont());
				card.add(line);
			}
			else
			{
				JLabel line = new JLabel("[" + i + "]");
				line.setFont(FontManager.getRunescapeSmallFont());
				line.setForeground(MUTED);
				line.setAlignmentX(Component.LEFT_ALIGNMENT);
				card.add(line);
			}
		}

		card.setMaximumSize(new Dimension(Integer.MAX_VALUE, card.getPreferredSize().height));
		return card;
	}

	private boolean isUniqueName(String name)
	{
		if (name == null)
		{
			return false;
		}
		String low = name.toLowerCase(Locale.ROOT);
		for (String u : uniqueKeywords)
		{
			if (low.contains(u))
			{
				return true;
			}
		}
		return false;
	}

	private Icon icon(int itemId)
	{
		if (itemId <= 0)
		{
			return null;
		}
		Icon cached = iconCache.get(itemId);
		if (cached != null || iconsLoading.contains(itemId))
		{
			return cached;
		}
		ItemManager im = plugin.getItemManager();
		if (im == null)
		{
			return null;
		}
		iconsLoading.add(itemId);
		AsyncBufferedImage img = im.getImage(itemId);
		img.onLoaded(() -> SwingUtilities.invokeLater(() ->
		{
			iconCache.put(itemId, new ImageIcon(ImageUtil.resizeImage(img, GEAR_ICON_W, GEAR_ICON_H)));
			iconsLoading.remove(itemId);
			rebuild();
		}));
		return null;
	}

	private static JLabel wrapLabel(String text, Color color, int width)
	{
		String safe = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
		JLabel l = new JLabel("<html><body style='width:" + width + "px'>" + safe + "</body></html>");
		l.setForeground(color);
		l.setAlignmentX(Component.LEFT_ALIGNMENT);
		return l;
	}

	private static final class StatusDotIcon implements Icon
	{
		private final Color color;

		private StatusDotIcon(Color color)
		{
			this.color = color;
		}

		@Override
		public void paintIcon(Component c, Graphics g, int x, int y)
		{
			Graphics2D g2 = (Graphics2D) g.create();
			g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g2.setColor(color);
			g2.fillOval(x, y + 1, 6, 6);
			g2.dispose();
		}

		@Override
		public int getIconWidth()
		{
			return 6;
		}

		@Override
		public int getIconHeight()
		{
			return 8;
		}
	}

	/** FlowLayout que calcula correctamente la altura al hacer wrap dentro de un BoxLayout vertical. */
	private static final class WrapPanel extends JPanel
	{
		private final int hgap;
		private final int vgap;

		private WrapPanel(int hgap, int vgap)
		{
			super(new FlowLayout(FlowLayout.LEFT, hgap, vgap));
			this.hgap = hgap;
			this.vgap = vgap;
		}

		@Override
		public Dimension getPreferredSize()
		{
			return computeSize();
		}

		@Override
		public Dimension getMaximumSize()
		{
			Dimension d = computeSize();
			return new Dimension(Integer.MAX_VALUE, d.height);
		}

		private Dimension computeSize()
		{
			Container parent = getParent();
			int maxW = getWidth() > 0 ? getWidth() : (parent != null && parent.getWidth() > 0 ? parent.getWidth() : 206);
			int x = 0;
			int y = 0;
			int rowH = 0;
			for (Component c : getComponents())
			{
				if (!c.isVisible())
				{
					continue;
				}
				Dimension d = c.getPreferredSize();
				if (x > 0 && x + d.width > maxW)
				{
					x = 0;
					y += rowH + vgap;
					rowH = 0;
				}
				x += d.width + hgap;
				rowH = Math.max(rowH, d.height);
			}
			int totalH = Math.max(24, y + rowH);
			return new Dimension(maxW, totalH);
		}
	}
}
