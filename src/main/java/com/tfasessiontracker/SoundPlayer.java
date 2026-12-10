package com.tfasessiontracker;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.RuneLite;
import net.runelite.client.audio.AudioPlayer;
import net.runelite.client.util.Filepath;

/** Reproduce el sonido de celebración mediante AudioPlayer de RuneLite. Llamar fuera del client thread. */
@Slf4j
public final class SoundPlayer
{
	private static final String SOUND = "bye-drys.wav";

	private SoundPlayer()
	{
	}

	/** Sonido propio del usuario, copiado por el plugin a ~/.runelite/tfa-session-tracker/ */
	public static File customSoundFile()
	{
		return new File(new File(RuneLite.RUNELITE_DIR, "tfa-session-tracker"), "custom-sound.wav");
	}

	/** Comprueba que un archivo se puede reproducir (WAV/AIFF/AU que Java entienda). */
	public static boolean isPlayable(Filepath fp)
	{
		if (fp == null)
		{
			return false;
		}
		try (InputStream raw = fp.openInputStream();
			AudioInputStream in = AudioSystem.getAudioInputStream(new BufferedInputStream(raw)))
		{
			return in.getFormat() != null;
		}
		catch (Exception e)
		{
			return false;
		}
	}

	/** Comprueba que un archivo local se puede reproducir. */
	public static boolean isPlayable(File f)
	{
		if (f == null)
		{
			return false;
		}
		try (InputStream raw = new FileInputStream(f);
			AudioInputStream in = AudioSystem.getAudioInputStream(new BufferedInputStream(raw)))
		{
			return in.getFormat() != null;
		}
		catch (Exception e)
		{
			return false;
		}
	}

	/** Reproduce el sonido elegido en la configuración. */
	public static void play(AudioPlayer audioPlayer, int volume, TfaSessionConfig.SoundChoice choice)
	{
		if (choice == null || choice == TfaSessionConfig.SoundChoice.CUSTOM)
		{
			play(audioPlayer, volume, true);
			return;
		}
		playResource(audioPlayer, choice.getResource(), volume);
	}

	/**
	 * @param volume 0-100
	 * @param custom true = sonido propio del usuario (si no existe o falla, se usa el predeterminado)
	 */
	public static void play(AudioPlayer audioPlayer, int volume, boolean custom)
	{
		if (audioPlayer == null || volume <= 0)
		{
			return;
		}
		File f = customSoundFile();
		if (custom && f.isFile())
		{
			try
			{
				audioPlayer.play(f, volumeToGainDb(volume));
				return;
			}
			catch (Exception e)
			{
				log.warn("No se pudo reproducir el sonido propio, se usa el predeterminado", e);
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
			log.warn("No se pudo reproducir el sonido {}", res, e);
		}
	}

	private static float volumeToGainDb(int volume)
	{
		int clamped = Math.max(1, Math.min(100, volume));
		return (float) (20.0 * Math.log10(clamped / 100.0));
	}
}
