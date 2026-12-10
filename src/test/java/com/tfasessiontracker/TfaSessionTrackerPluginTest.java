package com.tfasessiontracker;

import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;

/**
 * Lanzador de desarrollo: abre RuneLite con el plugin ya cargado.
 * Ejecutar con ./gradlew run o desde el IDE (main).
 */
public class TfaSessionTrackerPluginTest
{
	public static void main(String[] args) throws Exception
	{
		ExternalPluginManager.loadBuiltin(TfaSessionTrackerPlugin.class);
		RuneLite.main(args);
	}
}
