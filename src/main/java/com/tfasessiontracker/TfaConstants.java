package com.tfasessiontracker;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * IDs y textos de The Fractured Archive.
 *
 * TFA salió el 20/10/2026: los IDs de región aún NO están verificados.
 * Rellénalos aquí o (más fácil) desde la configuración del plugin sin recompilar.
 * Ver README -> "Verificación en el juego".
 */
public final class TfaConstants
{
	private TfaConstants()
	{
	}

	/**
	 * Regiones conocidas de la raid (verificadas en el juego). No hace falta listarlas todas:
	 * al pasar del lobby a la instancia de la raid, el plugin sabe que estás dentro
	 * hasta que sales de la instancia.
	 */
	public static final Set<Integer> RAID_REGIONS = Collections.unmodifiableSet(new HashSet<>(java.util.Arrays.asList(16471)));

	/** Lobby de TFA en el Chasm of Tears (verificado en el juego). */
	public static final Set<Integer> LOBBY_REGIONS = Collections.unmodifiableSet(new HashSet<>(java.util.Arrays.asList(16470)));

	/** Jefes de TFA (wiki). Se usan si el usuario no cambia la lista en la configuración. */
	public static final String DEFAULT_BOSSES =
		"Archive Guardian, Ezekiel, Bork, Moia, Dreadnoth, Jelly, The Dagon'hai, Dagon'hai, Xarth, Ocellus";
	public static final String DEFAULT_FINAL_BOSS = "Ocellus";

	/** Purples del cofre único (no editables). Pets y objetos del collection log no cuentan. */
	public static final String UNIQUES =
		"Rondache, Zorya's tome, Ascension crossbow, Obligator, Fragment of, Archivist's folio";

	/** Texto con el que se identifica la raid en mensajes y en LootReceived. */
	public static final String RAID_KEY = "fractured archive";

	/**
	 * Mensaje de KC, mismo formato que el resto de raids:
	 * "Your completed Fractured Archive count is: 123." o "Your completed The Fractured Archive count is: 123."
	 */
	public static final Pattern KC_PATTERN =
		Pattern.compile("Your\\s+completed\\s+(.+?)\\s+count\\s+is:?\\s*([\\d,]+)", Pattern.CASE_INSENSITIVE);

	/** Fase final de combate de Ocellus (P3: TFA_OCELLUS_P3). */
	public static final int OCELLUS_FINAL_NPC_ID = 16677;
	/** IDs de Ocellus que NO corresponden a la muerte final de la raid (pet, intro, P1, P2, hitbox de espada). */
	public static final Set<Integer> OCELLUS_NON_FINAL_IDS = Collections.unmodifiableSet(new HashSet<>(
		java.util.Arrays.asList(16631, 16632, 16671, 16672, 16673, 16674, 16675, 16676)));

	/** Ticks tras la muerte de Ocellus P3 esperando el mensaje oficial de KC antes del respaldo. */
	public static final int FINAL_BOSS_FALLBACK_TICKS = 8;
	/** Ticks fuera de la zona de raid antes de cerrar una raid ya completada (evita cortes por 1 tick de carga). */
	public static final int COMPLETED_EXIT_TICKS = 3;

	public static boolean isNonFinalOcellus(int npcId)
	{
		return OCELLUS_NON_FINAL_IDS.contains(npcId);
	}

	public static boolean isFinalBossDeath(int npcId, boolean isFinalBossName)
	{
		if (!isFinalBossName || OCELLUS_NON_FINAL_IDS.contains(npcId))
		{
			return false;
		}
		return npcId == OCELLUS_FINAL_NPC_ID || npcId < 0;
	}

	public static String normalizeSpaces(String s)
	{
		return s == null ? "" : s.replace('\u00A0', ' ').trim();
	}

	public static final String DEATH_MESSAGE = "Oh dear, you are dead!";

	/** Purple de cualquier jugador (verificado): "Eztopa found something special: Ascension crossbows" */
	public static final Pattern PURPLE_PATTERN =
		Pattern.compile("^(?<who>.+?) found something special: (?<item>.+?)\\.?$", Pattern.CASE_INSENSITIVE);

	/** Salida de la raid (verificado): "You leave the Fractured Archive." */
	public static final String LEAVE_MESSAGE = "You leave the Fractured Archive";

	/** Tiempo oficial de cada jefe (verificado): "Challenge complete: Ocellus. Duration: 8:50.40. Total: ..." */
	public static final Pattern CHALLENGE_PATTERN =
		Pattern.compile("Challenge complete: (.+?)\\. Duration: ([\\d:.]+)", Pattern.CASE_INSENSITIVE);

	/** Tiempo oficial de la raid (verificado): "The Fractured Archive: Total completion time: 21:16.20. ..." */
	public static final Pattern TOTAL_TIME_PATTERN =
		Pattern.compile("Fractured Archive: Total completion time: ([\\d:.]+)", Pattern.CASE_INSENSITIVE);

	/** Si tras la muerte de un jefe no llega su "Challenge complete" en estos ticks, se usa el tiempo propio. */
	public static final int OFFICIAL_TIME_WAIT_TICKS = 4;

	// IDs de contenedores (estables desde hace años)
	public static final int INVENTORY = 93;
	public static final int EQUIPMENT = 94;
	public static final int BANK = 95;

	// ---------------- Sala de recompensas ----------------
	// Los cofres de TFA son NPCs (wiki: "Chest (The Fractured Archive)"). TODO verificar en el juego
	// con "Mostrar región (debug)", que lista los IDs de los cofres que tienes cerca.

	/** Tu cofre normal: cerrado (16733) y abierto/rift (16735). */
	public static final Set<Integer> CHEST_MINE = Collections.unmodifiableSet(new HashSet<>(java.util.Arrays.asList(16733, 16735)));
	/** Cofres normales de los compañeros: cerrado (16732) y abierto/rift (16734). */
	public static final Set<Integer> CHEST_NOT_MINE = Collections.unmodifiableSet(new HashSet<>(java.util.Arrays.asList(16732, 16734)));
	/** Cofre del único en la plataforma norte: cerrado (16730) y abierto (16731). */
	public static final Set<Integer> CHEST_UNIQUE = Collections.unmodifiableSet(new HashSet<>(java.util.Arrays.asList(16730, 16731)));
	/** IDs base de los multi-NPC de cofres en la bóveda (slots 1..8 cerrado/abierto). */
	public static final int CHEST_BASE_MIN = 16736;
	public static final int CHEST_BASE_MAX = 16751;
	/** Varbits que controlan el estado de los cofres de recompensa y cuál es el tuyo. */
	public static final int VARBIT_VAULT_CHEST_STATE_MIN = 16397;
	public static final int VARBIT_VAULT_CHEST_STATE_MAX = 16404;
	public static final int VARBIT_VAULT_OWN_CHEST = 16433;
	/** Tras una celebración, no se repite durante este tiempo (mismo purple detectado por varias vías). */
	public static final long CELEBRATION_COOLDOWN_MS = 5 * 60_000L;

	public static boolean isVaultChestVarbit(int varbitId)
	{
		return (varbitId >= VARBIT_VAULT_CHEST_STATE_MIN && varbitId <= VARBIT_VAULT_CHEST_STATE_MAX)
			|| varbitId == VARBIT_VAULT_OWN_CHEST;
	}

	// ---------------- Rune pouch ----------------
	// Mismos varbits que usa el RunepouchOverlay oficial de RuneLite.
	// Slot 4 solo existe en el Divine rune pouch.

	/** Tipo de runa en cada slot (índice que se traduce a item id con el enum RUNEPOUCH_RUNE). */
	public static final int[] RUNE_POUCH_TYPE_VARBITS = {29, 1622, 1623, 14285};
	/** Cantidad de runas en cada slot. */
	public static final int[] RUNE_POUCH_AMOUNT_VARBITS = {1624, 1625, 1626, 14286};
	/** Enum del juego: índice de runa -> item id. */
	public static final int RUNE_POUCH_ENUM = 982;

	/** Interfaz de la pantalla de bienvenida ("CLICK HERE TO PLAY"). */
	public static final int WELCOME_SCREEN_GROUP = 378;

	/** Los contadores de idle del cliente van en ticks de cliente (20 ms). */
	public static final int CLIENT_TICK_MS = 20;

	/** Ticks de juego fuera de la raid antes de darla por abandonada (~30 s). */
	public static final int ABANDON_TICKS = 50;

	/** Si el cliente se cerró en plena raid, se retoma si vuelves antes de esto. */
	public static final long RESUME_WINDOW_MS = 10 * 60 * 1000L;

	/** Tras morir, si en este tiempo salen coins del inventario, es el pago por la muerte. */
	public static final long DEATH_PAYMENT_WINDOW_MS = 10 * 60_000L;
	public static final int COINS = 995;

	/** Tarifa de wipe por defecto (para corregir datos guardados por versiones anteriores). */
	public static final long DEFAULT_WIPE_FEE = 500_000L;

	/** Si la raid termina sin completarse hasta 3 min después de tu muerte, es un wipe (murió todo el equipo). */
	public static final long WIPE_WINDOW_MS = 3 * 60_000L;

	/** Ticks tras morir en los que lo que desaparece del inventario no cuenta como gasto (va a la retrieval). */
	public static final int DEATH_WINDOW_TICKS = 20;

	// ---------------- Party board (TFA_PARTYDETAILS = 976) ----------------
	public static final int WIDGET_TFA_PARTY_GROUP = 976;
	public static final int WIDGET_TFA_MEMBERS_PANEL = 63963155;             // 976:19
	public static final int WIDGET_TFA_MEMBERS_LIST_CONTAINER = 63963170;    // 976:34
	public static final int WIDGET_TFA_MEMBERS_LIST = 63963171;              // 976:35
	public static final int WIDGET_TFA_APPLICANTS_PANEL = 63963172;          // 976:36
	public static final int WIDGET_TFA_APPLICANTS_LIST_CONTAINER = 63963187; // 976:51
	public static final int WIDGET_TFA_APPLICANTS_LIST = 63963188;           // 976:52

	public static final Pattern APPLIED_PATTERN =
		Pattern.compile("^(.+?)\\s+has\\s+applied\\s+to\\s+join\\s+your\\s+party\\.?$", Pattern.CASE_INSENSITIVE);
	public static final Pattern JOINED_PARTY_PATTERN =
		Pattern.compile("^(.+?)\\s+has\\s+joined\\s+your\\s+party\\.?$", Pattern.CASE_INSENSITIVE);
}
