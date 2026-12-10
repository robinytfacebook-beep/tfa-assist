package com.tfasessiontracker;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class ChestLogicTest
{
	@Test
	public void sinCofreUnicoSigueEsperando()
	{
		// aunque pasen muchos ticks con solo cofres normales, nunca se da "sin purple" por definitivo
		assertEquals(ChestLogic.Result.WAIT, ChestLogic.decide(false, false, -1));
		assertEquals(ChestLogic.Result.WAIT, ChestLogic.decide(false, true, -1));
	}

	@Test
	public void unicoQueApareceTardeSinCofrePropioEsTuyo()
	{
		// el único aparece después: se espera 2 ticks desde que aparece y entonces es tuyo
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
		// tick 0: único sin tu cofre (espera); tick 1: carga tu cofre (espera estabilización); tick 2: compañero, sin celebración
		assertEquals(ChestLogic.Result.WAIT, ChestLogic.decide(true, false, 0));
		assertEquals(ChestLogic.Result.WAIT, ChestLogic.decide(true, true, 1));
		assertEquals(ChestLogic.Result.TEAM, ChestLogic.decide(true, true, 2));
	}

	@Test
	public void varbitViejoDeMiCofreSeLimpiaAntesDeDecidirEsTuyo()
	{
		// tick 0: aparece único con varbit residual de cofre propio; ticks 1-2: desaparece -> tuyo
		assertEquals(ChestLogic.Result.WAIT, ChestLogic.decide(true, true, 0));
		assertEquals(ChestLogic.Result.WAIT, ChestLogic.decide(true, false, 1));
		assertEquals(ChestLogic.Result.MINE, ChestLogic.decide(true, false, 2));
	}
}
