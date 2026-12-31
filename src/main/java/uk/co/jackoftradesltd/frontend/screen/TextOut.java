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

package uk.co.jackoftradesltd.frontend.screen;

import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.channel.utils.StringUtils;
import uk.co.jackoftradesltd.frontend.screen.hooks.TextOutHook;

/**
 * Formats and colours text before handing it to a {@link TextOutHook} sink, the Java port of
 * the C original's {@code text_out}, {@code text_out_c} and {@code text_out_e}
 * ({@code z-textblock.c}), and of the {@code next_section} helper the last of them uses.
 *
 * <p>C writes through one global function pointer, {@code text_out_hook}, which it re-points at
 * {@code text_out_to_screen} or {@code text_out_to_file} as the destination changes. Here each
 * {@code TextOut} is given its own {@link TextOutHook} when it is made. Wrapping and indenting,
 * which C does inside those two writers, belong to the hook and not to this class.
 *
 * <p>All three output methods first format the text and cut it to fit a 1024-byte buffer, as C
 * does, and then write to the hook. {@link #textOut} and {@link #textOutC} write the whole text
 * once, in one colour; {@link #textOutE} splits it at {@code {colour}...{/}} markup and writes
 * each piece in its own colour. The format string is a Java one, read by {@link String#format},
 * so a conversion that only C knows, such as {@code %lu}, throws.
 *
 * <p>Class TextOut coded on 260910, commented in full on 261231, updated on 261229 to give the
 * limit in bytes.
 *
 * @author Rowan Crowther
 */
public class TextOut {
    /**
     * The terminal this instance is attached to. C has no such field: its writers draw on the
     * global {@code Term}. No method here reads it, and all output goes through
     * {@link #textOutHook}.
     *
     * <p>Field term coded on 260910, commented in full on 261231.
     */
    private Term term;

    /**
     * The sink formatted, coloured text is written to, the Java port of C's
     * {@code text_out_hook} function pointer ({@code z-textblock.c}). C has one for the whole
     * game; here each instance holds its own, set by the constructor.
     *
     * <p>Field textOutHook coded on 260910, commented in full on 261231.
     */
    private TextOutHook textOutHook;

    /**
     * Attaches the output to a terminal and a sink. The sink is fixed for the life of the instance,
     * where C re-points one global {@code text_out_hook} as the destination changes.
     *
     * <p>Constructor TextOut coded on 260910, commented in full on 261231.
     *
     * @param term        the terminal this output is attached to
     * @param textOutHook the sink to write formatted, coloured text to
     */
    public TextOut(Term term, TextOutHook textOutHook) {
        this.term = term;
        this.textOutHook = textOutHook;
    }

    /**
     * Format {@code fmt} with {@code args} and write it in {@link ColourEnum#COLOUR_WHITE}, the
     * Java port of the C original's {@code text_out} ({@code z-textblock.c}). The formatting, the
     * cut to 1023 bytes and the single call to the hook are those of {@link #textOutC}. Colour
     * markup is not read, so {@code {red}} is written as it stands.
     *
     * <p>Function textOut coded on 260910, commented in full on 261231.
     *
     * @param fmt  the format string
     * @param args the objects to format {@code fmt} with
     */
    public void textOut(String fmt, Object... args) {
        textOutC(ColourEnum.COLOUR_WHITE, fmt, args);
    }

    /**
     * Format {@code fmt} with {@code args} and write it in {@code colour} to
     * {@link #textOutHook}, the Java port of the C original's {@code text_out_c}
     * ({@code z-textblock.c}). C formats into a fixed {@code char buf[1024]} via
     * {@code vstrnfmt(buf, sizeof(buf), fmt, vp)}, which leaves output shorter than the buffer
     * untouched and truncates only text that would overrun it, to 1023 bytes; this calls
     * {@link StringUtils#vstrnfmt(String, int, Object...)} with the same 1024 bound to match. An
     * accented letter takes two bytes or more, so text with accents holds fewer characters. Where
     * the cut falls inside such a letter it is dropped whole, and C keeps its first bytes; see
     * {@code docs/Accepted_Deviations.md}.
     *
     * <p>Colour markup is not read. An empty result is still written, as one call with an empty
     * string.
     *
     * <p>Function textOutC coded on 260910, commented in full on 261231, updated on 261229 to give
     * the limit in bytes.
     *
     * @param colour the colour to write {@code fmt} in
     * @param fmt    the format string
     * @param args   the objects to format {@code fmt} with
     */
    public void textOutC(ColourEnum colour, String fmt, Object... args) {
        String buf = StringUtils.vstrnfmt(fmt, 1024, args);
        textOutHook.output(colour, buf);
    }

    /**
     * Format {@code fmt} with {@code args} and write it to {@link #textOutHook} one tagged
     * section at a time, the Java port of the C original's {@code text_out_e}
     * ({@code z-textblock.c}). Like {@link #textOutC}, C formats into a fixed
     * {@code char buf[1024]} via {@code vstrnfmt(buf, sizeof(buf), fmt, vp)}; this calls
     * {@link StringUtils#vstrnfmt(String, int, Object...)} with the same 1024 bound to match.
     *
     * <p>C then walks the buffer with repeated calls to {@code next_section}, starting from
     * {@code start = buf}, printing each section it returns in the colour named by that
     * section's tag (or {@code COLOUR_WHITE} if the section is untagged, or its tag doesn't
     * name a real colour), and re-entering the loop from the {@code end} that call produced,
     * until {@code next_section} reports nothing left. This mirrors that shape with
     * {@link #nextSection}: {@code start} is seeded with the freshly formatted {@code buf},
     * each {@link SectionDetails} in turn supplies the colour (via
     * {@link ColourEnum#lookup(String)}, falling back to {@link ColourEnum#COLOUR_WHITE}
     * for an empty, one-character or unrecognized tag) and text for one {@link #textOutHook} call,
     * and the loop re-enters on {@link SectionDetails#next} until {@link SectionDetails#found} is
     * {@code false}.
     *
     * <p>C looks every tag up by name only, with {@code color_text_to_attr()} ({@code z-color.c}).
     * No colour has a one-character name, so a tag such as <code>{r}</code>, or one holding a single
     * space, is white. {@link ColourEnum#lookup(String)} would read that character as an index code,
     * so a one-character tag never reaches it. A longer name is matched whatever its case, and
     * must match in full. A tag holds only letters and whitespace, so {@code Magenta-Pink}, with
     * its hyphen, cannot be named: the whole markup prints as plain text.
     *
     * <p>The markup is read after the text is formatted and cut, so a tag inside an argument is
     * obeyed, and a long text that loses its {@code {/}} to the cut prints in white with the
     * opening tag showing. An empty result makes no call to the hook at all, unlike
     * {@link #textOutC}.
     *
     * <p>Two tags differ from C. Both are accepted, and are recorded in
     * {@code docs/Accepted_Deviations.md}:
     * <ul>
     *     <li>An empty tag, <code>{}</code>: C matches the empty name of {@code color_table} row 28
     *     and prints in {@link ColourEnum#COLOUR_SHADE}. This prints white, as
     *     {@link SectionDetails#tag} uses the empty string for "no tag", so no colour is looked
     *     up.</li>
     *     <li>A tag of 16 characters or more: C fails an {@code assert} and stops the game. This
     *     prints white, as for any other tag that names no colour.</li>
     * </ul>
     *
     * <p>Function textOutE coded on 260910, commented in full on 261231, updated on 261224 for the
     * tags that differ from C, and on 261231 for one-character tags, the accepted deviations and the
     * return of {@code COLOUR_SHADE}.
     *
     * @param fmt  the format string
     * @param args the objects to format {@code fmt} with
     */
    public void textOutE(String fmt, Object... args) {
        // format the string and cut it to fit C's 1024-byte buffer
        String buf = StringUtils.vstrnfmt(fmt, 1024, args);

        String start = buf;
        SectionDetails currentSection = nextSection(start, 0);
        while (currentSection.found) {
            ColourEnum colourAttr = ColourEnum.COLOUR_WHITE;
            String smallBuf = currentSection.text();
            String tag = currentSection.tag();
            String next = currentSection.next();

            if (!tag.isEmpty()) {
                // C looks tags up by name only; lookup() would read one character as an index code
                if (tag.length() == 1)
                    colourAttr = ColourEnum.COLOUR_WHITE;
                else
                    colourAttr = ColourEnum.lookup(tag);
            }
            
            if (colourAttr == null)
                colourAttr = ColourEnum.COLOUR_WHITE;

            textOutHook.output(colourAttr, smallBuf);

            start = next;

            currentSection = nextSection(start, 0);
        }
    }

    /**
     * Finds the next printable section of {@code source}, starting at {@code init} and splitting
     * off any {@code {tagName}...{/}} markup, the Java port of the C original's
     * {@code next_section} ({@code z-textblock.c}). C hands its result back through
     * out-parameters ({@code text}/{@code len}/{@code tag}/{@code taglen}/{@code end}); this
     * returns one {@link SectionDetails} record for each call.
     *
     * <p>A tag is an opening brace, then ASCII letters and whitespace (or nothing), then a closing
     * brace. It counts only if a {@code {/}} follows it somewhere.
     * <ul>
     *     <li>A tag at the start of the text: the section runs to the first {@code {/}} after it,
     *     {@link SectionDetails#tag} holds the name, and {@link SectionDetails#next} is what
     *     follows the {@code {/}}. Tags do not nest, so a second opening tag before that
     *     {@code {/}} is part of the text.</li>
     *     <li>A tag further in: the section is the plain text before it, and
     *     {@link SectionDetails#next} starts at its opening brace, so the following call reads it
     *     again.</li>
     * </ul>
     *
     * <p>The whole of the text comes back untagged, with {@link SectionDetails#next} empty, when
     * the first tag has no {@code {/}} after it, when an opening brace is followed by nothing but
     * letters and whitespace to the end, and when no tag is found at all.
     *
     * <p>A brace followed by anything else is not a tag. The scan steps past that one brace and
     * goes on, so a later tag is still found. A {@code {/}} with no tag before it is such a brace,
     * and stays in the plain text.
     *
     * <p>Function nextSection coded on 260910, commented in full on 261231, updated on 261231 when
     * the unused {@code end} parameter was removed.
     *
     * @param source the text to scan; {@link #textOutE} passes what is left of the formatted string
     * @param init   the offset into {@code source} to start at; {@link #textOutE} always passes 0,
     *               as C's {@code text_out_e} does
     * @return the next section; {@link SectionDetails#found} is {@code false} only when there is
     * nothing from {@code init} onwards
     * @throws IndexOutOfBoundsException if {@code init} is negative or past the end of
     *                                   {@code source}
     */
    private SectionDetails nextSection(String source, int init) {
        String tag = "";
        String text = source.substring(init);

        if (text.isEmpty())
            return new SectionDetails(false, text, tag, text);

        // Does a '{' exist here at all?
        int scanPosition = text.indexOf('{');
        int lastOpenBrace = scanPosition;

        while (scanPosition > -1 && scanPosition <= text.length()) {
            scanPosition++;
            if (scanPosition >= text.length())
                return new SectionDetails(true, text, tag, "");
            char character = text.charAt(scanPosition);

            // Loop through normal characters
            while (StringUtils.isAlpha(character) || StringUtils.isSpace(character)) {
                scanPosition++;
                if (scanPosition >= text.length()) {
                    // Tag runs out before closing brace, return up to the end of the line
                    return new SectionDetails(true, text, tag, "");
                }

                character = text.charAt(scanPosition);
            }

            if (character == '}') {
                // Check for a closing tag
                boolean close = text.substring(scanPosition + 1).contains("{/}");

                if (close) {
                    // There is a closing tag - it's valid
                    String end;
                    if (lastOpenBrace == 0) {
                        // The tag is at the start of the fragment
                        tag = text.substring(lastOpenBrace + 1, scanPosition - lastOpenBrace);
                        end = text.substring(text.indexOf("{/}") + 3);
                        text = text.substring(scanPosition + 1, text.indexOf("{/}"));
                        return new SectionDetails(true, text, tag, end);
                    } else {
                        // Return the chunk up to this point
                        tag = "";
                        end = text.substring(lastOpenBrace);
                        return new SectionDetails(true, text.substring(0, lastOpenBrace), tag, end);
                    }
                } else {
                    // No closing tag - the entire rest of the string is one
                    // chunk of text
                    return new SectionDetails(true, text, tag, "");
                }
            } else {
                // Invalid tag: carry on from just past its '{'. Without the + 1 the search below
                // finds the same '{' again and never ends
                scanPosition = lastOpenBrace + 1;
            }

            scanPosition = text.indexOf('{', scanPosition);
            lastOpenBrace = scanPosition;
        }

        // Fell off the end of the string
        return new SectionDetails(true, text, tag, "");
    }

    /**
     * One section of text found by {@link #nextSection}. It carries what C's {@code next_section}
     * ({@code z-textblock.c}) writes through five out-parameters: {@code text}, {@code len},
     * {@code tag}, {@code taglen} and {@code end}.
     *
     * <p>Record SectionDetails coded on 260910, commented in full on 261231.
     *
     * @param found whether a section was found; {@code false} only when there was nothing left to
     *              scan
     * @param text  the text to print, C's {@code text} and {@code len}. A tagged section has its
     *              own tag and {@code {/}} removed; an untagged one can still hold braces
     * @param tag   the name between the braces of the tag that opened this section, C's
     *              {@code tag} and {@code taglen}. The empty string stands for C's {@code NULL},
     *              so an untagged section and an empty <code>{}</code> tag look the same
     * @param next  what is left to scan, C's {@code end} pointer held as the substring it would
     *              point to
     */
    private record SectionDetails(boolean found, String text, String tag, String next) {
    }
}