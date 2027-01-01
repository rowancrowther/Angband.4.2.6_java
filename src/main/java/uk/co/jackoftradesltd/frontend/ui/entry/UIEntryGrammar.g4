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

// @author Rowan Crowther
//
// Parser grammar for lib/gamedata/ui_entry.txt - configures UI elements that
// combine one or more object/player properties for display (currently the
// second character screen and the equippable comparison): renderer,
// combiner, categories, priority, labels, and a description, optionally
// based on another entry through template:. Cf. struct file_parser
// ui_entry_parser in src/ui-entry.c.
//
// `uiEntry`'s two separate `(category {...})?` slots are deliberate, not
// duplicated by mistake - verified against real data: generic entries list
// categories AFTER parameter/renderer/combine/priority (e.g.
// stat_mod_ui_compact_0), while the per-element "specialized" entries that
// edit them (e.g. resist_ui_compact_0<ACID>) have only a name:, its labels
// and then category: lines, with everything else inherited - so categories
// need to be reachable in both positions.
//
// DIFFERENCES FROM C (neither is reached by shipped data):
//
//   1. C takes the directives after name: in any order, lets any of them
//      repeat, and applies each priority: line to the category before it.
//      Here the order is fixed. Only category:, desc: and consecutive
//      priority: lines may repeat. The last of those priority: lines wins,
//      as in C, but C checks each one and here the earlier ones are dropped
//      unchecked. C also takes any text after name:. Parked, see
//      docs/Parked.md.
//
//   2. C takes label1: to label10:, where this grammar has only label:,
//      label5: and label2:. Accepted, see "UI entry" in
//      docs/Accepted_Deviations.md.

parser grammar UIEntryGrammar;
options { tokenVocab = UIEntryLexer; }

@header{
    import uk.co.jackoftradesltd.frontend.ui.entry.assembler.UIEntryParseRecord;

    import java.util.List;
    import java.util.ArrayList;
}

// A "<ELEMENT>"/"<STAT>" suffix on a specialized entry's name, e.g. the
// "<ACID>" in "resist_ui_compact_0<ACID>".
tag
//        returns[String elementOrStat]
        :   LTHAN PARAMETER_VALUE GTHAN
//            {
//                $elementOrStat = $PARAMETER_VALUE.getText();
//            }
        ;

// "name:<text>[<TAG>]" - starts a new entry record; the optional tag marks
// a specialized per-element/per-stat entry generated from a generic one.
name
        returns[String nameStr]
        :   NAME LCASE { $nameStr = $LCASE.getText(); }
             (tag { $nameStr = $nameStr + $tag.text; })?
         ;

// "parameter:stat|element" - marks this as a generic entry, repeated for
// every known stat or element.
parameter
        returns[String isElement]
        :   PARAMETER STRING { $isElement = $STRING.getText(); }
        ;

// "renderer:<text>" - the ui_entry_renderer.txt renderer this entry uses.
renderer
        returns[String uiEntryRenderer]
        :   RENDERER STRING {
                $uiEntryRenderer = $STRING.getText();
        };

// "combine:<CombinerName>" - how values from multiple sources combine
// (ADD, LOGICAL_OR, RESIST_0, etc).
combine
        returns[String combiner]
        :   COMBINE FLAG { $combiner = $FLAG.getText(); }
        ;

// "priority:<word>|<number>" - display priority, either one of the special
// words "index" and "negative_index" or a literal number. Kept as raw text;
// the assembler checks the last one only. See top-of-file difference 1 for how
// far it repeats.
priority
        returns[String word]
        :   PRIORITY STRING { $word = $STRING.getText(); }
        ;

// "category:<text>" - a UI category this entry appears in; can repeat in
// either of the two positions `uiEntry` allows (see top-of-file comment).
category
        returns[List<String> categoryStr]
        @init {
            $categoryStr = new ArrayList<>();
        }
        :   (CATEGORY STRING { $categoryStr.add($STRING.getText()); })+
        ;

// "flags:<text>" - entry flags, split on any run of spaces and bars. The names
// are kept as written; the assembler matches them to the ENTRY_FLAG_ constants.
flags
        returns[List<String> entryFlagEnum]
        @init {
            $entryFlagEnum = new ArrayList<>();
        }
        :   FLAGS (FLAG_OR+
        |   FLAG {
            $entryFlagEnum.add($FLAG.getText()); 
        })? (FLAG_OR (FLAG {
            $entryFlagEnum.add($FLAG.getText());
        })?)*;

// "desc:<text>" - description; can repeat to build up multiple lines.
desc
        returns[String descStr]
        @init { StringBuilder sb = new StringBuilder(); }
        @after { $descStr = sb.toString(); }
        :   (DESC STRING { sb.append($STRING.getText()); })+
        ;

// "label:<text>" - the label shown for this element.
label
        returns[String labelStr]
        :   LABEL STRING { $labelStr = $STRING.getText(); }
        ;

// "label5:<text>" - a 5-character abbreviated label override.
label5
        returns[String label5Str]
        :   LABEL5 STRING { $label5Str = $STRING.getText(); }
        ;

// "label2:<text>" - a 2-character abbreviated label override. See top-of-
// file difference 2 for the label numbers C has and this does not.
label2
        returns[String label2Str]
        :   LABEL2 STRING { $label2Str = $STRING.getText(); }
        ;

// "template:<text>" - the entry supplying default values for this entry's
// unset fields: one from ui_entry_base.txt, or an earlier one in this file.
template
        returns[String uiEntryBase]
        :   TEMPLATE STRING {
                $uiEntryBase = $STRING.getText();
        };

// One full entry record: name, then template/labels/categories/parameter/
// renderer/combine/priority/categories(again)/flags/desc, all optional and
// in this fixed relative order (see top-of-file comment re: the two
// category slots).
uiEntry
        returns[UIEntryParseRecord entry]
        @init{
            int             line            = 0;
            String          nameInit        = "";
            String          templateInit    = "";
            String          labelInit       = "";
            String          label5Init      = "";
            String          label2Init      = "";
            List<String>    categoryInit1   = new ArrayList<>();
            String          parameterInit   = "";
            List<String>    categoryInit2   = new ArrayList<>();
            String          rendererInit    = "";
            String          combinerInit    = "";
            String          priorityInit    = "";
            List<String>    flagInit        = new ArrayList<>();
            String          descInit        = "";
        }
        @after {
            $entry = new UIEntryParseRecord(nameInit, templateInit, labelInit,
            label5Init, label2Init, categoryInit1, parameterInit, rendererInit, combinerInit,
            priorityInit, categoryInit2, flagInit, descInit, line);
        }
        :   name { nameInit = $name.nameStr;
                   line = $start.getLine(); }
            (template { templateInit = $template.uiEntryBase; })?
            (label { labelInit = $label.labelStr; })?
            (label5 { label5Init = $label5.label5Str; })?
            (label2 { label2Init = $label2.label2Str; })?
            (category { categoryInit1.addAll($category.categoryStr); })?
            (parameter { parameterInit = $parameter.isElement; })?
            (renderer { rendererInit = $renderer.uiEntryRenderer; })?
            (combine { combinerInit = $combine.combiner; })?
            (priority { priorityInit = $priority.word; })*
            (category {categoryInit2.addAll($category.categoryStr); })?
            (flags { flagInit = $flags.entryFlagEnum; })?
            (desc { descInit = descInit + $desc.descStr; })?
        ;

// Top-level rule: the whole file is zero or more entry records.
file
        returns[List<UIEntryParseRecord> entries]
        @init {
            $entries = new ArrayList<>();
        }
        :   (uiEntry { $entries.add($uiEntry.entry); })*
            EOF
        ;