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
 * Stores data in .runelite/tfa-session-tracker/<account>/
 *   day-yyyy-MM-dd.json  -> one file per day
 *   state.json           -> dry streak and in-progress raid
 * Writes are atomic (temp file + move) to avoid corrupting data if the client closes.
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
				log.warn("Could not create {}", dir, e);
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

	/** Saved dates, most recent first. */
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
			log.warn("Could not list {}", dir, e);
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
			log.warn("Could not read {}", f, e);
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
			log.warn("Could not write {}", tmp, e);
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
				log.warn("Could not move {}", tmp, ex);
			}
		}
	}

	/**
	 * Recalculates spending counting only actual supplies. Fixes data from older versions
	 * that subtracted coins or miscellaneous items (Other category) as if they were expenses.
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
	 * Older versions added the value of items sent to retrieval as "death loss"
	 * (which could be millions). Now dying is free and only a wipe costs the flat fee.
	 */
	static void fixDeathLoss(RaidRecord r)
	{
		if (r.wiped)
		{
			// A wipe costs only the flat fee (fixes versions that added coins or items)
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
				r.wiped = true; // Died and the raid ended without completion: it was a wipe
				r.deathLoss = TfaConstants.DEFAULT_WIPE_FEE;
			}
			else
			{
				r.deathLoss = 0; // Died but the raid continued: free
			}
		}
	}

	/** Gson may leave collections null if the JSON is incomplete. */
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
