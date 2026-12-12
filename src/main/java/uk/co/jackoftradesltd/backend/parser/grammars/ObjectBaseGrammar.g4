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

// Parser for lib/gamedata/object_base.txt, paired with ObjectBaseLexer. Each
// directive rule strips its keyword and returns the raw String payload; the
// `object_base` rule accumulates one base's directives (a name: line, then
// graphics:, break:, max-stack: and flags: lines in any order, each optional
// and repeatable) into an ObjectBaseParseRecord, and `file` captures the
// two file-wide default: values, and folds them into any base that omitted its
// own break/max-stack. No interpretation happens here: tval/colour/flag/integer
// resolution is deferred to ObjectBaseAssembler, so the rules deal only in raw
// text. Cf. src/obj-init.c struct file_parser object_base_parser.
//
// @author Rowan Crowther

parser grammar ObjectBaseGrammar;
options { tokenVocab = ObjectBaseLexer; }


@header {
    import uk.co.jackoftradesltd.backend.parser.objectbase.ObjectBaseParseRecord;

    import java.util.List;
    import java.util.ArrayList;
}

// "default:break-chance:<value>" or "default:max-stack:<value>" - file-wide
// fallback values applied in `file` to any base that omits its own break: or
// max-stack:. Each invocation sets exactly one of the two returns; the other
// stays empty.
default_value
        returns[String maxStackNum, String breakChanceNum]
        @init {
            $maxStackNum = "";
            $breakChanceNum = "";
        }
        :   DEFAULT_BREAK_CHANCE val1=INTEGER {
                $breakChanceNum = $val1.getText();
            }
        |   DEFAULT_MAX_STACK val2=INTEGER {
                $maxStackNum = $val2.getText();
            }
        ;

// "name:<tval>[:<plural name>]" - starts a new base record. Two forms: a tval
// followed by a plural name after a second ':' (first alternative, e.g.
// "name:sword:Bladed weapon~"), or the tval alone (second alternative, e.g.
// "name:gold"). Only the raw tval/name strings are captured here; upper-casing
// and TV_* resolution are the assembler's job.
name
        returns[String tValue, String nameStr, int lineNo]
        :   (NAME tval1=T_VAL T_VAL_COLON nameIn=STRING) {
                $tValue  = $tval1.getText();
                $nameStr = $nameIn.getText();
                $lineNo  = $start.getLine();
            }
        |   (NAME tval2=T_VAL NAME_EOL?) {
                $tValue  = $tval2.getText();
                $nameStr = "";
                $lineNo  = $start.getLine();
            }
        ;

// "graphics:<colour name>" - default inventory-display colour for this base.
graphics
        returns[String colour]
                :   GRAPHICS STRING { $colour = $STRING.getText(); }
                ;

// "break:<percent>" - breakage chance when thrown.
break_chance
        returns[String breakChance]
        :   BREAK INTEGER {
                $breakChance = $INTEGER.getText();
            }
        ;

// "max-stack:<count>" - maximum stack size for items of this base.
max_stack
        returns[String maxStack]
        :   MAX_STACK INTEGER {
                $maxStack = $INTEGER.getText();
            }
        ;

// "flags:<FLAG> [<sep> <FLAG> ...]" - base-level flag names, captured raw, where
// <sep> is any run of blanks and bars, as in C's strtok(s, " |"). A leading or
// trailing run is skipped, and a line of delimiters only gives no flags; a bare
// "flags:" gives none too, where C refuses it (parked in docs/Parked.md). The
// assembler sorts them: HATES_* map to element-vulnerability flags, the rest to
// ObjectKindFlag (see ObjectBaseAssembler). May appear on several lines per base;
// `object_base` addAll's each line so repeats accumulate rather than replace.
flags
        returns[List<String> flagsList]
        @init {
            $flagsList = new ArrayList<>();
        }
        :   FLAGS (FLAG_OR+
        |   flag1=FLAG {
                $flagsList.add($flag1.getText());
            })?
            (FLAG_OR+ (flag2=FLAG {
                $flagsList.add($flag2.getText());
            })?)*
        ;

// One full base record: a name: line, then any number of graphics:, break:,
// max-stack: and flags: lines in any order, as in C. A repeated graphics:,
// break: or max-stack: replaces the earlier one; flags: values accumulate. An
// absent break or max-stack arrives as an empty string, later filled from the
// file-wide defaults in `file`; an absent colour arrives empty too, and
// ObjectBaseAssembler reads it as COLOUR_DARK.
object_base
        returns[ObjectBaseParseRecord objectBase]
        @init {
            String name = "";
            String tVal = "";
            String colour = "";
            List<String> flags = new ArrayList<>();
            String breakChance = "";
            String maxStack = "";
            int line = 0;
        }
        @after {
            $objectBase = new ObjectBaseParseRecord(
                name, tVal, colour, flags, breakChance, maxStack, line);
        }
        :   name {
                line = $name.lineNo;
                name = $name.nameStr;
                tVal = $name.tValue;
            }
        (   graphics {
                colour = $graphics.colour;
            }
        |   break_chance {
                breakChance = $break_chance.breakChance;
            }
        |   max_stack {
                maxStack = $max_stack.maxStack;
            }
        |   flags {
                flags.addAll($flags.flagsList);
            })*
        ;

// Top-level rule: the file-wide default: lines, then zero or more base records
// (a file with none is legal, as in C) - folding the defaults into any base that
// left break/max-stack empty before collecting it. C takes a default: line
// anywhere and applies it to the records after it; here they are taken only
// before the first name:. Accepted deviation, parked for a later version: see
// "Object base" in docs/Accepted_Deviations.md.
file
        returns[List<ObjectBaseParseRecord> objectBaseList]
        @init {
            $objectBaseList = new ArrayList<>();
            String defaultMaxStack = "";
            String defaultBreakChance = "";
        }
        :   (default_value {
                if ($default_value.maxStackNum.isEmpty())
                    defaultBreakChance = $default_value.breakChanceNum;
                else
                    defaultMaxStack = $default_value.maxStackNum;
            })*

            (object_base {
                ObjectBaseParseRecord base = $object_base.objectBase;
                ObjectBaseParseRecord newBase;

                if (base.breakChance().isEmpty() || base.maxStack().isEmpty()) {
                    newBase = new ObjectBaseParseRecord(base.name(), base.tVal(), base.colour(),
                    base.flags(),
                    base.breakChance().isEmpty() ? defaultBreakChance : base.breakChance(),
                    base.maxStack().isEmpty()    ? defaultMaxStack    : base.maxStack(), 
                    base.line());
                } else {
                    newBase = base;
                }

                // add it to the list
                $objectBaseList.add(newBase);
            })* EOF
        ;
