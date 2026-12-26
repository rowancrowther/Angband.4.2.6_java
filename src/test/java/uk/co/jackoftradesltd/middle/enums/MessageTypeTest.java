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

package uk.co.jackoftradesltd.middle.enums;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.channel.enums.MessageType;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Checks {@link MessageType} against {@code list-message.h} in the C original. The table
 * below is the C list transcribed in C order (id, sound), so the expected values come from C
 * and not from the Java enum.
 *
 * <p>Class MessageTypeTest coded on 261001, commented in full on 261001.
 */
class MessageTypeTest {

    /**
     * The {@code MSG(id, sound)} rows of {@code list-message.h}, in C order; {@code NULL} is null.
     */
    private static final String[][] C_LIST = {
            {"MSG_GENERIC", ""},
            {"MSG_BIRTH", ""},
            {"MSG_HIT", "hit"},
            {"MSG_MISS", "miss"},
            {"MSG_FLEE", "flee"},
            {"MSG_DROP", "drop"},
            {"MSG_KILL", "kill"},
            {"MSG_LEVEL", "level"},
            {"MSG_DEATH", "death"},
            {"MSG_STUDY", "study"},
            {"MSG_TELEPORT", "teleport"},
            {"MSG_SHOOT", "shoot"},
            {"MSG_QUAFF", "quaff"},
            {"MSG_ZAP_ROD", "zap_rod"},
            {"MSG_WALK", "walk"},
            {"MSG_TPOTHER", "tpother"},
            {"MSG_HITWALL", "hitwall"},
            {"MSG_EAT", "eat"},
            {"MSG_STORE1", "store1"},
            {"MSG_STORE2", "store2"},
            {"MSG_STORE3", "store3"},
            {"MSG_STORE4", "store4"},
            {"MSG_DIG", "dig"},
            {"MSG_OPENDOOR", "opendoor"},
            {"MSG_SHUTDOOR", "shutdoor"},
            {"MSG_TPLEVEL", "tplevel"},
            {"MSG_BELL", "bell"},
            {"MSG_NOTHING_TO_OPEN", "nothing_to_open"},
            {"MSG_LOCKPICK_FAIL", "lockpick_fail"},
            {"MSG_STAIRS_DOWN", "stairs_down"},
            {"MSG_HITPOINT_WARN", "hitpoint_warn"},
            {"MSG_ACT_ARTIFACT", "act_artifact"},
            {"MSG_USE_STAFF", "use_staff"},
            {"MSG_DESTROY", "destroy"},
            {"MSG_MON_HIT", "mon_hit"},
            {"MSG_MON_TOUCH", "mon_touch"},
            {"MSG_MON_PUNCH", "mon_punch"},
            {"MSG_MON_KICK", "mon_kick"},
            {"MSG_MON_CLAW", "mon_claw"},
            {"MSG_MON_BITE", "mon_bite"},
            {"MSG_MON_STING", "mon_sting"},
            {"MSG_MON_BUTT", "mon_butt"},
            {"MSG_MON_CRUSH", "mon_crush"},
            {"MSG_MON_ENGULF", "mon_engulf"},
            {"MSG_MON_CRAWL", "mon_crawl"},
            {"MSG_MON_DROOL", "mon_drool"},
            {"MSG_MON_SPIT", "mon_spit"},
            {"MSG_MON_GAZE", "mon_gaze"},
            {"MSG_MON_WAIL", "mon_wail"},
            {"MSG_MON_SPORE", "mon_spore"},
            {"MSG_MON_BEG", "mon_beg"},
            {"MSG_MON_INSULT", "mon_insult"},
            {"MSG_MON_MOAN", "mon_moan"},
            {"MSG_RECOVER", "recover"},
            {"MSG_BLIND", "blind"},
            {"MSG_CONFUSED", "confused"},
            {"MSG_POISONED", "poisoned"},
            {"MSG_AFRAID", "afraid"},
            {"MSG_PARALYZED", "paralyzed"},
            {"MSG_DRUGGED", "drugged"},
            {"MSG_SPEED", "speed"},
            {"MSG_SLOW", "slow"},
            {"MSG_SHIELD", "shield"},
            {"MSG_BLESSED", "blessed"},
            {"MSG_HERO", "hero"},
            {"MSG_BERSERK", "berserk"},
            {"MSG_BOLD", "bold"},
            {"MSG_PROT_EVIL", "prot_evil"},
            {"MSG_INVULN", "invuln"},
            {"MSG_SEE_INVIS", "see_invis"},
            {"MSG_INFRARED", "infrared"},
            {"MSG_RES_ACID", "res_acid"},
            {"MSG_RES_ELEC", "res_elec"},
            {"MSG_RES_FIRE", "res_fire"},
            {"MSG_RES_COLD", "res_cold"},
            {"MSG_RES_POIS", "res_pois"},
            {"MSG_STUN", "stun"},
            {"MSG_CUT", "cut"},
            {"MSG_STAIRS_UP", "stairs_up"},
            {"MSG_STORE_ENTER", "store_enter"},
            {"MSG_STORE_LEAVE", "store_leave"},
            {"MSG_STORE_HOME", "store_home"},
            {"MSG_MONEY1", "money1"},
            {"MSG_MONEY2", "money2"},
            {"MSG_MONEY3", "money3"},
            {"MSG_SHOOT_HIT", "shoot_hit"},
            {"MSG_STORE5", "store5"},
            {"MSG_LOCKPICK", "lockpick"},
            {"MSG_DISARM", "disarm"},
            {"MSG_IDENT_BAD", "identify_bad"},
            {"MSG_IDENT_EGO", "identify_ego"},
            {"MSG_IDENT_ART", "identify_art"},
            {"MSG_BR_ELEMENTS", "breathe_elements"},
            {"MSG_BR_FROST", "breathe_frost"},
            {"MSG_BR_ELEC", "breathe_elec"},
            {"MSG_BR_ACID", "breathe_acid"},
            {"MSG_BR_GAS", "breathe_gas"},
            {"MSG_BR_FIRE", "breathe_fire"},
            {"MSG_BR_DISEN", "breathe_disenchant"},
            {"MSG_BR_CHAOS", "breathe_chaos"},
            {"MSG_BR_SHARDS", "breathe_shards"},
            {"MSG_BR_SOUND", "breathe_sound"},
            {"MSG_BR_LIGHT", "breathe_light"},
            {"MSG_BR_DARK", "breathe_dark"},
            {"MSG_BR_NETHER", "breathe_nether"},
            {"MSG_BR_NEXUS", "breathe_nexus"},
            {"MSG_BR_TIME", "breathe_time"},
            {"MSG_BR_INERTIA", "breathe_inertia"},
            {"MSG_BR_GRAVITY", "breathe_gravity"},
            {"MSG_BR_PLASMA", "breathe_plasma"},
            {"MSG_BR_FORCE", "breathe_force"},
            {"MSG_SUM_MONSTER", "summon_monster"},
            {"MSG_SUM_AINU", "summon_ainu"},
            {"MSG_SUM_UNDEAD", "summon_undead"},
            {"MSG_SUM_ANIMAL", "summon_animal"},
            {"MSG_SUM_SPIDER", "summon_spider"},
            {"MSG_SUM_HOUND", "summon_hound"},
            {"MSG_SUM_HYDRA", "summon_hydra"},
            {"MSG_SUM_DEMON", "summon_demon"},
            {"MSG_SUM_DRAGON", "summon_dragon"},
            {"MSG_SUM_HI_UNDEAD", "summon_gr_undead"},
            {"MSG_SUM_HI_DRAGON", "summon_gr_dragon"},
            {"MSG_SUM_HI_DEMON", "summon_gr_demon"},
            {"MSG_SUM_WRAITH", "summon_ringwraith"},
            {"MSG_SUM_UNIQUE", "summon_unique"},
            {"MSG_WIELD", "wield"},
            {"MSG_QUIVER", "quiver"},
            {"MSG_CURSED", "cursed"},
            {"MSG_RUNE", "rune"},
            {"MSG_HUNGRY", "hungry"},
            {"MSG_NOTICE", "notice"},
            {"MSG_AMBIENT_DAY", "ambient_day"},
            {"MSG_AMBIENT_NITE", "ambient_nite"},
            {"MSG_AMBIENT_DNG1", "ambient_dng1"},
            {"MSG_AMBIENT_DNG2", "ambient_dng2"},
            {"MSG_AMBIENT_DNG3", "ambient_dng3"},
            {"MSG_AMBIENT_DNG4", "ambient_dng4"},
            {"MSG_AMBIENT_DNG5", "ambient_dng5"},
            {"MSG_CREATE_TRAP", "mon_create_trap"},
            {"MSG_SHRIEK", "mon_shriek"},
            {"MSG_CAST_FEAR", "mon_cast_fear"},
            {"MSG_HIT_GOOD", "hit_good"},
            {"MSG_HIT_GREAT", "hit_great"},
            {"MSG_HIT_SUPERB", "hit_superb"},
            {"MSG_HIT_HI_GREAT", "hit_hi_great"},
            {"MSG_HIT_HI_SUPERB", "hit_hi_superb"},
            {"MSG_SPELL", "cast_spell"},
            {"MSG_PRAYER", "pray_prayer"},
            {"MSG_KILL_UNIQUE", "kill_unique"},
            {"MSG_KILL_KING", "kill_king"},
            {"MSG_DRAIN_STAT", "drain_stat"},
            {"MSG_MULTIPLY", "multiply"},
            {"MSG_SCRAMBLE", "scramble"},
            {"MSG_MAX", null},
    };

    /**
     * Java has exactly one extra constant over C: {@code MSG_NONE}.
     */
    @Test
    @DisplayName("constant count is the C list plus the Java-only MSG_NONE")
    void countIsCListPlusNone() {
        assertEquals(C_LIST.length + 1, MessageType.values().length);
    }

    /**
     * MSG_NONE is deliberately first and shifts every other ordinal up by one.
     */
    @Test
    @DisplayName("MSG_NONE is ordinal 0 with an empty sound key")
    void noneIsFirstAndEmpty() {
        assertEquals(0, MessageType.MSG_NONE.ordinal());
        assertEquals("", MessageType.MSG_NONE.getMessageString());
    }

    /**
     * Every C entry exists, in C order (ordinal = C index + 1), with the same sound key.
     */
    @Test
    @DisplayName("every C entry matches by name, order and sound key")
    void matchesCList() {
        for (int i = 0; i < C_LIST.length; i++) {
            MessageType t = MessageType.valueOf(C_LIST[i][0]);
            assertEquals(i + 1, t.ordinal(), C_LIST[i][0] + " ordinal");
            assertEquals(C_LIST[i][1], t.getMessageString(), C_LIST[i][0] + " sound");
        }
    }

    /**
     * C has NULL for MSG_MAX; Java must keep null rather than "".
     */
    @Test
    @DisplayName("MSG_MAX is last and its sound key is null")
    void maxIsLastAndNull() {
        MessageType[] all = MessageType.values();
        assertSame(MessageType.MSG_MAX, all[all.length - 1]);
        assertNull(MessageType.MSG_MAX.getMessageString());
    }

    /**
     * Spot checks where the key differs from the id.
     */
    @Test
    @DisplayName("keys that differ from the constant name")
    void renamedKeys() {
        assertEquals("identify_bad", MessageType.MSG_IDENT_BAD.getMessageString());
        assertEquals("summon_gr_undead", MessageType.MSG_SUM_HI_UNDEAD.getMessageString());
        assertEquals("cast_spell", MessageType.MSG_SPELL.getMessageString());
        assertEquals("pray_prayer", MessageType.MSG_PRAYER.getMessageString());
        assertEquals("mon_create_trap", MessageType.MSG_CREATE_TRAP.getMessageString());
    }

    /**
     * The constant C's {@code message_lookup_by_name()} would return index {@code i} for,
     * taken from the transcribed C list rather than from Java ordinals.
     */
    private static MessageType cIndex(int i) {
        return MessageType.valueOf(C_LIST[i][0]);
    }

    /**
     * Every C id, with its {@code MSG_} prefix dropped, maps back to itself, in upper and lower
     * case; C's {@code my_stricmp} ignores ASCII case. This includes {@code MAX}, which is in C's
     * name table.
     */
    @Test
    @DisplayName("lookupByName: every C name, either case")
    void lookupEveryName() {
        for (int i = 0; i < C_LIST.length; i++) {
            String bare = C_LIST[i][0].substring(4);
            assertSame(cIndex(i), MessageType.lookupByName(bare), bare);
            assertSame(cIndex(i), MessageType.lookupByName(bare.toLowerCase()), bare);
        }
        assertSame(MessageType.MSG_HIT, MessageType.lookupByName("hIt"));
    }

    /**
     * Every number below C's {@code MSG_MAX} (153) maps to that C index; 153 and above give
     * C's {@code -1}.
     */
    @Test
    @DisplayName("lookupByName: numbers 0..152 map to C indices, 153+ fail")
    void lookupEveryNumber() {
        int msgMax = C_LIST.length - 1;
        assertEquals(153, msgMax);
        for (int i = 0; i < msgMax; i++) {
            assertSame(cIndex(i), MessageType.lookupByName(Integer.toString(i)), "number " + i);
        }
        assertNull(MessageType.lookupByName("153"));
        assertNull(MessageType.lookupByName("154"));
        assertNull(MessageType.lookupByName("99999999999999999999"));
    }

    /**
     * strtoul's sign handling: '+' is accepted, '-' wraps to a huge unsigned value except
     * for zero, and only one sign is allowed.
     */
    @Test
    @DisplayName("lookupByName: signs as strtoul treats them")
    void lookupSigns() {
        assertSame(cIndex(5), MessageType.lookupByName("+5"));
        assertSame(cIndex(0), MessageType.lookupByName("-0"));
        assertSame(cIndex(0), MessageType.lookupByName("-00"));
        assertNull(MessageType.lookupByName("-5"));
        assertNull(MessageType.lookupByName("-1"));
        assertNull(MessageType.lookupByName("+-5"));
        assertNull(MessageType.lookupByName("--5"));
        assertNull(MessageType.lookupByName("+"));
        assertNull(MessageType.lookupByName("-"));
    }

    /**
     * strtoul skips the whole C isspace set before the number (space, \t, \n, \v, \f, \r),
     * but no whitespace between the sign and the digits.
     */
    @Test
    @DisplayName("lookupByName: leading whitespace is the isspace set")
    void lookupLeadingWhitespace() {
        for (String ws : new String[]{" ", "\t", "\n", "\u000B", "\f", "\r", " \t\r\n"}) {
            assertSame(cIndex(5), MessageType.lookupByName(ws + "5"), "leading " + ws.codePoints().boxed().toList());
            assertSame(cIndex(5), MessageType.lookupByName(ws + "+5"), "leading-signed " + ws.codePoints().boxed().toList());
        }
        assertNull(MessageType.lookupByName("+ 5"));
        assertNull(MessageType.lookupByName("-\n0"));
        assertNull(MessageType.lookupByName(" "));
        assertNull(MessageType.lookupByName("\n"));
    }

    /**
     * After the digits, contains_only_spaces allows only ' ' and '\t'; any other trailing
     * character, including other whitespace, gives -1.
     */
    @Test
    @DisplayName("lookupByName: trailing characters after a number")
    void lookupTrailing() {
        assertSame(cIndex(5), MessageType.lookupByName("5 "));
        assertSame(cIndex(5), MessageType.lookupByName("5\t \t"));
        assertSame(cIndex(7), MessageType.lookupByName("007"));
        assertNull(MessageType.lookupByName("5 6"));
        assertNull(MessageType.lookupByName("5x"));
        assertNull(MessageType.lookupByName("5-"));
        assertNull(MessageType.lookupByName("5\n"));
        assertNull(MessageType.lookupByName("5\r"));
        assertNull(MessageType.lookupByName("5\f"));
        assertNull(MessageType.lookupByName("0x10"));
    }

    /**
     * The name path does no trimming and knows only the C names: no MSG_ prefix, no NONE.
     */
    @Test
    @DisplayName("lookupByName: names C does not know")
    void lookupUnknownNames() {
        assertNull(MessageType.lookupByName(""));
        assertNull(MessageType.lookupByName("none"));
        assertNull(MessageType.lookupByName("NONE"));
        assertNull(MessageType.lookupByName("MSG_HIT"));
        assertNull(MessageType.lookupByName(" HIT"));
        assertNull(MessageType.lookupByName("HIT "));
        assertNull(MessageType.lookupByName("hit_good_x"));
        assertNull(MessageType.lookupByName("bogus"));
    }
}
