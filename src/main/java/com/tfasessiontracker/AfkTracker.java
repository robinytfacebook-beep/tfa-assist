package com.tfasessiontracker;

/**
 * Clasifica cada tick como activo, AFK o pausa según el tiempo sin input (ratón/teclado):
 * - Menos que el umbral AFK                    -> activo
 * - Entre el umbral AFK y el umbral de pausa   -> AFK (tiempo perdido)
 * - Más que el umbral de pausa                 -> pausa (te fuiste del PC; no es tiempo perdido)
 *
 * Al cruzar cada umbral, el tramo inactivo anterior se reclasifica entero, para que
 * todo el periodo sin input cuente en un solo sitio (sin trocitos de "activo" o "AFK" sueltos).
 */
public class AfkTracker
{
	public static final class Result
	{
		/** Pueden ser negativos cuando se reclasifica tiempo ya contado. */
		public final long activeMs;
		public final long afkMs;
		public final long breakMs;

		Result(long activeMs, long afkMs, long breakMs)
		{
			this.activeMs = activeMs;
			this.afkMs = afkMs;
			this.breakMs = breakMs;
		}
	}

	private enum State
	{
		ACTIVE, AFK, BREAK
	}

	private State state = State.ACTIVE;
	/** AFK acumulado en el tramo inactivo actual (para pasarlo a pausa si se alarga). */
	private long stretchAfkMs;

	public Result tick(long idleMs, long elapsedMs, long afkThresholdMs, long breakThresholdMs)
	{
		State next = idleMs >= breakThresholdMs ? State.BREAK
			: idleMs >= afkThresholdMs ? State.AFK
			: State.ACTIVE;
		Result r;
		switch (next)
		{
			case BREAK:
				if (state == State.ACTIVE)
				{
					// salto directo (raro): el tiempo de espera contado como activo pasa a pausa
					long retro = Math.max(0, breakThresholdMs - elapsedMs);
					r = new Result(-retro, 0, retro + elapsedMs);
				}
				else if (state == State.AFK)
				{
					// el AFK de este tramo se reclasifica entero como pausa
					r = new Result(0, -stretchAfkMs, stretchAfkMs + elapsedMs);
				}
				else
				{
					r = new Result(0, 0, elapsedMs);
				}
				stretchAfkMs = 0;
				break;
			case AFK:
				if (state == State.ACTIVE)
				{
					long retro = Math.max(0, afkThresholdMs - elapsedMs);
					r = new Result(-retro, retro + elapsedMs, 0);
					stretchAfkMs = retro + elapsedMs;
				}
				else
				{
					// desde AFK (o volviendo de pausa sin input, caso raro) sigue sumando AFK
					r = new Result(0, elapsedMs, 0);
					stretchAfkMs += elapsedMs;
				}
				break;
			default:
				r = new Result(elapsedMs, 0, 0);
				stretchAfkMs = 0;
		}
		state = next;
		return r;
	}

	public boolean isAfk()
	{
		return state == State.AFK;
	}

	public void reset()
	{
		state = State.ACTIVE;
		stretchAfkMs = 0;
	}
}
