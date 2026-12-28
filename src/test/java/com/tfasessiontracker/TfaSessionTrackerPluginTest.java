package com.tfasessiontracker;

import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;

/**
 * Development launcher: opens RuneLite with the plugin already loaded.
 * Run with ./gradlew run or from the IDE (main).
 */
public class TfaSessionTrackerPluginTest
{
	public static void main(String[] args) throws Exception
	{
		ExternalPluginManager.loadBuiltin(TfaSessionTrackerPlugin.class);
		RuneLite.main(args);
	}
}
