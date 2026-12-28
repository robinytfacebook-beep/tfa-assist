package com.tfasessiontracker;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class ChestLogicTest
{
	@Test
	public void sinCofreUnicoSigueEsperando()
	{
		// even if many ticks pass with only normal chests, "no purple" is never finalized
		assertEquals(ChestLogic.Result.WAIT, ChestLogic.decide(false, false, -1));
		assertEquals(ChestLogic.Result.WAIT, ChestLogic.decide(false, true, -1));
	}

	@Test
	public void unicoQueApareceTardeSinCofrePropioEsTuyo()
	{
		// the unique appears later: wait 2 ticks after it appears and then it is yours
		assertEquals(ChestLogic.Result.WAIT, ChestLogic.decide(true, false, 0));
		assertEquals(ChestLogic.Result.WAIT, ChestLogic.decide(true, false, 1));
		assertEquals(ChestLogic.Result.MINE, ChestLogic.decide(true, false, 2));
	}

	@Test
	public void unicoConTuCofreEsDeUnCompanero()
	{
		assertEquals(ChestLogic.Result.WAIT, ChestLogic.decide(true, true, 0));
		assertEquals(ChestLogic.Result.WAIT, ChestLogic.decide(true, true, 1));
		assertEquals(ChestLogic.Result.TEAM, ChestLogic.decide(true, true, 2));
	}

	@Test
	public void tuCofreCargaJustoDespuesDelUnico()
	{
		// tick 0: unique without your chest (wait); tick 1: your chest loads (wait to stabilize); tick 2: teammate, no celebration
		assertEquals(ChestLogic.Result.WAIT, ChestLogic.decide(true, false, 0));
		assertEquals(ChestLogic.Result.WAIT, ChestLogic.decide(true, true, 1));
		assertEquals(ChestLogic.Result.TEAM, ChestLogic.decide(true, true, 2));
	}

	@Test
	public void varbitViejoDeMiCofreSeLimpiaAntesDeDecidirEsTuyo()
	{
		// tick 0: unique appears with stale varbit for own chest; ticks 1-2: it clears -> yours
		assertEquals(ChestLogic.Result.WAIT, ChestLogic.decide(true, true, 0));
		assertEquals(ChestLogic.Result.WAIT, ChestLogic.decide(true, false, 1));
		assertEquals(ChestLogic.Result.MINE, ChestLogic.decide(true, false, 2));
	}
}
