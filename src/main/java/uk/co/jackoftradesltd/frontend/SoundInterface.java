/*
 * Copyright (c) 1987-2022 Angband contributors.
 *
 * This work is free software; you can redistribute it and/or modify it
 * under the terms of either:
 *
 * a) the GNU General Public License as published by the Free Software
 *    Foundation, version 2, or
 *
 * b) the Angband licence:
 *    This software may be copied and distributed for educational, research,
 *    and not for profit purposes provided that this copyright and statement
 *    are included in all such copies.  Other copyrights may also apply.
 *
 *    Java code and ANTLR4 grammars copyright (c) Rowan Crowther 2026
 */

package uk.co.jackoftradesltd.frontend;

/**
 * Placeholder for the front-end sound subsystem. Currently empty: a stub awaiting
 * the port of C's {@code sound-core.c} and the {@code struct sound_hooks} in
 * {@code sound.h}. There, {@code play_sound} handles {@code EVENT_SOUND}, picks at
 * random one of the sounds assigned to the event's message type, and plays it through
 * the platform's {@code play_sound_hook}, so the game never knows which sound is
 * played or how.
 *
 * <p>Class SoundInterface coded before 261229, commented in full on 261229.
 *
 * @author Rowan Crowther
 */
public class SoundInterface {
}
