package com.tfasessiontracker.model;

/** Un purple registrado: quién, qué y tras cuántos KC de dry. */
public class PurpleEntry
{
	public long timeMs;
	public String date;
	public String item;
	/** Nombre del jugador que lo recibió (puede ser null si no se sabe). */
	public String who;
	/** true si lo recibiste tú. */
	public boolean personal;
	/** KC sin purple personal que llevabas, contando este KC. */
	public int personalDryAt;
	/** KC sin purple de equipo, contando este KC. */
	public int teamDryAt;
	public Integer kcTotal;
}
