package com.tfasessiontracker;

/**
 * Decide de quién es el purple mirando los cofres de la sala de recompensas (son NPCs):
 * - Cofre único (plataforma norte) + NINGÚN cofre normal tuyo  -> purple TUYO
 *   (quien recibe el único no tiene cofre normal; por eso no puedes abrir ninguno)
 * - Cofre único + tu cofre normal                               -> purple de un compañero
 * - Sin cofre único                                              -> se sigue esperando
 *
 * Tanto MINE como TEAM esperan {@link #SETTLE_TICKS} desde que aparece el cofre único:
 * así se evitan falsos positivos (cofres normales que cargan 1 tick más tarde) y falsos negativos
 * (varbit de cofre propio anterior que tarda 1 tick en limpiarse), celebrando ~1.2s tras aparecer
 * el cofre único, antes de abrirlo.
 * Sin dependencias de RuneLite para poder probarlo.
 */
public final class ChestLogic
{
	/** Ticks a esperar desde que aparece el cofre único, para que carguen y se estabilicen todos los cofres. */
	public static final int SETTLE_TICKS = 2;

	public enum Result
	{
		/** Aún no se puede decidir (o no hay purple todavía). */
		WAIT,
		MINE,
		TEAM
	}

	private ChestLogic()
	{
	}

	/**
	 * @param unique             se ve el cofre único
	 * @param mine               se ve tu cofre normal (cerrado o abierto)
	 * @param ticksSinceUnique   ticks desde que apareció el cofre único (-1 si no se ha visto)
	 */
	public static Result decide(boolean unique, boolean mine, int ticksSinceUnique)
	{
		if (!unique || ticksSinceUnique < SETTLE_TICKS)
		{
			return Result.WAIT;
		}
		return mine ? Result.TEAM : Result.MINE;
	}
}
