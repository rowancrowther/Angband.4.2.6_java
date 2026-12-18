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

/*
 * @author Rowan Crowther
 *
 * Parser for lib/gamedata/chest_trap.txt, producing one
 * ChestTrapParseRecord per trap. Cf. src/obj-chest.c: struct file_parser
 * chest_trap_parser, directive table in init_parse_chest_trap
 * (parse_chest_trap_name/_code/_level/_effect/_dice/_expr/_destroy/_magic/
 * _msg/_msg_death).
 *
 * === What this grammar checks, and what it deliberately leaves alone ===
 *
 * Only one thing is structural here: a record starts with name:. Everything
 * after that, code: included, is an order-free repetition, which mirrors how
 * the C parser works - parser_reg registers each directive independently and
 * the file is walked line by line, so C accepts the directives of one record
 * in any order and would accept a record missing any of them. A record with
 * no code: parses here too; ChestTrapAssembler then ends the load, because
 * this port identifies a trap by its code.
 *
 * That leaves the rules the data file states in prose - the first record is
 * the "no trap", levels ascend, no more than fourteen traps - unenforced by
 * this grammar. They are checked in ChestTrapAssembler instead, where a
 * failure can be reported against a line number and the whole file rejected.
 * C cannot check them at all; they survive there only as comments at the top
 * of chest_trap.txt.
 *
 * === Where the values go ===
 *
 * Every directive is captured as a String, unparsed and unresolved, exactly
 * as the other grammars here do: the assembler turns them into a
 * ChestTrapCode, an int level and booleans. effectBlock is the shared rule
 * from EffectBlock.g4 and may repeat, because one trap can carry several
 * effects - "poison needle" is DAMAGE followed by DRAIN_STAT - and a dice:
 * line binds to the effect block above it, matching C's walk to the tail of
 * the effect list (obj-chest.c:parse_chest_trap_dice).
 */
parser grammar ChestTrapGrammar;

options { tokenVocab = ChestTrapLexer; }

import EffectBlock;

@header {
    import uk.co.jackoftradesltd.backend.parser.chesttrap.ChestTrapParseRecord;
    import uk.co.jackoftradesltd.backend.parser.grammars.EffectParseRecord;

    import java.util.ArrayList;
    import java.util.List;
}

@members {
             // EffectParseRecord is a record, so "updating" the last effect means
             // swapping in a copy with one or more fields changed
             void replaceLast(List<EffectParseRecord> list, EffectParseRecord updated) {
                 list.set(list.size() - 1, updated);
             }
         }

/*
 * @author Rowan Crowther
 *
 * "name:<text>" - the trap's display name, and the directive that opens a
 * record. Returns the line it was found on as well, so every error the
 * assembler reports about this trap can name a line in the file.
 *
 * Names are not unique ("gas trap" and "poison needle" each cover two
 * traps), so nothing may key on this - see the code rule below.
 */
name
        returns[String nameStr, int line]
        :   NAME n=STRING { 
            $nameStr = $n.getText();
            $line = $start.getLine();
        };

/*
 * @author Rowan Crowther
 *
 * "code:<CODE>" - the trap's identity, resolved to a ChestTrapCode by the
 * assembler. Captured as raw text so an unrecognized code is reported
 * against its line rather than failing to lex.
 */
code
        returns[String codeStr]
        :   CODE c=STRING { $codeStr = $c.getText(); }
        ;

/*
 * @author Rowan Crowther
 *
 * "level:<integer>" - the minimum chest level this trap can appear on.
 */
level
        returns[String levelStr]
        :   LEVEL l=EFFECT_INTEGER { $levelStr = $l.getText(); }
        ;

/*
 * @author Rowan Crowther
 *
 * "destroy:<integer>" - 1 if springing the trap destroys the contents.
 * Kept as text; the assembler decides what counts as true.
 */
destroy 
        returns[String destroyStr]
        :   DESTROY d=EFFECT_INTEGER { $destroyStr = $d.getText(); }
        ;

/*
 * @author Rowan Crowther
 *
 * "magic:<integer>" - 1 if the trap is magical rather than physical.
 */
magic
        returns[String magicStr]
        :   MAGIC m=EFFECT_INTEGER { $magicStr = $m.getText(); }
        ;

/*
 * @author Rowan Crowther
 *
 * "msg:<free text>" - the message shown when the trap fires.
 */
msg
        returns[String msgStr]
        :   MSG m=STRING { $msgStr = $m.getText(); }
        ;

/*
 * @author Rowan Crowther
 *
 * "msg-death:<free text>" - the message shown if the trap kills the
 * character.
 */
msgDeath
        returns[String msgDeathStr]
        :   MSG_DEATH m=STRING { $msgDeathStr = $m.getText(); }
        ;

/*
 * @author Rowan Crowther
 *
 * One whole trap record, gathered into a ChestTrapParseRecord.
 *
 * The shapes is "name:, then any number of the rest in any order". name: has
 * to lead because it is what tells one record from the next - it is the
 * directive C allocates on (parse_chest_trap_name).
 *
 * Everything else is a repetition rather than a sequence, so the grammar lets
 * a record omit any of them: "locked" has no effect and no messages, only one
 * trap sets destroy:, only one sets magic:. code: is the exception in effect
 * but not in the grammar: an absent one arrives as "" and ChestTrapAssembler
 * ends the load, because this port cannot identify a trap without it, where
 * C stores the string and never reads it. Repeating code: or level:
 * overwrites the previous value, as in C. Repeating destroy: or magic: also
 * overwrites it here, which is NOT as in C: parse_chest_trap_destroy and
 * parse_chest_trap_magic only set the flag when the value is non-zero and
 * never clear it, so destroy:1 then destroy:0 is true in C and false here.
 * Parked 2026-12-15 (docs/Parked.md) until the grammar moves to one Directive
 * per line. effectBlock accumulates, and so do
 * msg: and msg-death: - C's parse_chest_trap_msg and _msg_death use
 * string_append, so a repeated line is joined onto the text so far with no
 * separator ("a" then "b" leaves "ab"). No current data file repeats any of
 * them.
 *
 * @init seeds every field with an empty value, so a directive that is simply
 * absent arrives at the assembler as "" rather than null - except msg: and
 * msg-death:, which are seeded with null as C leaves NULL. A directive that is
 * present but has no value (a bare "level:") is a syntax error, and C refuses
 * it too (PARSE_ERROR_MISSING_FIELD). ANTLR's error recovery usually conjures
 * the missing token, so the record carries its label, "<missing EFFECT_INTEGER>"
 * or "<missing STRING>"; only when the next token cannot follow is the
 * sub-rule's return left unset, and the assignment below then copies null over
 * the default. ChestTrapReader throws on any syntax error before the assembler
 * runs, so the assembler sees neither form from this grammar; its null guards
 * cover a hand-built record.
 */
chestTrap
        returns[ChestTrapParseRecord trap]
        @init {
            String nameInit = "";
            String codeInit = "";
            String levelInit = "";
            List<EffectParseRecord> effectInit = new ArrayList<>();
            String destroyInit = "";
            String magicInit = "";
            String msgInit = null;
            String msgDeathInit = null;
            int lineInit = 0;
        }
        @after {
            $trap = new ChestTrapParseRecord(nameInit, codeInit, levelInit,
                effectInit, destroyInit, magicInit, msgInit, msgDeathInit,
                lineInit);
        }
        :   name { nameInit = $name.nameStr; 
                   lineInit = $name.start.getLine(); }
        (   code { codeInit = $code.codeStr; }
        |   level { levelInit = $level.levelStr; }
        |   effectBlock { effectInit.add(new EffectParseRecord($effectBlock.typeInit,
                $effectBlock.subtypeWrapperInit, $effectBlock.radius, $effectBlock.other,
                $effectBlock.diceString, $effectBlock.yVal, $effectBlock.xVal,
                $effectBlock.expressionChars, $effectBlock.expressionBase,
                $effectBlock.expressionOperation,
                null, $effectBlock.start.getLine())); }
        |   effectYX {
                if (!effectInit.isEmpty()) {
                    EffectParseRecord last = effectInit.getLast();
                    EffectParseRecord updated = last.amendYX($effectYX.y, $effectYX.x);
                    replaceLast(effectInit, updated);
                }
            }
        |   dice {
                if (!effectInit.isEmpty()) {
                    EffectParseRecord last = effectInit.getLast();
                    String diceStr = $dice.diceString;
                    EffectParseRecord updated = last.amendExpression(diceStr,
                                                                     $dice.exprChar,
                                                                     $dice.baseName,
                                                                     $dice.operation);
                    replaceLast(effectInit, updated);
                }
            }
        |   expr {
                if (!effectInit.isEmpty() && !effectInit.getLast().diceString().isEmpty()) {
                    EffectParseRecord last = effectInit.getLast();
                    String lastDiceStr  = last.diceString();
                    String lastExprChar = last.expressionChars().isEmpty() 
                                        ? $expr.exprChar
                                        : last.expressionChars() + "^" + $expr.exprChar;
                    String lastExprBase = last.expressionBases().isEmpty() 
                                        ? $expr.baseName
                                        : last.expressionBases() + "^" + $expr.baseName;
                    String lastExprOp   = last.expressionOperations().isEmpty() 
                                        ? $expr.operation
                                        : last.expressionOperations() + "^" + $expr.operation;
                    EffectParseRecord updated = last.amendExpression(lastDiceStr,
                                                lastExprChar,
                                                lastExprBase,
                                                lastExprOp);
                    replaceLast(effectInit, updated);
                }
            }
        |   destroy { destroyInit = $destroy.destroyStr; }
        |   magic { magicInit = $magic.magicStr; }
        |   msg {
                if (msgInit == null)
                    msgInit = $msg.msgStr;
                else
                    msgInit = msgInit + $msg.msgStr; 
            }
        |   msgDeath {
                if (msgDeathInit == null)
                    msgDeathInit = $msgDeath.msgDeathStr;
                else
                    msgDeathInit = msgDeathInit + $msgDeath.msgDeathStr;
            } )*
        ;

/*
 * @author Rowan Crowther
 *
 * The whole file: zero or more traps, then EOF.
 *
 * The list is read by ChestTrapReader and handed to ChestTrapAssembler. Requiring EOF is what stops a trailing malformed
 * record being silently ignored.
 */
file
        returns[List<ChestTrapParseRecord> chestTraps]
        :   { $chestTraps = new ArrayList<>(); }
            (chestTrap { $chestTraps.add($chestTrap.trap); })* EOF
        ;
