package com.tfasessiontracker;

import com.google.gson.Gson;
import com.tfasessiontracker.model.DaySession;
import com.tfasessiontracker.model.RaidRecord;
import com.tfasessiontracker.model.TrackerState;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.stream.Stream;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.util.Filepath;

/**
 * Guarda los datos en .runelite/tfa-session-tracker/<cuenta>/
 *   day-yyyy-MM-dd.json  -> un archivo por día
 *   state.json           -> dry streak y raid en curso
 * La escritura es atómica (archivo temporal + move) para no corromper datos si se cierra el cliente.
 */
@Slf4j
public class SessionStorage
{
	private final Gson gson;
	private final Filepath dir;

	public SessionStorage(Gson baseGson, Filepath pluginDir, String accountKey)
	{
		this.gson = baseGson.newBuilder().setPrettyPrinting().create();
		if (pluginDir != null)
		{
			this.dir = pluginDir.joinSegment(accountKey);
			try
			{
				this.dir.createDirectories();
			}
			catch (IOException e)
			{
				log.warn("No se pudo crear {}", dir, e);
			}
		}
		else
		{
			this.dir = null;
		}
	}

	public Filepath getDir()
	{
		return dir;
	}

	public synchronized DaySession loadDay(String date)
	{
		DaySession d = dir == null ? null : read(dir.joinSegment("day-" + date + ".json"), DaySession.class);
		if (d == null)
		{
			d = new DaySession(date);
		}
		sanitize(d);
		return d;
	}

	public synchronized void saveDay(DaySession day)
	{
		if (dir != null)
		{
			write(dir.joinSegment("day-" + day.date + ".json"), day);
		}
	}

	public synchronized TrackerState loadState()
	{
		TrackerState s = dir == null ? null : read(dir.joinSegment("state.json"), TrackerState.class);
		if (s == null)
		{
			return new TrackerState();
		}
		if (s.inProgress != null && s.inProgress.supplies != null)
		{
			recomputeSupplyCost(s.inProgress);
		}
		return s;
	}

	public synchronized void saveState(TrackerState state)
	{
		if (dir != null)
		{
			write(dir.joinSegment("state.json"), state);
		}
	}

	/** Fechas guardadas, más reciente primero. */
	public List<String> listDays()
	{
		List<String> out = new ArrayList<>();
		if (dir == null || !dir.isDirectory())
		{
			return out;
		}
		try (Stream<Filepath> files = dir.walk(1))
		{
			files.forEach(f ->
			{
				if (!f.isFile())
				{
					return;
				}
				String n = f.getFileName();
				if (n != null && n.startsWith("day-") && n.endsWith(".json"))
				{
					out.add(n.substring(4, n.length() - 5));
				}
			});
		}
		catch (IOException e)
		{
			log.warn("No se pudo listar {}", dir, e);
		}
		out.sort(Collections.reverseOrder());
		return out;
	}

	private <T> T read(Filepath f, Class<T> type)
	{
		if (f == null || !f.exists())
		{
			return null;
		}
		try (Reader r = f.openBufferedReader())
		{
			return gson.fromJson(r, type);
		}
		catch (Exception e)
		{
			log.warn("No se pudo leer {}", f, e);
			return null;
		}
	}

	private void write(Filepath f, Object data)
	{
		if (dir == null || f == null)
		{
			return;
		}
		Filepath tmp = dir.joinSegment(f.getFileName() + ".tmp");
		try (Writer w = tmp.openBufferedWriter())
		{
			gson.toJson(data, w);
		}
		catch (IOException e)
		{
			log.warn("No se pudo escribir {}", tmp, e);
			return;
		}
		try
		{
			tmp.moveTo(f, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		}
		catch (IOException e)
		{
			try
			{
				tmp.moveTo(f, StandardCopyOption.REPLACE_EXISTING);
			}
			catch (IOException ex)
			{
				log.warn("No se pudo mover {}", tmp, ex);
			}
		}
	}

	/**
	 * Recalcula el gasto contando solo supplies de verdad. Corrige datos de versiones anteriores
	 * que restaban coins u objetos varios (categoría Otros) como si fueran gasto.
	 */
	static void recomputeSupplyCost(RaidRecord r)
	{
		fixDeathLoss(r);
		long cost = 0;
		java.util.Iterator<java.util.Map.Entry<String, com.tfasessiontracker.model.SupplyEntry>> it = r.supplies.entrySet().iterator();
		while (it.hasNext())
		{
			com.tfasessiontracker.model.SupplyEntry e = it.next().getValue();
			if (e.category == null || e.category == com.tfasessiontracker.model.SupplyCategory.OTHER)
			{
				it.remove();
				continue;
			}
			cost += e.cost;
		}
		r.supplyCost = cost;
	}

	/**
	 * Versiones anteriores sumaban como "pérdida por muerte" el valor de lo que iba a la retrieval
	 * (podía dar millones). Ahora morir es gratis y solo un wipe cuesta la tarifa fija.
	 */
	static void fixDeathLoss(RaidRecord r)
	{
		if (r.wiped)
		{
			// un wipe cuesta solo la tarifa fija (corrige versiones que sumaban coins u objetos)
			if (r.deathLoss > TfaConstants.DEFAULT_WIPE_FEE)
			{
				r.deathLoss = TfaConstants.DEFAULT_WIPE_FEE;
			}
			return;
		}
		if (r.deathLoss > 0)
		{
			if (r.abandoned && r.deaths > 0)
			{
				r.wiped = true; // murió y la raid terminó sin completarse: fue un wipe
				r.deathLoss = TfaConstants.DEFAULT_WIPE_FEE;
			}
			else
			{
				r.deathLoss = 0; // murió pero la raid siguió: gratis
			}
		}
	}

	/** Gson puede dejar colecciones en null si el JSON está incompleto. */
	private static void sanitize(DaySession d)
	{
		if (d.raids == null)
		{
			d.raids = new ArrayList<>();
		}
		for (RaidRecord r : d.raids)
		{
			if (r.bosses == null)
			{
				r.bosses = new ArrayList<>();
			}
			if (r.loot == null)
			{
				r.loot = new ArrayList<>();
			}
			if (r.supplies == null)
			{
				r.supplies = new LinkedHashMap<>();
			}
			recomputeSupplyCost(r);
		}
	}
}
