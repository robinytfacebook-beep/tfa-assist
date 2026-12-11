package com.tfasessiontracker;

import com.google.gson.Gson;
import com.google.inject.Provides;
import com.tfasessiontracker.model.BossRecord;
import com.tfasessiontracker.model.BossStat;
import com.tfasessiontracker.model.DaySession;
import com.tfasessiontracker.model.ItemEntry;
import com.tfasessiontracker.model.PartyApplicant;
import com.tfasessiontracker.model.PurpleEntry;
import com.tfasessiontracker.model.RaidRecord;
import com.tfasessiontracker.model.TrackerState;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ScheduledExecutorService;
import java.util.regex.Matcher;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.EnumComposition;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.NPC;
import net.runelite.api.NPCComposition;
import net.runelite.api.Player;
import net.runelite.api.PlayerComposition;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.ActorDeath;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.HitsplatApplied;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.kit.KitType;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetType;
import net.runelite.client.audio.AudioPlayer;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.chat.ChatColorType;
import net.runelite.client.chat.ChatMessageBuilder;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.chat.QueuedMessage;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ClientShutdown;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.ItemStack;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.loottracker.LootReceived;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.util.Filepath;
import net.runelite.client.util.Text;

@Slf4j
@PluginDescriptor(
	name = "TFA Assist",
	description = "The Fractured Archive companion: daily KC, net profit, supplies, dry streaks, boss times, AFK and party applicant gear inspector.",
	tags = {"tfa", "raid", "raids 4", "fractured", "archive", "profit", "supplies", "afk", "gp/h", "party", "gear", "applicants"}
)
public class TfaSessionTrackerPlugin extends Plugin
{
	enum Location
	{
		RAID, LOBBY, OUTSIDE
	}

	@Inject
	private Client client;
	@Inject
	private ClientThread clientThread;
	@Inject
	private TfaSessionConfig config;
	@Inject
	@Getter
	private ItemManager itemManager;
	@Inject
	private ClientToolbar clientToolbar;
	@Inject
	private OverlayManager overlayManager;
	@Inject
	private TfaSessionOverlay overlay;
	@Inject
	private CelebrationOverlay celebrationOverlay;
	@Inject
	private ReminderOverlay reminderOverlay;
	@Inject
	private KcProgressOverlay kcProgressOverlay;
	@Inject
	private ConfigManager configManager;
	/** El aviso de meta ya salió en este inicio de sesión. */
	private boolean reminderShown;
	/** Ticks seguidos ya dentro del juego (sin la pantalla de bienvenida) antes de mostrar el aviso. */
	private int inGameTicks;
	@Inject
	private Gson gson;
	@Inject
	private ScheduledExecutorService executor;
	@Inject
	private ChatMessageManager chatMessageManager;
	@Inject
	private AudioPlayer audioPlayer;

	private Filepath pluginDir;
	private SessionStorage storage;
	private LootValuator valuator;
	private SupplyTracker supplyTracker;
	private BossTracker bossTracker;
	private static final KitType[] VISIBLE_GEAR_SLOTS = {
		KitType.HEAD, KitType.CAPE, KitType.AMULET, KitType.WEAPON,
		KitType.TORSO, KitType.SHIELD, KitType.LEGS, KitType.HANDS, KitType.BOOTS
	};
	private static final String[] VISIBLE_GEAR_LABELS = {
		"Head", "Cape", "Amulet", "Weapon", "Body", "Shield", "Legs", "Hands", "Feet"
	};

	private final AfkTracker afkTracker = new AfkTracker();
	private final PartyApplicantTracker applicantTracker = new PartyApplicantTracker();
	private boolean wasInRaid;
	private boolean wasPartyBoardOpen;

	private TfaSessionPanel panel;
	private NavigationButton navButton;

	private DaySession today;
	@Getter
	private TrackerState state;
	/** Raid en curso (null si no estás en una). */
	@Getter
	private RaidRecord current;
	/** Raid a la que se atribuye el loot que entra (cofre o wheelbarrow). */
	private RaidRecord lootTarget;
	private long lootWindowUntil;

	private Map<Integer, Long> lastCombined = new HashMap<>();
	private Set<Integer> raidRegions = new HashSet<>();
	private Set<Integer> lobbyRegions = new HashSet<>();

	private String accountKey;
	private long lastTickMs;
	private int outsideTicks;
	private int tickCounter;
	private int lastDeathTick = -100;
	private long lastDeathMs;
	private int lastBankTick = -100;
	private boolean dirty;
	private long lastSaveMs;
	/** Detección del cofre: raid asociada, primer tick con cofre único y estabilidad del cofre normal. */
	private RaidRecord chestTrackedRaid;
	private int chestFirstSeenTick = -1;
	private int mineConsecutiveTicks;
	private boolean sawMyNormalChest;
	private int noChestTicks;
	/** Última celebración real (para no celebrar dos veces el mismo purple). */
	private long lastCelebrationMs;
	/** Tiempo oficial de la raid si llegó antes que el mensaje de KC. */
	private long pendingRaidOfficialMs;
	/** Tick en que murió Ocellus P3 (espera el mensaje oficial de KC antes de usar respaldo). */
	private int pendingFinalBossDeathTick = -1;
	/** Última raid cuyo popup de KC ya se mostró o quedó en cola; popup diferido si está sonando "BYE DRYS!". */
	private RaidRecord kcPopupShownRaid;
	private boolean pendingKcPopup;
	private int pendingKcDone;
	private int pendingKcGoal;
	/** Jefes muertos esperando su tiempo oficial (registro -> tick de la muerte). */
	private final Map<BossRecord, Integer> pendingBossKills = new java.util.LinkedHashMap<>();
	/** jugador -> tick de su última muerte contada (evita contar dos veces la misma muerte). */
	private final Map<String, Integer> teamDeathTicks = new HashMap<>();
	/** Detección automática de la raid: estás en la instancia a la que entraste desde el lobby. */
	private boolean inTfaInstance;
	private Location lastLocation = Location.OUTSIDE;
	private boolean chestDecided;
	/** IDs de cofres cercanos (para el overlay de debug). */
	@Getter
	private volatile String nearbyChests = "";
	/** Retomar la raid guardada en el primer tick (al hacer login el jugador aún no está cargado). */
	private boolean pendingResume;

	/** Día que se está viendo en el panel (null = hoy). */
	private volatile String viewDate;
	private volatile DaySession viewedDay;

	// Para el overlay
	@Getter
	private volatile DayStats lastStats;
	@Getter
	private volatile int currentRegion = -1;
	/** Copia del último KC completado (para el overlay). */
	@Getter
	private volatile RaidRecord lastRaid;
	@Getter
	private volatile Location currentLocation = Location.OUTSIDE;

	@Provides
	TfaSessionConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(TfaSessionConfig.class);
	}

	// ------------------------------------------------------------------ ciclo de vida

	@Override
	protected void startUp()
	{
		try
		{
			pluginDir = getPluginDirectory();
		}
		catch (Exception e)
		{
			log.warn("No se pudo obtener el directorio del plugin", e);
		}
		valuator = new LootValuator(itemManager, config);
		supplyTracker = new SupplyTracker(itemManager, valuator);
		bossTracker = new BossTracker(config);
		reloadRegions();

		panel = new TfaSessionPanel(this);
		navButton = NavigationButton.builder()
			.tooltip("TFA Assist")
			.icon(buildIcon())
			.priority(6)
			.panel(panel)
			.build();
		clientToolbar.addNavigation(navButton);
		overlayManager.add(overlay);
		overlayManager.add(celebrationOverlay);
		overlayManager.add(reminderOverlay);
		overlayManager.add(kcProgressOverlay);

		if (client.getGameState() == GameState.LOGGED_IN)
		{
			clientThread.invokeLater(this::initAccount);
		}
	}

	@Override
	protected void shutDown()
	{
		saveNow();
		overlayManager.remove(overlay);
		overlayManager.remove(celebrationOverlay);
		overlayManager.remove(reminderOverlay);
		overlayManager.remove(kcProgressOverlay);
		kcProgressOverlay.hide();
		if (panel != null)
		{
			final TfaSessionPanel p = panel;
			SwingUtilities.invokeLater(p::stopAnimations);
		}
		clientToolbar.removeNavigation(navButton);
		today = null;
		state = null;
		current = null;
		lootTarget = null;
		storage = null;
		accountKey = null;
		lastStats = null;
		resetChestTracking(null);
		pendingFinalBossDeathTick = -1;
		kcPopupShownRaid = null;
		pendingKcPopup = false;
		applicantTracker.clear();
		wasInRaid = false;
		wasPartyBoardOpen = false;
		afkTracker.reset();
	}

	@Subscribe
	public void onClientShutdown(ClientShutdown e)
	{
		saveNow();
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged e)
	{
		if (e.getGameState() == GameState.LOGGED_IN)
		{
			initAccount();
		}
		else if (e.getGameState() == GameState.LOGIN_SCREEN)
		{
			saveNow();
			lastTickMs = 0;
			reminderShown = false;
			inGameTicks = 0;
		}
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged e)
	{
		if (!TfaSessionConfig.GROUP.equals(e.getGroup()))
		{
			return;
		}
		// Interruptores que funcionan como botones: hacen la acción y se apagan solos
		if ("testCelebration".equals(e.getKey()) && "true".equals(e.getNewValue()))
		{
			configManager.setConfiguration(TfaSessionConfig.GROUP, "testCelebration", false);
			testCelebration();
			return;
		}
		if ("testKcPopup".equals(e.getKey()) && "true".equals(e.getNewValue()))
		{
			configManager.setConfiguration(TfaSessionConfig.GROUP, "testKcPopup", false);
			testKcPopup();
			return;
		}
		if ("testApplicants".equals(e.getKey()) && "true".equals(e.getNewValue()))
		{
			configManager.setConfiguration(TfaSessionConfig.GROUP, "testApplicants", false);
			testApplicants();
			return;
		}
		if ("resetDay".equals(e.getKey()) && "true".equals(e.getNewValue()))
		{
			configManager.setConfiguration(TfaSessionConfig.GROUP, "resetDay", false);
			SwingUtilities.invokeLater(() ->
			{
				int ok = javax.swing.JOptionPane.showConfirmDialog(panel,
					"Reset today's KC, net profit, supplies and history?\nYour dry streaks, purples and records are kept.",
					"TFA Assist - Reset day", javax.swing.JOptionPane.YES_NO_OPTION);
				if (ok == javax.swing.JOptionPane.YES_OPTION)
				{
					resetToday();
				}
			});
			return;
		}
		if ("soundChoice".equals(e.getKey()) && e.getNewValue() != null)
		{
			// vista previa al elegir un sonido
			final TfaSessionConfig.SoundChoice choice = config.soundChoice();
			final int vol = config.celebrationVolume();
			executor.execute(() -> SoundPlayer.play(audioPlayer, pluginDir, vol, choice));
		}
		if ("chooseCustomSound".equals(e.getKey()) && "true".equals(e.getNewValue()))
		{
			configManager.setConfiguration(TfaSessionConfig.GROUP, "chooseCustomSound", false);
			SwingUtilities.invokeLater(this::chooseCustomSound);
			return;
		}
		clientThread.invokeLater(() ->
		{
			valuator.reloadConfig();
			bossTracker.reloadConfig(config);
			reloadRegions();
			refreshPanel();
		});
	}

	/** Carga los datos de la cuenta conectada (cada cuenta tiene su carpeta). */
	private void initAccount()
	{
		long hash = client.getAccountHash();
		if (hash == -1)
		{
			return;
		}
		String key = Long.toString(hash);
		if (key.equals(accountKey) && today != null)
		{
			return;
		}
		saveNow();
		accountKey = key;
		storage = new SessionStorage(gson, pluginDir, key);
		state = storage.loadState();
		migrateState();
		today = storage.loadDay(dayKey());
		fixLegacyDeathCosts(today);
		if (state.inProgress != null)
		{
			fixLegacyDeathCost(state.inProgress);
		}
		lastCombined = combined();
		pendingResume = true;
		rearmLootWindow();
		refreshDays();
		refreshPanel();
	}

	/**
	 * Si cerraste RuneLite justo después de un KC sin recoger el loot (wheelbarrow),
	 * el último KC vuelve a aceptar loot durante la ventana configurada. Así un purple
	 * recogido después del reinicio sigue reiniciando el dry.
	 */
	private void rearmLootWindow()
	{
		RaidRecord last = lastCompleted();
		long now = System.currentTimeMillis();
		long window = config.lootWindowMinutes() * 60_000L;
		if (last != null && !last.authoritativeLoot && last.endMs > 0 && now - last.endMs < window)
		{
			lootTarget = last;
			lootWindowUntil = now + window;
		}
	}

	/**
	 * Versiones anteriores sumaban como pérdida el valor de todo lo que desaparecía al morir
	 * (objetos que van a la retrieval), lo que podía dar -4M por una muerte. El coste correcto es
	 * la tarifa fija de wipe: si la raid no se completó y moriste, se cobra la tarifa; si se completó, nada.
	 */
	private void fixLegacyDeathCosts(DaySession day)
	{
		boolean changed = false;
		for (RaidRecord r : day.raids)
		{
			changed |= fixLegacyDeathCost(r);
		}
		if (changed)
		{
			dirty = true;
		}
	}

	/**
	 * La única pérdida por muerte es la tarifa de wipe: 500k (config) si la raid fue un wipe, 0 si no.
	 * Se aplica en cada carga, así corrige datos de versiones que sumaban otras cosas
	 * (valor de objetos o coins que salían del inventario).
	 */
	private boolean fixLegacyDeathCost(RaidRecord r)
	{
		long before = r.deathLoss;
		boolean wasWiped = r.wiped;
		if (!r.wiped && !r.completed && r.abandoned && r.deaths > 0 && r.deathLoss > 0)
		{
			r.wiped = true; // dato antiguo: murió y la raid terminó sin completarse
		}
		r.deathLoss = r.wiped ? config.deathFee() : 0;
		r.feeModel = true;
		r.feeEstimated = false;
		r.feePaidObserved = 0;
		return before != r.deathLoss || wasWiped != r.wiped;
	}

	/** Arregla state.json de versiones anteriores o incompleto. */
	@SuppressWarnings("deprecation")
	private void migrateState()
	{
		if (state.dryStreak != null)
		{
			if (state.personalDry == 0)
			{
				state.personalDry = state.dryStreak;
			}
			state.dryStreak = null;
		}
		if (state.purples == null)
		{
			state.purples = new ArrayList<>();
		}
		if (state.bossStats == null)
		{
			state.bossStats = new HashMap<>();
		}
	}

	/** Si el cliente se cerró en plena raid, retómala o ciérrala como abandonada. */
	private void resumeInProgress()
	{
		RaidRecord r = state.inProgress;
		if (r == null)
		{
			return;
		}
		state.inProgress = null;
		long now = System.currentTimeMillis();
		boolean recent = now - state.lastSeenMs < TfaConstants.RESUME_WINDOW_MS;
		if (recent && today.date.equals(r.day) && location() == Location.RAID)
		{
			current = r;
			// El presupuesto original se perdió: lo que llevas ahora pasa a ser el presupuesto.
			supplyTracker.start(lastCombined);
			bossTracker.reset();
			log.debug("Raid retomada tras reinicio del cliente");
			return;
		}
		if (!r.completed)
		{
			r.abandoned = true;
			if (r.endMs == 0)
			{
				r.endMs = state.lastSeenMs > 0 ? state.lastSeenMs : now;
			}
		}
		DaySession target = today.date.equals(r.day) ? today : storage.loadDay(r.day);
		target.raids.add(r);
		if (target != today)
		{
			storage.saveDay(target);
		}
		dirty = true;
	}

	// ------------------------------------------------------------------ tick principal

	@Subscribe
	public void onGameTick(GameTick e)
	{
		if (today == null)
		{
			initAccount();
			if (today == null)
			{
				return;
			}
		}
		long now = System.currentTimeMillis();
		long elapsed = lastTickMs == 0 ? 600 : Math.min(now - lastTickMs, 3000);
		lastTickMs = now;
		tickCounter++;

		checkDayRollover();

		Player localPlayer = client.getLocalPlayer();
		Location loc = currentLocation;
		if (localPlayer != null)
		{
			loc = location();
			lastLocation = loc;
			currentLocation = loc;
			if (pendingResume)
			{
				pendingResume = false;
				lastCombined = combined();
				resumeInProgress();
			}
		}

		// --- AFK
		int idleTicks = Math.min(client.getMouseIdleTicks(), client.getKeyboardIdleTicks());
		AfkTracker.Result r = afkTracker.tick((long) idleTicks * TfaConstants.CLIENT_TICK_MS, elapsed,
			config.afkThresholdSeconds() * 1000L, config.afkBreakMinutes() * 60_000L);
		today.activeMs = Math.max(0, today.activeMs + r.activeMs);
		today.breakMs = Math.max(0, today.breakMs + r.breakMs);
		if (r.afkMs != 0)
		{
			switch (loc)
			{
				case RAID:
					today.afkRaidMs = Math.max(0, today.afkRaidMs + r.afkMs);
					if (current != null)
					{
						current.afkMs = Math.max(0, current.afkMs + r.afkMs);
					}
					break;
				case LOBBY:
					today.afkLobbyMs = Math.max(0, today.afkLobbyMs + r.afkMs);
					break;
				default:
					today.afkOutsideMs = Math.max(0, today.afkOutsideMs + r.afkMs);
			}
		}

		// --- estado de la raid (no transicionar en ticks de carga sin jugador local)
		if (localPlayer != null)
		{
			if (loc == Location.RAID)
			{
				outsideTicks = 0;
				if (current == null)
				{
					startRaid(now);
				}
				else
				{
					updateTeamSize();
				}
			}
			else if (current != null)
			{
				if (current.completed)
				{
					if (loc == Location.LOBBY || ++outsideTicks >= TfaConstants.COMPLETED_EXIT_TICKS)
					{
						finishRaid(now);
					}
				}
				else if (++outsideTicks > TfaConstants.ABANDON_TICKS)
				{
					finishRaid(now);
				}
			}
		}

		if (pendingFinalBossDeathTick >= 0 && current != null && !current.completed
			&& client.getTickCount() - pendingFinalBossDeathTick >= TfaConstants.FINAL_BOSS_FALLBACK_TICKS)
		{
			pendingFinalBossDeathTick = -1;
			onRaidCompleted(null);
		}

		scanRewardChests();
		pollPartyApplicants(loc, now);
		flushPendingBossKills(false);
		maybeRemindGoal();
		supplyTracker.tick();
		if (pendingKcPopup && !celebrationOverlay.isPlaying())
		{
			pendingKcPopup = false;
			if (config.kcPopup())
			{
				kcProgressOverlay.show(pendingKcDone, pendingKcGoal);
			}
		}
		if (lootTarget != null && current != lootTarget && now > lootWindowUntil)
		{
			lootTarget = null;
		}

		dirty = true;
		if (now - lastSaveMs > 30_000)
		{
			saveAsync();
		}
		if (tickCounter % 3 == 0)
		{
			refreshPanel();
		}
	}

	private void checkDayRollover()
	{
		String key = dayKey();
		if (!key.equals(today.date))
		{
			saveNow();
			today = storage.loadDay(key);
			if (current != null)
			{
				current.day = key;
			}
			refreshDays();
		}
	}

	String dayKey()
	{
		return LocalDateTime.now().minusHours(config.resetHour()).toLocalDate().toString();
	}

	private Location location()
	{
		Player p = client.getLocalPlayer();
		if (p == null)
		{
			currentRegion = -1;
			return Location.OUTSIDE;
		}
		WorldPoint wp = WorldPoint.fromLocalInstance(client, p.getLocalLocation());
		int region = wp == null ? -1 : wp.getRegionID();
		currentRegion = region;
		boolean instance = client.getTopLevelWorldView().isInstance();
		if (lobbyRegions.contains(region) && !instance)
		{
			inTfaInstance = false;
			return Location.LOBBY;
		}
		if (raidRegions.contains(region))
		{
			inTfaInstance = instance;
			return Location.RAID;
		}
		// Detección automática: si pasaste del lobby a una instancia, estás en la raid
		// (todas sus salas, sin importar su región) hasta que salgas de la instancia.
		if (instance && (inTfaInstance || lastLocation == Location.LOBBY))
		{
			inTfaInstance = true;
			return Location.RAID;
		}
		if (!instance)
		{
			inTfaInstance = false;
		}
		return Location.OUTSIDE;
	}

	private void reloadRegions()
	{
		Set<Integer> raid = new HashSet<>(TfaConstants.RAID_REGIONS);

		Set<Integer> lobby = new HashSet<>(TfaConstants.LOBBY_REGIONS);

		raidRegions = raid;
		lobbyRegions = lobby;
	}

	boolean regionsConfigured()
	{
		return !raidRegions.isEmpty();
	}

	// ------------------------------------------------------------------ raid

	private void startRaid(long now)
	{
		current = new RaidRecord();
		current.day = today.date;
		current.startMs = now;
		current.feeModel = true;
		current.teamDeathsTracked = true;
		teamDeathTicks.clear();
		lastCombined = combined();
		supplyTracker.start(lastCombined);
		bossTracker.reset();
		lootTarget = null;
		resetChestTracking(current);
		pendingRaidOfficialMs = 0;
		pendingFinalBossDeathTick = -1;
		pendingBossKills.clear();
		updateTeamSize();
		saveAsync();
	}

	private void onRaidCompleted(Integer kcTotal)
	{
		pendingFinalBossDeathTick = -1;
		long now = System.currentTimeMillis();
		if (current == null)
		{
			// KC detectado sin haber visto el inicio (regiones sin configurar, por ejemplo)
			current = new RaidRecord();
			current.day = today.date;
			current.startMs = now;
			current.noTiming = true;
			current.feeModel = true;
		}
		if (!current.completed)
		{
			current.completed = true;
			current.endMs = now;
			current.kcDay = countCompleted() + 1;
			state.totalKc++;
			if (pendingRaidOfficialMs > 0 && current.officialMs == 0)
			{
				current.officialMs = pendingRaidOfficialMs;
			}
			pendingRaidOfficialMs = 0;
			countDry(current);
			triggerKcPopup(current);
			if (!current.noTiming)
			{
				long d = current.durationMs(now);
				if (state.bestRaidMs == 0 || d < state.bestRaidMs)
				{
					current.pb = state.bestRaidMs > 0;
					state.bestRaidMs = d;
				}
			}
		}
		else if (kcTotal != null && kcPopupShownRaid != current)
		{
			// Si el respaldo corrió antes del mensaje oficial de KC, asegura mostrar el popup al llegar el KC real
			triggerKcPopup(current);
		}
		if (kcTotal != null)
		{
			current.kcTotal = kcTotal;
		}
		bossTracker.closeAll(now);
		supplyTracker.stop();
		lootTarget = current;
		lootWindowUntil = Long.MAX_VALUE;
		if (current.noTiming)
		{
			finishRaid(now);
		}
		saveAsync();
	}

	private void triggerKcPopup(RaidRecord r)
	{
		if (!config.kcPopup() || r == null)
		{
			return;
		}
		kcPopupShownRaid = r;
		int done = r.kcDay > 0 ? r.kcDay : countCompleted();
		int goal = today != null ? today.goalKc : 0;
		if (celebrationOverlay.isPlaying())
		{
			pendingKcPopup = true;
			pendingKcDone = done;
			pendingKcGoal = goal;
		}
		else
		{
			pendingKcPopup = false;
			kcProgressOverlay.show(done, goal);
		}
	}

	private void finishRaid(long now)
	{
		RaidRecord r = current;
		if (r == null)
		{
			return;
		}
		if (pendingFinalBossDeathTick >= 0 && !r.completed)
		{
			pendingFinalBossDeathTick = -1;
			onRaidCompleted(null);
			r = current;
			if (r == null)
			{
				return;
			}
		}
		if (!r.completed)
		{
			r.abandoned = true;
			r.endMs = now;
			// La raid te sacó poco después de morir: murió todo el equipo -> tarifa de wipe (una vez)
			if (!r.wiped && r.deaths > 0 && lastDeathMs > 0 && now - lastDeathMs <= TfaConstants.WIPE_WINDOW_MS)
			{
				r.wiped = true;
				r.deathLoss = config.deathFee(); // tarifa fija por wipe, una sola vez
				if (config.chatSummary())
				{
					chatMessageManager.queue(QueuedMessage.builder()
						.type(ChatMessageType.CONSOLE)
						.runeLiteFormattedMessage(new ChatMessageBuilder()
							.append(ChatColorType.HIGHLIGHT).append("TFA wipe")
							.append(ChatColorType.NORMAL).append(" · wipe fee -" + Format.gp(config.deathFee())
								+ " · raid cost -" + Format.gp(r.supplyCost + r.deathLoss))
							.build())
						.build());
				}
			}
		}
		else
		{
			lootWindowUntil = now + config.lootWindowMinutes() * 60_000L;
		}
		bossTracker.closeAll(now);
		flushPendingBossKills(true);
		supplyTracker.stop();
		if (!today.raids.contains(r))
		{
			today.raids.add(r);
		}
		current = null;
		outsideTicks = 0;
		if (r.completed)
		{
			if (config.kcPopup() && kcPopupShownRaid != r)
			{
				triggerKcPopup(r);
			}
			else if (pendingKcPopup && !celebrationOverlay.isPlaying())
			{
				pendingKcPopup = false;
				if (config.kcPopup())
				{
					kcProgressOverlay.show(pendingKcDone, pendingKcGoal);
				}
			}
			lastRaid = copy(r, RaidRecord.class);
			sendChatSummary(r);
		}
		saveAsync();
		refreshPanel();
	}

	/** "TFA #4 · 31:05 · +4.2M neto · Hoy: 4 KC · +39.3M" en el chat del juego. */
	private void sendChatSummary(RaidRecord r)
	{
		if (!config.chatSummary())
		{
			return;
		}
		boolean includeDeath = config.includeDeathLoss();
		DayStats s = DayStats.compute(today, null, includeDeath, System.currentTimeMillis());
		long net = r.profit(includeDeath);
		ChatMessageBuilder b = new ChatMessageBuilder()
			.append(ChatColorType.HIGHLIGHT)
			.append("TFA #" + r.kcDay)
			.append(ChatColorType.NORMAL)
			.append(" · " + (r.noTiming ? "--:--" : Format.duration(r.durationMs(r.endMs)))
				+ " · " + Format.signedGp(net) + " net"
				+ (r.pb ? " · New PB!" : "")
				+ (r.hadUnique ? " · Purple!" : "")
				+ " · Dry " + state.personalDry + " (team " + state.teamDry + ")"
				+ " · Today: " + s.kc + " KC, " + Format.signedGp(s.profit));
		chatMessageManager.queue(QueuedMessage.builder()
			.type(ChatMessageType.CONSOLE)
			.runeLiteFormattedMessage(b.build())
			.build());
	}

	private int countCompleted()
	{
		int n = 0;
		for (RaidRecord r : today.raids)
		{
			if (r.completed)
			{
				n++;
			}
		}
		return n;
	}

	private void updateTeamSize()
	{
		if (current == null)
		{
			return;
		}
		int n = 0;
		for (Player ignored : client.getTopLevelWorldView().players())
		{
			n++;
		}
		current.teamSize = Math.max(current.teamSize, Math.max(1, n));
	}

	// ------------------------------------------------------------------ eventos del juego

	@Subscribe
	public void onItemContainerChanged(ItemContainerChanged e)
	{
		if (today == null)
		{
			return;
		}
		int id = e.getContainerId();
		if (id == TfaConstants.BANK)
		{
			lastBankTick = client.getTickCount();
			// Si abres el banco, lo que entre al inventario ya no es loot
			if (lootTarget != null && lootTarget != current)
			{
				lootTarget = null;
			}
			return;
		}
		if (id != TfaConstants.INVENTORY && id != TfaConstants.EQUIPMENT)
		{
			return;
		}
		onCarriedItemsChanged();
	}

	/** Cambian las runas del rune pouch o los varbits de cofres de la bóveda. */
	@Subscribe
	public void onVarbitChanged(VarbitChanged e)
	{
		if (today == null)
		{
			return;
		}
		int varbitId = e.getVarbitId();
		if (isRunePouchVarbit(varbitId))
		{
			onCarriedItemsChanged();
		}
		else if (TfaConstants.isVaultChestVarbit(varbitId))
		{
			scanRewardChests();
		}
	}

	private static boolean isRunePouchVarbit(int varbitId)
	{
		for (int v : TfaConstants.RUNE_POUCH_TYPE_VARBITS)
		{
			if (v == varbitId)
			{
				return true;
			}
		}
		for (int v : TfaConstants.RUNE_POUCH_AMOUNT_VARBITS)
		{
			if (v == varbitId)
			{
				return true;
			}
		}
		return false;
	}

	/** Inventario, equipo o rune pouch cambiaron: actualiza supplies y loot. */
	private void onCarriedItemsChanged()
	{
		Map<Integer, Long> now = combined();
		if (current != null && !current.completed)
		{
			supplyTracker.onChange(now, current);
		}
		if (lootTarget != null && !lootTarget.authoritativeLoot)
		{
			for (Map.Entry<Integer, Long> it : now.entrySet())
			{
				long diff = it.getValue() - lastCombined.getOrDefault(it.getKey(), 0L);
				if (diff > 0)
				{
					addLoot(lootTarget, it.getKey(), diff);
				}
			}
		}
		lastCombined = now;
		dirty = true;
	}

	@Subscribe
	public void onChatMessage(ChatMessage e)
	{
		if (today == null)
		{
			return;
		}
		ChatMessageType t = e.getType();
		if (t == ChatMessageType.PUBLICCHAT || t == ChatMessageType.MODCHAT)
		{
			if (currentLocation == Location.LOBBY || isPartyBoardOpen())
			{
				if (applicantTracker.recordLobbyMessage(e.getName(), Text.removeTags(e.getMessage())))
				{
					pushApplicants(false);
				}
			}
			return;
		}
		if (t != ChatMessageType.GAMEMESSAGE && t != ChatMessageType.SPAM
			&& t != ChatMessageType.BROADCAST && t != ChatMessageType.FRIENDSCHATNOTIFICATION)
		{
			return;
		}
		String msg = TfaConstants.normalizeSpaces(Text.removeTags(e.getMessage()));
		String appliedPlayer = PartyApplicantTracker.extractAppliedPlayer(msg);
		if (appliedPlayer != null)
		{
			long now = System.currentTimeMillis();
			if (applicantTracker.onChatApplied(appliedPlayer, now))
			{
				applicantTracker.updateNearbyGear(scanNearbyApplicantGear(), now);
				pushApplicants(config.autoSwitchApplicants());
			}
			return;
		}
		String joinedPlayer = PartyApplicantTracker.extractJoinedPlayer(msg);
		if (joinedPlayer != null)
		{
			if (applicantTracker.onChatJoined(joinedPlayer))
			{
				pushApplicants(false);
			}
			return;
		}
		String lowMsg = msg.toLowerCase();
		if (lowMsg.contains("party") && lowMsg.contains("disband"))
		{
			if (applicantTracker.clear())
			{
				pushApplicants(false);
			}
			return;
		}
		Matcher ch = TfaConstants.CHALLENGE_PATTERN.matcher(msg);
		if (ch.find())
		{
			onOfficialBossTime(ch.group(1).trim(), Format.parseGameTime(ch.group(2)));
		}
		Matcher tt = TfaConstants.TOTAL_TIME_PATTERN.matcher(msg);
		if (tt.find())
		{
			onOfficialRaidTime(Format.parseGameTime(tt.group(1)));
		}
		Matcher m = TfaConstants.KC_PATTERN.matcher(msg);
		if (m.find() && m.group(1).toLowerCase().contains(TfaConstants.RAID_KEY))
		{
			Integer kc = null;
			try
			{
				kc = Integer.parseInt(m.group(2).replace(",", ""));
			}
			catch (NumberFormatException ignored)
			{
			}
			onRaidCompleted(kc);
			return;
		}
		Matcher pm = TfaConstants.PURPLE_PATTERN.matcher(msg);
		if (pm.find())
		{
			onPurpleMessage(group(pm, "who"), group(pm, "item"));
			return;
		}
		if (msg.startsWith(TfaConstants.LEAVE_MESSAGE))
		{
			// Saliste de la raid: se cierra al momento (completada, abandonada o wipe)
			if (current != null)
			{
				finishRaid(System.currentTimeMillis());
			}
			return;
		}
		if (msg.startsWith(TfaConstants.DEATH_MESSAGE))
		{
			onLocalDeath();
		}
	}

	@Subscribe
	public void onActorDeath(ActorDeath e)
	{
		if (today == null || current == null)
		{
			return;
		}
		if (e.getActor() == client.getLocalPlayer())
		{
			onLocalDeath();
		}
		else if (e.getActor() instanceof Player)
		{
			// Un compañero murió: no se muestra, pero la raid deja de ser clean
			countTeamDeath(e.getActor().getName());
		}
		else if (e.getActor() instanceof NPC)
		{
			NPC npc = (NPC) e.getActor();
			int npcId = npc.getId();
			String name = npc.getName();
			// Ignora transiciones de fase (Ocellus P1/P2, intro, pet) para no cerrar la raid antes de tiempo
			if (!TfaConstants.isNonFinalOcellus(npcId))
			{
				BossRecord killed = bossTracker.onDeath(name, System.currentTimeMillis());
				if (killed != null)
				{
					// Se espera el "Challenge complete" del juego para usar el tiempo oficial
					pendingBossKills.put(killed, client.getTickCount());
				}
				if (TfaConstants.isFinalBossDeath(npcId, bossTracker.isFinalBoss(name))
					&& !current.completed && pendingFinalBossDeathTick < 0)
				{
					pendingFinalBossDeathTick = client.getTickCount();
				}
			}
		}
	}

	@Subscribe
	public void onHitsplatApplied(HitsplatApplied e)
	{
		if (current != null && !current.completed && e.getActor() instanceof NPC)
		{
			bossTracker.onHit(e.getActor().getName(), System.currentTimeMillis(), current);
		}
	}

	/** Evento del Loot Tracker oficial. Si RuneLite soporta TFA, este loot es el más fiable. */
	@Subscribe
	public void onLootReceived(LootReceived e)
	{
		if (today == null || e.getName() == null
			|| !e.getName().toLowerCase().contains(TfaConstants.RAID_KEY))
		{
			return;
		}
		RaidRecord target = lootTarget != null ? lootTarget : lastCompleted();
		if (target == null)
		{
			return;
		}
		if (!target.authoritativeLoot)
		{
			target.loot.clear();
			target.authoritativeLoot = true;
		}
		Collection<ItemStack> items = e.getItems();
		for (ItemStack s : items)
		{
			addLoot(target, s.getId(), s.getQuantity());
		}
		dirty = true;
	}

	private RaidRecord lastCompleted()
	{
		for (int i = today.raids.size() - 1; i >= 0; i--)
		{
			if (today.raids.get(i).completed)
			{
				return today.raids.get(i);
			}
		}
		return null;
	}

	private void onLocalDeath()
	{
		if (current == null || client.getTickCount() - lastDeathTick < 5)
		{
			return; // evita contar dos veces (chat + ActorDeath)
		}
		lastDeathTick = client.getTickCount();
		current.deaths++;
		Player me = client.getLocalPlayer();
		countTeamDeath(me != null ? me.getName() : "you");
		lastDeathMs = System.currentTimeMillis();
		// Morir dentro de la raid es gratis; la tarifa solo se paga si muere todo el equipo (wipe)
		supplyTracker.beginDeathWindow();
		saveAsync();
	}

	/** Cuenta una muerte de cualquier jugador del equipo dentro de la raid (para saber si fue clean). */
	private void countTeamDeath(String name)
	{
		if (current == null || current.completed || name == null)
		{
			return;
		}
		int tick = client.getTickCount();
		Integer last = teamDeathTicks.get(name);
		if (last != null && tick - last < TfaConstants.DEATH_WINDOW_TICKS)
		{
			return;
		}
		teamDeathTicks.put(name, tick);
		current.teamDeathsTracked = true;
		current.teamDeaths++;
		dirty = true;
	}

	private void addLoot(RaidRecord r, int itemId, long qty)
	{
		int id = itemManager.canonicalize(itemId);
		String name = valuator.name(id);
		long value = valuator.lootValue(id, name);
		boolean unique = valuator.isUnique(name);
		ItemEntry existing = null;
		for (ItemEntry e : r.loot)
		{
			if (e.id == id)
			{
				existing = e;
				break;
			}
		}
		if (existing != null)
		{
			existing.qty += qty;
		}
		else
		{
			r.loot.add(new ItemEntry(id, name, qty, value, unique));
		}
		if (unique)
		{
			markPersonalPurple(r, name);
			fillPurpleItem(name);
		}
	}

	// ------------------------------------------------------------------ dry y purples

	/**
	 * Al completar un KC suma 1 a los contadores de dry, salvo que en esta raid ya se haya visto
	 * un purple (entonces quedan en 0). Solo se ejecuta una vez por raid.
	 */
	private void countDry(RaidRecord r)
	{
		DryLogic.onKcCompleted(state, r);
	}

	/** Recibiste un purple: reinicia dry personal y de equipo y lo registra. */
	private void markPersonalPurple(RaidRecord r, String item)
	{
		if (r == null)
		{
			r = lootTarget != null ? lootTarget : lastCompleted(); // nunca sin raid: evita contar dos veces
		}
		Player me = client.getLocalPlayer();
		PurpleEntry e = DryLogic.onPersonalPurple(state, r, item, me != null ? me.getName() : null,
			today.date, System.currentTimeMillis());
		if (e != null)
		{
			saveAsync();
			celebrate(e.personalDryAt);
		}
	}

	/** Animación "BYE DRYS!" + sonido. */
	void celebrate(int dryAt)
	{
		celebrate(dryAt, false);
	}

	/** Una sola celebración por purple: si ya se celebró hace poco, no se repite. */
	private void celebrate(int dryAt, boolean test)
	{
		long now = System.currentTimeMillis();
		if (!test && now - lastCelebrationMs < TfaConstants.CELEBRATION_COOLDOWN_MS)
		{
			return;
		}
		if (!test)
		{
			lastCelebrationMs = now;
		}
		if (config.celebration())
		{
			kcProgressOverlay.hide();
			celebrationOverlay.play(dryAt);
		}
		if (config.celebrationSound())
		{
			final int vol = config.celebrationVolume();
			final TfaSessionConfig.SoundChoice choice = config.soundChoice();
			executor.execute(() -> SoundPlayer.play(audioPlayer, pluginDir, vol, choice));
		}
	}

	/** Botón "Test KC popup" en la configuración. */
	void testKcPopup()
	{
		clientThread.invokeLater(() ->
		{
			int done = today != null ? Math.max(1, countCompleted()) : 1;
			int goal = today != null ? today.goalKc : 0;
			kcProgressOverlay.show(done, goal);
		});
	}

	// ------------------------------------------------------------------ aplicantes de party (equipo visible)

	private boolean isPartyBoardOpen()
	{
		Widget w = client.getWidget(TfaConstants.WIDGET_TFA_PARTY_GROUP, 0);
		return w != null && !w.isHidden();
	}

	private void openApplicantsSidebar()
	{
		SwingUtilities.invokeLater(() ->
		{
			if (panel != null)
			{
				panel.openApplicantsTab();
			}
			if (navButton != null)
			{
				clientToolbar.openPanel(navButton);
			}
		});
	}

	private void pollPartyApplicants(Location loc, long now)
	{
		if (loc == Location.RAID)
		{
			wasPartyBoardOpen = false;
			if (!wasInRaid)
			{
				wasInRaid = true;
				if (applicantTracker.clear())
				{
					pushApplicants(false);
				}
				SwingUtilities.invokeLater(() ->
				{
					if (panel != null)
					{
						panel.showSessionTab();
					}
				});
			}
			return;
		}
		wasInRaid = false;

		boolean boardOpen = isPartyBoardOpen();
		if (boardOpen && !wasPartyBoardOpen && config.autoSwitchApplicants())
		{
			openApplicantsSidebar();
		}
		wasPartyBoardOpen = boardOpen;

		boolean changed = false;
		boolean hasNew = false;

		List<PartyApplicantTracker.ParsedRow> applicantRows = readBoardRows(
			TfaConstants.WIDGET_TFA_APPLICANTS_PANEL,
			TfaConstants.WIDGET_TFA_APPLICANTS_LIST,
			TfaConstants.WIDGET_TFA_APPLICANTS_LIST_CONTAINER);
		if (applicantRows != null)
		{
			PartyApplicantTracker.SyncResult res = applicantTracker.syncFromBoard(applicantRows, now);
			changed |= res.changed;
			hasNew |= res.hasNewApplicant;
		}

		List<PartyApplicantTracker.ParsedRow> memberRows = readBoardRows(
			TfaConstants.WIDGET_TFA_MEMBERS_PANEL,
			TfaConstants.WIDGET_TFA_MEMBERS_LIST,
			TfaConstants.WIDGET_TFA_MEMBERS_LIST_CONTAINER);
		if (memberRows != null)
		{
			Player me = client.getLocalPlayer();
			String meKey = me != null && me.getName() != null
				? PartyApplicantTracker.normalizeName(me.getName())
				: null;
			PartyApplicantTracker.SyncResult res = applicantTracker.syncMembersFromBoard(memberRows, meKey, now);
			changed |= res.changed;
			hasNew |= res.hasNewApplicant;
		}

		if (applicantTracker.size() > 0 && !applicantTracker.isPreviewMode())
		{
			changed |= applicantTracker.updateNearbyGear(scanNearbyApplicantGear(), now);
		}

		if (changed)
		{
			pushApplicants(hasNew && config.autoSwitchApplicants());
		}
	}

	private List<PartyApplicantTracker.ParsedRow> readBoardRows(int panelId, int listId, int containerId)
	{
		Widget subPanel = client.getWidget(panelId);
		Widget list = client.getWidget(listId);
		if (subPanel == null || subPanel.isHidden() || list == null || list.isHidden())
		{
			return null;
		}
		List<PartyApplicantTracker.WidgetCell> cells = new ArrayList<>();
		collectWidgetCells(list, cells);
		if (cells.isEmpty())
		{
			Widget container = client.getWidget(containerId);
			if (container != null && !container.isHidden())
			{
				collectWidgetCells(container, cells);
			}
		}
		return PartyApplicantTracker.parseApplicantRows(cells);
	}

	private static void collectWidgetCells(Widget root, List<PartyApplicantTracker.WidgetCell> out)
	{
		if (root == null)
		{
			return;
		}
		addWidgetChildren(root.getDynamicChildren(), out);
		addWidgetChildren(root.getStaticChildren(), out);
		addWidgetChildren(root.getNestedChildren(), out);
	}

	private static void addWidgetChildren(Widget[] children, List<PartyApplicantTracker.WidgetCell> out)
	{
		if (children == null)
		{
			return;
		}
		for (Widget w : children)
		{
			if (w == null || w.isHidden())
			{
				continue;
			}
			int x = w.getRelativeX() != 0 ? w.getRelativeX() : w.getOriginalX();
			int y = w.getRelativeY() != 0 ? w.getRelativeY() : w.getOriginalY();
			boolean isText = w.getType() == WidgetType.TEXT;
			out.add(new PartyApplicantTracker.WidgetCell(x, y, isText, w.getText(), w.getName(), w.getActions()));
		}
	}

	private Map<String, List<PartyApplicant.GearItem>> scanNearbyApplicantGear()
	{
		Map<String, List<PartyApplicant.GearItem>> out = new HashMap<>();
		for (Player p : client.getTopLevelWorldView().players())
		{
			if (p == null || p.getName() == null)
			{
				continue;
			}
			String key = PartyApplicantTracker.normalizeName(p.getName());
			if (!applicantTracker.hasApplicant(key))
			{
				continue;
			}
			PlayerComposition comp = p.getPlayerComposition();
			if (comp == null)
			{
				continue;
			}
			List<PartyApplicant.GearItem> items = new ArrayList<>();
			for (int i = 0; i < VISIBLE_GEAR_SLOTS.length; i++)
			{
				int rawId = comp.getEquipmentId(VISIBLE_GEAR_SLOTS[i]);
				if (rawId < 0)
				{
					continue;
				}
				int id = itemManager.canonicalize(rawId);
				String itemName = itemManager.getItemComposition(id).getName();
				if (itemName == null || itemName.isEmpty() || "null".equalsIgnoreCase(itemName))
				{
					continue;
				}
				long price = Math.max(0L, itemManager.getItemPrice(id));
				items.add(new PartyApplicant.GearItem(VISIBLE_GEAR_LABELS[i], id, itemName, price));
			}
			out.put(key, items);
		}
		return out;
	}

	private void pushApplicants(boolean autoSwitch)
	{
		final List<PartyApplicant> snap = applicantTracker.snapshot();
		SwingUtilities.invokeLater(() ->
		{
			if (panel != null)
			{
				panel.updateApplicants(snap, autoSwitch);
			}
			if (autoSwitch && navButton != null)
			{
				clientToolbar.openPanel(navButton);
			}
		});
	}

	void clearApplicants()
	{
		clientThread.invokeLater(() ->
		{
			if (applicantTracker.clear())
			{
				pushApplicants(false);
			}
		});
	}

	void testApplicants()
	{
		clientThread.invokeLater(() ->
		{
			long now = System.currentTimeMillis();
			List<PartyApplicant> samples = new ArrayList<>();

			PartyApplicant a1 = sampleApplicant("Mr Nose", 124, 596, 12, now,
				new int[]{27235, 28955, 20997, 27238, 27241, 26235, 31097},
				new String[]{"Head", "Cape", "Weapon", "Body", "Legs", "Hands", "Feet"},
				new String[]{"Rdps", "Mdps"});
			PartyApplicant a2 = sampleApplicant("BkZasker", 126, 401, 4, now,
				new int[]{26382, 21295, 29801, 22325, 26384, 26386, 22981, 31097},
				new String[]{"Head", "Cape", "Amulet", "Weapon", "Body", "Legs", "Hands", "Feet"},
				new String[]{"Melee DPS + specs", "Ready"});
			PartyApplicant a3 = sampleApplicant("ZLS", 123, 189, 0, now,
				new int[]{21018, 12002, 27275, 21021, 21024, 13235},
				new String[]{"Head", "Amulet", "Weapon", "Body", "Legs", "Feet"},
				new String[]{"Mage / freeze"});
			a3.nearby = false;

			samples.add(a1);
			samples.add(a2);
			samples.add(a3);
			applicantTracker.setPreviewApplicants(samples);
			pushApplicants(true);
		});
	}

	private PartyApplicant sampleApplicant(String name, int combat, int kc, int pracKc, long now,
		int[] itemIds, String[] slots, String[] msgs)
	{
		PartyApplicant a = new PartyApplicant(name, PartyApplicantTracker.normalizeName(name));
		a.combatLevel = combat;
		a.normalKc = kc;
		a.practiceKc = pracKc;
		a.nearby = true;
		a.gearSeen = true;
		a.appliedMs = now;
		a.lastSeenMs = now;
		long total = 0;
		for (int i = 0; i < itemIds.length; i++)
		{
			int id = itemManager.canonicalize(itemIds[i]);
			String itemName = itemManager.getItemComposition(id).getName();
			long price = Math.max(0L, itemManager.getItemPrice(id));
			total += price;
			a.gear.add(new PartyApplicant.GearItem(slots[i], id, itemName, price));
		}
		a.totalGearValue = total;
		for (String m : msgs)
		{
			a.messages.add(m);
		}
		return a;
	}

	/**
	 * Elige un sonido WAV mediante Filepath.Chooser y lo copia a ~/.runelite/tfa-session-tracker/custom-sound.wav.
	 * Solo se lee esa copia (dentro de la carpeta de RuneLite). Se ejecuta en el hilo de Swing.
	 */
	private void chooseCustomSound()
	{
		List<Filepath> chosen = new Filepath.Chooser()
			.setIsOpen()
			.setAcceptsFiles()
			.setDialogTitle("Choose a celebration sound (WAV)")
			.addExtensionFilter("WAV sound (*.wav)", "wav")
			.showDialog(panel);
		if (chosen == null || chosen.isEmpty())
		{
			return;
		}
		Filepath src = chosen.get(0);
		if (src == null || !src.isFile())
		{
			return;
		}
		try
		{
			if (src.size() > 5L * 1024 * 1024)
			{
				javax.swing.JOptionPane.showMessageDialog(panel, "The sound file is too big (max 5 MB).", "TFA Assist",
					javax.swing.JOptionPane.WARNING_MESSAGE);
				return;
			}
		}
		catch (Exception ex)
		{
			log.warn("No se pudo comprobar el tamaño del sonido", ex);
			return;
		}
		if (!SoundPlayer.isPlayable(src))
		{
			javax.swing.JOptionPane.showMessageDialog(panel, "This file can't be played. Please choose a WAV file.",
				"TFA Assist", javax.swing.JOptionPane.WARNING_MESSAGE);
			return;
		}
		final Filepath dst = SoundPlayer.customSoundFile(pluginDir);
		if (dst == null)
		{
			javax.swing.JOptionPane.showMessageDialog(panel,
				"Could not save the sound file.", "TFA Assist", javax.swing.JOptionPane.WARNING_MESSAGE);
			return;
		}
		executor.execute(() ->
		{
			try
			{
				Filepath parent = dst.getParent();
				if (parent != null)
				{
					parent.createDirectories();
				}
				src.copyTo(dst, StandardCopyOption.REPLACE_EXISTING);
				configManager.setConfiguration(TfaSessionConfig.GROUP, "soundChoice", TfaSessionConfig.SoundChoice.CUSTOM);
				SoundPlayer.play(audioPlayer, pluginDir, config.celebrationVolume(), true); // vista previa
			}
			catch (Exception ex)
			{
				log.warn("No se pudo copiar el sonido", ex);
				SwingUtilities.invokeLater(() -> javax.swing.JOptionPane.showMessageDialog(panel,
					"Could not save the sound file.", "TFA Assist", javax.swing.JOptionPane.WARNING_MESSAGE));
			}
		});
	}

	/** Botón "Probar celebración" del panel. */
	void testCelebration()
	{
		clientThread.invokeLater(() -> celebrate(state != null ? Math.max(1, state.personalDry) : 23, true));
	}

	/** Un compañero recibió un purple: reinicia solo el dry de equipo. */
	private void markTeamPurple(RaidRecord r, String who, String item)
	{
		if (DryLogic.onTeamPurple(state, r, item, who, today.date, System.currentTimeMillis()) != null)
		{
			saveAsync();
		}
	}

	// ------------------------------------------------------------------ cofre de la sala de recompensas

	private void resetChestTracking(RaidRecord tracked)
	{
		chestTrackedRaid = tracked;
		chestDecided = false;
		chestFirstSeenTick = -1;
		mineConsecutiveTicks = 0;
		sawMyNormalChest = false;
		noChestTicks = 0;
	}

	/**
	 * Detecta el purple por los cofres (son NPCs):
	 * - Si aparece el cofre del único (plataforma norte) hay purple en el equipo.
	 * - Si además NO hay ningún cofre normal "mío", el purple es TUYO
	 *   (quien recibe el único no tiene cofre normal; por eso no puedes abrir ninguno).
	 * - Si hay cofre único y sí tienes cofre propio, el purple es de un compañero.
	 * Se espera {@link ChestLogic#SETTLE_TICKS} ticks desde que aparece el cofre único para que
	 * los varbits y los demás cofres se estabilicen antes de decidir.
	 */
	private void scanRewardChests()
	{
		RaidRecord target = current != null ? current : lootTarget;
		if (target == null)
		{
			RaidRecord last = lastCompleted();
			if (last != null && last.endMs > 0 && System.currentTimeMillis() - last.endMs < 15 * 60_000L)
			{
				target = last;
			}
		}
		if (target != null && target != chestTrackedRaid)
		{
			resetChestTracking(target);
		}

		boolean unique = false;
		boolean mine = false;
		boolean any = false;
		StringBuilder ids = new StringBuilder();
		for (NPC npc : client.getTopLevelWorldView().npcs())
		{
			int id = chestId(npc);
			boolean u = TfaConstants.CHEST_UNIQUE.contains(id);
			boolean m = TfaConstants.CHEST_MINE.contains(id);
			boolean n = TfaConstants.CHEST_NOT_MINE.contains(id);
			if (u || m || n || "Chest".equalsIgnoreCase(npc.getName()))
			{
				if (ids.length() > 0)
				{
					ids.append(',');
				}
				ids.append(id);
			}
			unique |= u;
			mine |= m;
			any |= u || m || n;
		}
		int ownChestVarbit = client.getVarbitValue(TfaConstants.VARBIT_VAULT_OWN_CHEST);
		nearbyChests = summarizeChests(ids.toString(), mine, unique, ownChestVarbit);

		if (!any)
		{
			if (target == null && ++noChestTicks >= 5)
			{
				resetChestTracking(null);
			}
			return;
		}
		noChestTicks = 0;

		if (mine)
		{
			mineConsecutiveTicks++;
			if (mineConsecutiveTicks >= ChestLogic.SETTLE_TICKS)
			{
				sawMyNormalChest = true;
			}
		}
		else
		{
			mineConsecutiveTicks = 0;
		}

		if (chestDecided)
		{
			return;
		}
		if (unique)
		{
			if (chestFirstSeenTick < 0)
			{
				chestFirstSeenTick = client.getTickCount(); // tick en que apareció el cofre ÚNICO
			}
		}
		else
		{
			chestFirstSeenTick = -1;
		}
		int sinceUnique = chestFirstSeenTick < 0 ? -1 : client.getTickCount() - chestFirstSeenTick;
		ChestLogic.Result result = ChestLogic.decide(unique, mine || sawMyNormalChest, sinceUnique);
		switch (result)
		{
			case MINE:
				chestDecided = true;
				log.debug("Cofre único y ningún cofre propio: purple tuyo");
				markPersonalPurple(target, null); // ¡celebración ya, antes de abrir nada!
				break;
			case TEAM:
				chestDecided = true;
				if (target != null)
				{
					markTeamPurple(target, null, null);
				}
				break;
			default:
				// WAIT: se vuelve a mirar en el siguiente tick o cuando aparezca otro cofre
		}
	}

	/** Resumen corto para el overlay de debug: "yours 16735 · others 7 · unique no · own 0". */
	private static String summarizeChests(String ids, boolean mine, boolean unique, int ownChestVarbit)
	{
		if (ids.isEmpty())
		{
			return "";
		}
		String myId = "-";
		int others = 0;
		for (String s : ids.split(","))
		{
			try
			{
				int id = Integer.parseInt(s);
				if (TfaConstants.CHEST_MINE.contains(id))
				{
					myId = s;
				}
				else if (TfaConstants.CHEST_NOT_MINE.contains(id))
				{
					others++;
				}
			}
			catch (NumberFormatException ignored)
			{
			}
		}
		return "yours " + (mine ? myId : "no") + " · others " + others + " · unique " + (unique ? "yes" : "no")
			+ " · own " + ownChestVarbit;
	}

	/** Reacciona en cuanto aparece o cambia un cofre, sin esperar al siguiente tick. */
	@Subscribe
	public void onNpcSpawned(net.runelite.api.events.NpcSpawned e)
	{
		if (today != null && isTfaChest(e.getNpc()))
		{
			scanRewardChests();
		}
	}

	@Subscribe
	public void onNpcChanged(net.runelite.api.events.NpcChanged e)
	{
		if (today != null && isTfaChest(e.getNpc()))
		{
			scanRewardChests();
		}
	}

	private static boolean isTfaChest(NPC npc)
	{
		int baseId = npc.getId();
		if (baseId >= TfaConstants.CHEST_BASE_MIN && baseId <= TfaConstants.CHEST_BASE_MAX)
		{
			return true;
		}
		int id = chestId(npc);
		return TfaConstants.CHEST_UNIQUE.contains(id) || TfaConstants.CHEST_MINE.contains(id)
			|| TfaConstants.CHEST_NOT_MINE.contains(id);
	}

	/** ID real del NPC: los cofres cambian de variante (mío / no mío / oculto) según el jugador. */
	private static int chestId(NPC npc)
	{
		NPCComposition base = npc.getComposition();
		NPCComposition transformed = npc.getTransformedComposition();
		if (base != null && base.getConfigs() != null)
		{
			return transformed != null ? transformed.getId() : -1;
		}
		return transformed != null ? transformed.getId() : npc.getId();
	}

	/** Si el purple se detectó por el cofre (sin saber el objeto), completa el nombre al recibir el loot. */
	private void fillPurpleItem(String item)
	{
		for (int i = state.purples.size() - 1; i >= 0; i--)
		{
			PurpleEntry e = state.purples.get(i);
			if (e.personal)
			{
				if (e.item == null)
				{
					e.item = item;
					saveAsync();
				}
				return;
			}
		}
	}

	/** Igual para un purple de equipo detectado por el cofre: el mensaje del juego aporta quién y qué. */
	private void fillTeamPurple(String who, String item)
	{
		for (int i = state.purples.size() - 1; i >= 0; i--)
		{
			PurpleEntry e = state.purples.get(i);
			if (!e.personal)
			{
				if (e.who == null)
				{
					e.who = who;
				}
				if (e.item == null)
				{
					e.item = item;
				}
				saveAsync();
				return;
			}
		}
	}

	/** Mensaje del juego anunciando un purple (tuyo o de otro). */
	private void onPurpleMessage(String who, String item)
	{
		RaidRecord target = current != null ? current : lootTarget;
		Player me = client.getLocalPlayer();
		boolean mine = who != null && me != null && me.getName() != null
			&& Text.sanitize(who).equalsIgnoreCase(Text.sanitize(me.getName()));
		if (mine)
		{
			// El loot real lo confirma addLoot; si el mensaje llega antes, lo registramos ya y rellenamos el ítem
			markPersonalPurple(target, item);
			fillPurpleItem(item);
		}
		else
		{
			markTeamPurple(target, who, item);
			fillTeamPurple(who, item);
		}
	}

	private static String group(Matcher m, String name)
	{
		try
		{
			String g = m.group(name);
			return g == null ? null : g.trim();
		}
		catch (IllegalArgumentException ex)
		{
			return null;
		}
	}

	/**
	 * Al entrar al juego (unos segundos después, cuando ya se ve la pantalla), si no hay meta de KC
	 * para hoy, muestra un aviso corto. Una vez por día; vuelve a salir si cambia el día.
	 */
	private void maybeRemindGoal()
	{
		if (!config.goalReminder() || today == null || reminderShown)
		{
			return;
		}
		// Esperar a que pulses "CLICK HERE TO PLAY": mientras se ve la pantalla de bienvenida no se cuenta
		if (welcomeScreenOpen() || client.getLocalPlayer() == null)
		{
			inGameTicks = 0;
			return;
		}
		if (++inGameTicks < 3)
		{
			return;
		}
		reminderShown = true;
		if (today.goalKc <= 0)
		{
			reminderOverlay.show("Remember to set your daily goal!", "Open the TFA Assist panel and press + Set today's KC goal");
		}
		else
		{
			int done = countCompleted();
			reminderOverlay.show(done >= today.goalKc ? "Today's goal complete!" : "Today's goal: " + done + "/" + today.goalKc + " KC",
				done >= today.goalKc ? "Everything from now on is a bonus" : "Let's go!");
		}
	}

	/** Pantalla de bienvenida ("CLICK HERE TO PLAY", interfaz 378). */
	private boolean welcomeScreenOpen()
	{
		Widget w = client.getWidget(TfaConstants.WELCOME_SCREEN_GROUP, 0);
		return w != null && !w.isHidden();
	}

	/** Para el overlay. */
	int getGoalKc()
	{
		DaySession d = today;
		return d != null ? d.goalKc : 0;
	}

	/**
	 * Borra una raid del historial de hoy (por ejemplo, una con datos incorrectos).
	 * Si era un KC completado, se renumeran los KC del día. El dry no se toca.
	 */
	void deleteRaid(long startMs)
	{
		clientThread.invokeLater(() ->
		{
			if (today == null)
			{
				return;
			}
			today.raids.removeIf(r -> r.startMs == startMs);
			int n = 0;
			for (RaidRecord r : today.raids)
			{
				if (r.completed)
				{
					r.kcDay = ++n;
				}
			}
			if (lootTarget != null && lootTarget.startMs == startMs)
			{
				lootTarget = null;
			}
			saveAsync();
			refreshPanel();
		});
	}

	/** Meta de KC de hoy, puesta desde el panel. */
	void setGoalKc(int kc)
	{
		clientThread.invokeLater(() ->
		{
			if (today == null)
			{
				return;
			}
			today.goalKc = Math.max(0, kc);
			saveAsync();
			refreshPanel();
		});
	}

	/** Ajuste manual desde el panel (por ejemplo para cargar tu dry de antes de instalar el plugin). */
	void setDry(int personal, int team)
	{
		clientThread.invokeLater(() ->
		{
			if (state == null)
			{
				return;
			}
			state.personalDry = Math.max(0, personal);
			state.teamDry = Math.max(0, team);
			state.longestPersonalDry = Math.max(state.longestPersonalDry, state.personalDry);
			state.longestTeamDry = Math.max(state.longestTeamDry, state.teamDry);
			saveAsync();
			refreshPanel();
		});
	}

	// ------------------------------------------------------------------ récords por jefe

	/** "Challenge complete: X. Duration: T": aplica el tiempo oficial al jefe X y registra la kill. */
	private void onOfficialBossTime(String bossName, long ms)
	{
		RaidRecord r = current != null ? current : lootTarget;
		if (r == null || ms <= 0)
		{
			return;
		}
		BossRecord rec = null;
		for (int i = r.bosses.size() - 1; i >= 0; i--)
		{
			BossRecord b = r.bosses.get(i);
			if (sameBoss(b.name, bossName))
			{
				rec = b;
				break;
			}
		}
		if (rec == null)
		{
			// no se vio el combate (por ejemplo, el plugin se abrió a mitad): se añade igual
			long now = System.currentTimeMillis();
			rec = new BossRecord(bossName, now - ms);
			rec.endMs = now;
			r.bosses.add(rec);
		}
		rec.officialMs = ms;
		if (!rec.finished())
		{
			rec.endMs = rec.startMs + ms;
		}
		pendingBossKills.remove(rec);
		if (!rec.statsRecorded)
		{
			recordBossKill(rec);
		}
	}

	private static boolean sameBoss(String a, String b)
	{
		String x = BossTracker.statKey(a);
		String y = BossTracker.statKey(b);
		return !x.isEmpty() && !y.isEmpty() && (x.equals(y) || x.startsWith(y) || y.startsWith(x)
			|| x.contains(y) || y.contains(x));
	}

	/** Si el tiempo oficial no llega, se registra la kill con el tiempo propio. */
	private void flushPendingBossKills(boolean all)
	{
		if (pendingBossKills.isEmpty())
		{
			return;
		}
		int now = client.getTickCount();
		java.util.Iterator<Map.Entry<BossRecord, Integer>> it = pendingBossKills.entrySet().iterator();
		while (it.hasNext())
		{
			Map.Entry<BossRecord, Integer> e = it.next();
			if (all || now - e.getValue() >= TfaConstants.OFFICIAL_TIME_WAIT_TICKS)
			{
				it.remove();
				if (!e.getKey().statsRecorded)
				{
					recordBossKill(e.getKey());
				}
			}
		}
	}

	/** "Total completion time: T": tiempo oficial de la raid (también para el récord). */
	private void onOfficialRaidTime(long ms)
	{
		RaidRecord r = current != null ? current : lootTarget;
		if (r == null || ms <= 0)
		{
			return;
		}
		r.officialMs = ms;
		r.noTiming = false;
		if (r.completed)
		{
			if (state.bestRaidMs == 0 || ms < state.bestRaidMs)
			{
				r.pb = state.bestRaidMs > 0;
				state.bestRaidMs = ms;
			}
		}
		else
		{
			pendingRaidOfficialMs = ms; // llegó antes que el mensaje de KC
		}
		saveAsync();
	}

	private void recordBossKill(BossRecord rec)
	{
		rec.statsRecorded = true;
		long dur = rec.durationMs();
		if (dur <= 0)
		{
			return;
		}
		BossStat st = state.bossStats.computeIfAbsent(BossTracker.statKey(rec.name), k -> new BossStat());
		rec.avgBeforeMs = st.avgMs();
		rec.bestBeforeMs = st.bestMs;
		rec.pb = st.bestMs > 0 && dur < st.bestMs;
		st.totalMs += dur;
		st.kills++;
		if (st.bestMs == 0 || dur < st.bestMs)
		{
			st.bestMs = dur;
		}
		if (config.bossChat())
		{
			// Mensaje corto: "Bork 2:04" y, si es récord, " · New PB!"
			ChatMessageBuilder b = new ChatMessageBuilder()
				.append(ChatColorType.HIGHLIGHT)
				.append(rec.name)
				.append(ChatColorType.NORMAL)
				.append(" " + Format.duration(dur) + (rec.pb ? " · New PB!" : ""));
			chatMessageManager.queue(QueuedMessage.builder()
				.type(ChatMessageType.CONSOLE)
				.runeLiteFormattedMessage(b.build())
				.build());
		}
	}

	/** Inventario + equipo + runas del rune pouch combinados (id canónico -> cantidad). */
	private Map<Integer, Long> combined()
	{
		Map<Integer, Long> map = new HashMap<>();
		ItemContainer inv = client.getItemContainer(TfaConstants.INVENTORY);
		addContainer(map, inv);
		addContainer(map, client.getItemContainer(TfaConstants.EQUIPMENT));
		if (hasRunePouch(inv))
		{
			addRunePouch(map);
		}
		return map;
	}

	/** ids de ítems ya comprobados: true si es un rune pouch (normal, divine, locked...). */
	private final Map<Integer, Boolean> pouchIdCache = new HashMap<>();

	private boolean hasRunePouch(ItemContainer inv)
	{
		if (inv == null)
		{
			return false;
		}
		for (Item it : inv.getItems())
		{
			int id = it.getId();
			if (id <= 0)
			{
				continue;
			}
			Boolean pouch = pouchIdCache.get(id);
			if (pouch == null)
			{
				String name = itemManager.getItemComposition(id).getName();
				pouch = name != null && name.toLowerCase().contains("rune pouch");
				pouchIdCache.put(id, pouch);
			}
			if (pouch)
			{
				return true;
			}
		}
		return false;
	}

	/**
	 * Lee las runas del rune pouch desde los varbits (igual que el overlay oficial de RuneLite).
	 * Así el gasto de runas al usar hechizos, thralls, vengeance, etc. se cuenta como cualquier supply.
	 */
	private void addRunePouch(Map<Integer, Long> map)
	{
		EnumComposition runeEnum = client.getEnum(TfaConstants.RUNE_POUCH_ENUM);
		if (runeEnum == null)
		{
			return;
		}
		for (int i = 0; i < TfaConstants.RUNE_POUCH_TYPE_VARBITS.length; i++)
		{
			int type = client.getVarbitValue(TfaConstants.RUNE_POUCH_TYPE_VARBITS[i]);
			int amount = client.getVarbitValue(TfaConstants.RUNE_POUCH_AMOUNT_VARBITS[i]);
			if (type <= 0 || amount <= 0)
			{
				continue;
			}
			int itemId = runeEnum.getIntValue(type);
			if (itemId > 0)
			{
				map.merge(itemId, (long) amount, Long::sum);
			}
		}
	}

	private void addContainer(Map<Integer, Long> map, ItemContainer c)
	{
		if (c == null)
		{
			return;
		}
		for (Item it : c.getItems())
		{
			if (it.getId() > 0 && it.getQuantity() > 0)
			{
				map.merge(itemManager.canonicalize(it.getId()), (long) it.getQuantity(), Long::sum);
			}
		}
	}

	// ------------------------------------------------------------------ guardado

	private void saveAsync()
	{
		if (storage == null || today == null || state == null)
		{
			return;
		}
		lastSaveMs = System.currentTimeMillis();
		dirty = false;
		final SessionStorage st = storage;
		final DaySession dayCopy = copy(today, DaySession.class);
		state.inProgress = current != null ? copy(current, RaidRecord.class) : null;
		state.lastSeenMs = lastSaveMs;
		final TrackerState stateCopy = copy(state, TrackerState.class);
		executor.execute(() ->
		{
			st.saveDay(dayCopy);
			st.saveState(stateCopy);
		});
	}

	/** Guardado síncrono (al cerrar el cliente o apagar el plugin). */
	private void saveNow()
	{
		if (storage == null || today == null || state == null)
		{
			return;
		}
		state.inProgress = current;
		state.lastSeenMs = System.currentTimeMillis();
		storage.saveDay(today);
		storage.saveState(state);
		dirty = false;
	}

	private <T> T copy(T obj, Class<T> type)
	{
		return gson.fromJson(gson.toJson(obj), type);
	}

	// ------------------------------------------------------------------ panel

	/** Recalcula y empuja los datos al panel. Llamar en el client thread. */
	void refreshPanel()
	{
		if (today == null || panel == null)
		{
			return;
		}
		long now = System.currentTimeMillis();
		boolean includeDeath = config.includeDeathLoss();
		DaySession todayCopy = copy(today, DaySession.class);
		RaidRecord liveCopy = current != null ? copy(current, RaidRecord.class) : null;
		DayStats todayStats = DayStats.compute(todayCopy, liveCopy, includeDeath, now);
		lastStats = todayStats;

		final TfaSessionPanel.View view;
		if (viewDate == null || viewedDay == null)
		{
			view = new TfaSessionPanel.View(todayCopy, todayStats, liveCopy, copy(state, TrackerState.class), true,
				regionsConfigured(), includeDeath, now);
		}
		else
		{
			DaySession past = viewedDay;
			view = new TfaSessionPanel.View(past, DayStats.compute(past, null, includeDeath, now), null,
				copy(state, TrackerState.class), false, regionsConfigured(), includeDeath, now);
		}
		SwingUtilities.invokeLater(() -> panel.update(view));
	}

	void refreshDays()
	{
		if (storage == null)
		{
			return;
		}
		final SessionStorage st = storage;
		executor.execute(() ->
		{
			List<String> days = st.listDays();
			SwingUtilities.invokeLater(() -> panel.setDays(days, viewDate));
		});
	}

	/** Llamado desde el panel. null = hoy. */
	void selectViewDay(String date)
	{
		if (storage == null)
		{
			return;
		}
		final SessionStorage st = storage;
		executor.execute(() ->
		{
			DaySession d = date == null ? null : st.loadDay(date);
			clientThread.invokeLater(() ->
			{
				viewDate = (today != null && today.date.equals(date)) ? null : date;
				viewedDay = d;
				refreshPanel();
			});
		});
	}

	void resetToday()
	{
		clientThread.invokeLater(() ->
		{
			if (today == null)
			{
				return;
			}
			// Se reinician KC, neto, tiempos e historial de hoy. El dry, los purples y los récords
			// están en state.json y no se tocan. La meta de KC de hoy se conserva.
			int goal = today.goalKc;
			today = new DaySession(today.date);
			today.goalKc = goal;
			if (current != null)
			{
				current.kcDay = 0;
			}
			lootTarget = null;
			afkTracker.reset();
			saveAsync();
			refreshPanel();
		});
	}

	void exportCsv(Filepath file)
	{
		clientThread.invokeLater(() ->
		{
			if (today == null || file == null)
			{
				return;
			}
			final DaySession day = viewDate != null && viewedDay != null ? viewedDay : copy(today, DaySession.class);
			final boolean includeDeath = config.includeDeathLoss();
			executor.execute(() -> writeCsv(file, day, includeDeath));
		});
	}

	private static void writeCsv(Filepath file, DaySession day, boolean includeDeath)
	{
		try
		{
			StringBuilder sb = new StringBuilder();
			sb.append("date,kc_day,kc_total,completed,team_size,duration_s,route,loot_gp,supplies_gp,deaths,clean,death_loss_gp,profit_gp,afk_s,loot\n");
			for (RaidRecord r : day.raids)
			{
				List<String> route = new ArrayList<>();
				r.bosses.forEach(b -> route.add(b.name));
				List<String> loot = new ArrayList<>();
				r.loot.forEach(i -> loot.add(i.qty + "x " + i.name));
				sb.append(String.join(",",
					day.date,
					String.valueOf(r.kcDay),
					r.kcTotal == null ? "" : String.valueOf(r.kcTotal),
					r.completed ? "yes" : "no",
					String.valueOf(r.teamSize),
					String.valueOf(r.durationMs(r.endMs) / 1000),
					csv(String.join(" > ", route)),
					String.valueOf(r.lootValue()),
					String.valueOf(r.supplyCost),
					String.valueOf(r.deaths),
					String.valueOf(r.clean()),
					String.valueOf(r.deathLoss),
					String.valueOf(r.profit(includeDeath)),
					String.valueOf(r.afkMs / 1000),
					csv(String.join("; ", loot)))).append('\n');
			}
			file.write(sb.toString());
		}
		catch (Exception ex)
		{
			log.warn("Error exportando CSV", ex);
		}
	}

	private static String csv(String s)
	{
		return "\"" + s.replace("\"", "\"\"") + "\"";
	}

	private static BufferedImage buildIcon()
	{
		// Icono de la barra lateral a juego con el del Plugin Hub (libro fracturado sobre fondo morado)
		try
		{
			BufferedImage icon = net.runelite.client.util.ImageUtil.loadImageResource(TfaSessionTrackerPlugin.class, "nav-icon.png");
			if (icon != null)
			{
				return icon;
			}
		}
		catch (Exception ignored)
		{
			// si no carga, se dibuja el icono simple de abajo
		}
		BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setColor(new Color(0x8E44AD));
		g.fillRoundRect(0, 0, 16, 16, 5, 5);
		g.setColor(Color.WHITE);
		g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 9));
		g.drawString("TFA", 0, 12);
		g.dispose();
		return img;
	}
}
