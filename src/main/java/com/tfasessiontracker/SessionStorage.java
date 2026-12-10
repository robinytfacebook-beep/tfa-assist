package com.tfasessiontracker;

import com.google.gson.Gson;
import com.tfasessiontracker.model.DaySession;
import com.tfasessiontracker.model.RaidRecord;
import com.tfasessiontracker.model.TrackerState;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.RuneLite;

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
	private final File dir;

	public SessionStorage(Gson baseGson, String accountKey)
	{
		this.gson = baseGson.newBuilder().setPrettyPrinting().create();
		this.dir = new File(new File(RuneLite.RUNELITE_DIR, "tfa-session-tracker"), accountKey);
		if (!dir.exists() && !dir.mkdirs())
		{
			log.warn("No se pudo crear {}", dir);
		}
	}

	public File getDir()
	{
		return dir;
	}

	public synchronized DaySession loadDay(String date)
	{
		DaySession d = read(new File(dir, "day-" + date + ".json"), DaySession.class);
		if (d == null)
		{
			d = new DaySession(date);
		}
		sanitize(d);
		return d;
	}

	public synchronized void saveDay(DaySession day)
	{
		write(new File(dir, "day-" + day.date + ".json"), day);
	}

	public synchronized TrackerState loadState()
	{
		TrackerState s = read(new File(dir, "state.json"), TrackerState.class);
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
		write(new File(dir, "state.json"), state);
	}

	/** Fechas guardadas, más reciente primero. */
	public List<String> listDays()
	{
		List<String> out = new ArrayList<>();
		File[] files = dir.listFiles((d, n) -> n.startsWith("day-") && n.endsWith(".json"));
		if (files != null)
		{
			for (File f : files)
			{
				String n = f.getName();
				out.add(n.substring(4, n.length() - 5));
			}
		}
		out.sort(Collections.reverseOrder());
		return out;
	}

	private <T> T read(File f, Class<T> type)
	{
		if (!f.exists())
		{
			return null;
		}
		try (Reader r = new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))
		{
			return gson.fromJson(r, type);
		}
		catch (Exception e)
		{
			log.warn("No se pudo leer {}", f, e);
			return null;
		}
	}

	private void write(File f, Object data)
	{
		File tmp = new File(f.getPath() + ".tmp");
		try (Writer w = new OutputStreamWriter(new FileOutputStream(tmp), StandardCharsets.UTF_8))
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
			Files.move(tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		}
		catch (AtomicMoveNotSupportedException e)
		{
			try
			{
				Files.move(tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING);
			}
			catch (IOException ex)
			{
				log.warn("No se pudo mover {}", tmp, ex);
			}
		}
		catch (IOException e)
		{
			log.warn("No se pudo mover {}", tmp, e);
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
