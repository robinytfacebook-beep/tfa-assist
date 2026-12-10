package com.tfasessiontracker;

import java.util.regex.Matcher;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class TfaCompletionLogicTest
{
	@Test
	public void kcPatternMatchesStandardAndNbspFormats()
	{
		String[] samples = {
			"Your completed Fractured Archive count is: 52.",
			"Your completed The Fractured Archive count is: 1,234.",
			"Your completed Fractured Archive count is:\u00A07.",
			"The Fractured Archive: Total completion time: 21:16.20. Your completed Fractured Archive count is: 52."
		};
		String[] expectedCounts = {"52", "1,234", "7", "52"};
		for (int i = 0; i < samples.length; i++)
		{
			String normalized = TfaConstants.normalizeSpaces(samples[i]);
			Matcher m = TfaConstants.KC_PATTERN.matcher(normalized);
			assertTrue("Should match: " + samples[i], m.find());
			assertTrue(m.group(1).toLowerCase().contains(TfaConstants.RAID_KEY));
			assertEquals(expectedCounts[i], m.group(2));
		}
	}

	@Test
	public void finalBossDeathIgnoresEarlyPhasesAndPet()
	{
		BossTracker tracker = new BossTracker(null);
		assertTrue(TfaConstants.isNonFinalOcellus(16674)); // P1
		assertTrue(TfaConstants.isNonFinalOcellus(16675)); // P2
		assertTrue(TfaConstants.isNonFinalOcellus(16671)); // Intro
		assertTrue(TfaConstants.isNonFinalOcellus(16631)); // Pet

		assertFalse(TfaConstants.isFinalBossDeath(16674, tracker.isFinalBoss("Ocellus")));
		assertFalse(TfaConstants.isFinalBossDeath(16675, tracker.isFinalBoss("Ocellus")));
		assertFalse(TfaConstants.isFinalBossDeath(16671, tracker.isFinalBoss("Ocellus")));
		assertFalse(TfaConstants.isFinalBossDeath(16631, tracker.isFinalBoss("Ocellus")));

		assertFalse(TfaConstants.isNonFinalOcellus(16677)); // P3
		assertTrue(TfaConstants.isFinalBossDeath(16677, tracker.isFinalBoss("Ocellus")));
	}

	@Test
	public void vaultChestVarbitsIdentifiedAccurately()
	{
		assertTrue(TfaConstants.isVaultChestVarbit(16397));
		assertTrue(TfaConstants.isVaultChestVarbit(16404));
		assertTrue(TfaConstants.isVaultChestVarbit(16433));
		assertFalse(TfaConstants.isVaultChestVarbit(16396));
		assertFalse(TfaConstants.isVaultChestVarbit(16432));
	}

	@Test
	public void kcPopupMessageSaysKeepItUpGamerBeforeAndAfterGoal()
	{
		assertEquals("Keep it up, gamer!", KcProgressOverlay.messageFor(1, 0));
		assertEquals("Keep it up, gamer!", KcProgressOverlay.messageFor(4, 10));
		assertEquals("Goal complete! GG, gamer!", KcProgressOverlay.messageFor(10, 10));
		assertEquals("Keep it up, gamer!", KcProgressOverlay.messageFor(11, 10));
	}
}
