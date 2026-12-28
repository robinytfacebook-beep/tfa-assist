package com.tfasessiontracker;

import java.io.IOException;
import java.io.InputStream;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.audio.AudioPlayer;
import net.runelite.client.util.Filepath;

/** Plays the celebration sound using RuneLite's AudioPlayer. Call off the client thread. */
@Slf4j
public final class SoundPlayer
{
	private static final String SOUND = "bye-drys.wav";

	private SoundPlayer()
	{
	}

	/** User's custom sound inside getPluginDirectory(). */
	public static Filepath customSoundFile(Filepath pluginDir)
	{
		return pluginDir == null ? null : pluginDir.joinSegment("custom-sound.wav");
	}

	/** Checks that a file is playable (WAV/AIFF/AU header). */
	public static boolean isPlayable(Filepath fp)
	{
		if (fp == null)
		{
			return false;
		}
		try (InputStream raw = fp.openInputStream())
		{
			return hasSupportedAudioHeader(raw);
		}
		catch (Exception e)
		{
			return false;
		}
	}

	private static boolean hasSupportedAudioHeader(InputStream in) throws IOException
	{
		if (in == null)
		{
			return false;
		}
		byte[] header = new byte[12];
		int readTotal = 0;
		while (readTotal < header.length)
		{
			int n = in.read(header, readTotal, header.length - readTotal);
			if (n < 0)
			{
				break;
			}
			readTotal += n;
		}
		if (readTotal >= 4
			&& header[0] == '.' && header[1] == 's' && header[2] == 'n' && header[3] == 'd')
		{
			return true;
		}
		if (readTotal < 12)
		{
			return false;
		}
		if (header[0] == 'R' && header[1] == 'I' && header[2] == 'F' && header[3] == 'F'
			&& header[8] == 'W' && header[9] == 'A' && header[10] == 'V' && header[11] == 'E')
		{
			return true;
		}
		return header[0] == 'F' && header[1] == 'O' && header[2] == 'R' && header[3] == 'M'
			&& header[8] == 'A' && header[9] == 'I' && header[10] == 'F'
			&& (header[11] == 'F' || header[11] == 'C');
	}

	/** Plays the sound chosen in configuration. */
	public static void play(AudioPlayer audioPlayer, Filepath pluginDir, int volume, TfaSessionConfig.SoundChoice choice)
	{
		if (choice == null || choice == TfaSessionConfig.SoundChoice.CUSTOM)
		{
			play(audioPlayer, pluginDir, volume, true);
			return;
		}
		playResource(audioPlayer, choice.getResource(), volume);
	}

	/**
	 * @param volume 0-100
	 * @param custom true = user's custom sound (falls back to default if missing or playback fails)
	 */
	public static void play(AudioPlayer audioPlayer, Filepath pluginDir, int volume, boolean custom)
	{
		if (audioPlayer == null || volume <= 0)
		{
			return;
		}
		Filepath f = customSoundFile(pluginDir);
		if (custom && f != null && f.isFile())
		{
			try
			{
				audioPlayer.play(f, volumeToGainDb(volume));
				return;
			}
			catch (Exception e)
			{
				log.warn("Could not play custom sound, falling back to default", e);
			}
		}
		play(audioPlayer, volume);
	}

	/** @param volume 0-100 */
	public static void play(AudioPlayer audioPlayer, int volume)
	{
		playResource(audioPlayer, TfaSessionConfig.SoundChoice.DEFAULT.getResource(), volume);
	}

	private static void playResource(AudioPlayer audioPlayer, String name, int volume)
	{
		if (audioPlayer == null || volume <= 0)
		{
			return;
		}
		String res = name != null ? name : SOUND;
		try
		{
			audioPlayer.play(SoundPlayer.class, res, volumeToGainDb(volume));
		}
		catch (Exception e)
		{
			log.warn("Could not play sound {}", res, e);
		}
	}

	private static float volumeToGainDb(int volume)
	{
		int clamped = Math.max(1, Math.min(100, volume));
		return (float) (20.0 * Math.log10(clamped / 100.0));
	}
}
