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

import org.junit.jupiter.api.Test;
import uk.co.jackoftradesltd.channel.colour.ColourEnum;
import uk.co.jackoftradesltd.frontend.screen.hooks.TextOutHook;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link TextOut#textOutE}, checked against C's {@code text_out_e} ({@code [C] src/z-textblock.c}).
 * Every expected value below is derived from reading that C function and {@code next_section}
 * directly, not from the Java port, so a test passing only proves the port matches the original -
 * not that the port is internally consistent.
 *
 * <p>Unlike {@link TextOut#textOutC}, which always makes exactly one {@code text_out_hook} call,
 * {@code text_out_e} calls it once per section {@code next_section} finds, so
 * {@link RecordingTextOutHook} records every call in order rather than just the last one.
 *
 * @author Rowan Crowther
 */
class TextOutETest {

    private final RecordingTextOutHook hook = new RecordingTextOutHook();
    private final TextOut textOut = new TextOut(null, hook);

    /**
     * Plain text with no {@code {}} tags at all is one untagged section - C's
     * {@code next_section} default fallthrough - written once in {@code COLOUR_WHITE}.
     */
    @Test
    void plainTextWithNoTagsIsOneWhiteCall() {
        textOut.textOutE("Hello, %s!", "world");

        assertEquals(List.of(new Call(ColourEnum.COLOUR_WHITE, "Hello, world!")), hook.calls);
    }

    /**
     * A well-formed {@code {tag}...{/}} at the very start of the buffer is one section, in
     * the tag's colour - regression coverage for a fix to the first line of the scan in
     * {@link TextOut#textOutE}: before it, {@code start} began as {@code ""} instead of {@code buf}, so {@code textOutE} never
     * reached the loop body and made no hook calls at all.
     */
    @Test
    void aTagAtTheStartIsWrittenInThatColour() {
        textOut.textOutE("{red}ouch{/}");

        assertEquals(List.of(new Call(ColourEnum.COLOUR_RED, "ouch")), hook.calls);
    }

    /**
     * Plain text, a tagged section, then more plain text: C's loop produces three separate
     * {@code text_out_hook} calls in order - the untagged prefix and suffix in white, the
     * tagged middle in its own colour.
     */
    @Test
    void textAroundATagIsSplitIntoThreeCalls() {
        textOut.textOutE("abc {red}def{/} ghi");

        assertEquals(List.of(
                new Call(ColourEnum.COLOUR_WHITE, "abc "),
                new Call(ColourEnum.COLOUR_RED, "def"),
                new Call(ColourEnum.COLOUR_WHITE, " ghi")), hook.calls);
    }

    /**
     * Two adjacent tagged sections with nothing between them produce two hook calls, each in
     * its own colour - C's loop re-enters {@code next_section} from {@code end} until it runs
     * out of buffer, with no untagged call forced in between.
     */
    @Test
    void twoAdjacentTagsProduceTwoCalls() {
        textOut.textOutE("{red}A{/}{blue}B{/}");

        assertEquals(List.of(
                new Call(ColourEnum.COLOUR_RED, "A"),
                new Call(ColourEnum.COLOUR_BLUE, "B")), hook.calls);
    }

    /**
     * A tag name that doesn't name a real colour: C's {@code color_text_to_attr} itself
     * answers {@code COLOUR_WHITE} for a miss, so the section is printed in white.
     */
    @Test
    void anUnrecognisedTagNameFallsBackToWhite() {
        textOut.textOutE("{zzz}text{/}");

        assertEquals(List.of(new Call(ColourEnum.COLOUR_WHITE, "text")), hook.calls);
    }

    /**
     * C looks a tag up by name only, and no colour is named "r", so {@code color_text_to_attr}
     * answers white. {@code ColourEnum.lookup} would read the one character as Red's index code.
     */
    @Test
    void aOneLetterTagIsWhite() {
        textOut.textOutE("{r}text{/}");

        assertEquals(List.of(new Call(ColourEnum.COLOUR_WHITE, "text")), hook.calls);
    }

    /**
     * {@code next_section} accepts a space in a tag, and no colour is named " ", so C prints
     * white. {@code ColourEnum.lookup} would answer Dark for a space.
     */
    @Test
    void aOneSpaceTagIsWhite() {
        textOut.textOutE("{ }text{/}");

        assertEquals(List.of(new Call(ColourEnum.COLOUR_WHITE, "text")), hook.calls);
    }

    /**
     * An empty tag matches the empty name of {@code color_table} row 28, so C prints in
     * {@link ColourEnum#COLOUR_SHADE}. Here an empty tag means "no tag", and white is an accepted
     * deviation: see {@code docs/Accepted_Deviations.md}, section "Coloured text".
     */
    @Test
    void anEmptyTagIsWhiteHereWhereCUsesShade() {
        textOut.textOutE("{}text{/}");

        assertEquals(List.of(new Call(ColourEnum.COLOUR_WHITE, "text")), hook.calls);
    }

    /**
     * C copies the tag into a {@code char tagbuffer[16]} after {@code assert(taglen < 16)}, so a
     * tag of 16 letters stops the game. White is an accepted deviation: see
     * {@code docs/Accepted_Deviations.md}, section "Coloured text".
     */
    @Test
    void aTagOfSixteenLettersIsWhiteHereWhereCCrashes() {
        textOut.textOutE("{abcdefghijklmnop}text{/}");

        assertEquals(List.of(new Call(ColourEnum.COLOUR_WHITE, "text")), hook.calls);
    }

    /**
     * A tag with nothing between it and its {@code {/}}: {@code next_section} finds a section of
     * length zero and still returns true, so C makes one {@code text_out_hook} call, in the tag's
     * colour, with an empty string.
     */
    @Test
    void aTagAroundNothingStillMakesOneCall() {
        textOut.textOutE("{red}{/}");

        assertEquals(List.of(new Call(ColourEnum.COLOUR_RED, "")), hook.calls);
    }

    /**
     * A {@code {tag}} with no matching {@code {/}} anywhere in the rest of the buffer: C's
     * {@code close == NULL} branch in {@code next_section} treats the entire remainder - brace
     * and all - as one untagged lump, written in white.
     */
    @Test
    void anUnclosedTagIsOneWholeUntaggedCall() {
        textOut.textOutE("{red}text with no closing tag");

        assertEquals(List.of(new Call(ColourEnum.COLOUR_WHITE, "{red}text with no closing tag")), hook.calls);
    }

    /**
     * A formatted string well past the 1024-byte buffer is truncated to 1023 characters by
     * {@code vstrnfmt} before {@code next_section} ever sees it, the same bound
     * {@link TextOut#textOutC} is held to - and, with no braces in the input, still comes out
     * as a single white call.
     */
    @Test
    void aStringOverTheBufferLimitIsTruncatedBeforeSplitting() {
        String input = "A".repeat(2000);

        textOut.textOutE("%s", input);

        assertEquals(1, hook.calls.size());
        assertEquals(ColourEnum.COLOUR_WHITE, hook.calls.get(0).colour());
        assertEquals(1023, hook.calls.get(0).string().length());
        assertEquals(input.substring(0, 1023), hook.calls.get(0).string());
    }

    /**
     * {@code next_section} returns false for an empty buffer, so {@code text_out_e} never reaches
     * {@code text_out_hook}, unlike {@code text_out_c}.
     */
    @Test
    void anEmptyStringMakesNoCall() {
        textOut.textOutE("");

        assertEquals(List.of(), hook.calls);
    }

    /**
     * {@code color_text_to_attr} compares with {@code my_stricmp}, so case does not matter.
     */
    @Test
    void aColourNameIsMatchedWhateverItsCase() {
        textOut.textOutE("{LIGHT GREEN}a{/}{rEd}b{/}");

        assertEquals(List.of(
                new Call(ColourEnum.COLOUR_LIGHT_GREEN, "a"),
                new Call(ColourEnum.COLOUR_RED, "b")), hook.calls);
    }

    /**
     * The whole tag is compared, spaces included, so a space beside a colour name leaves it
     * unknown and white.
     */
    @Test
    void aSpaceBesideAColourNameMakesItUnknown() {
        textOut.textOutE("{red }a{/}{ red}b{/}");

        assertEquals(List.of(
                new Call(ColourEnum.COLOUR_WHITE, "a"),
                new Call(ColourEnum.COLOUR_WHITE, "b")), hook.calls);
    }

    /**
     * Every name in {@code color_table} ({@code [C] src/z-color.c}) made only of letters and spaces
     * gives its own row number. The names are listed here in the order of that table.
     */
    @Test
    void everyColourNameGivesItsRowInCsTable() {
        List<String> names = List.of("Dark", "White", "Slate", "Orange", "Red", "Green", "Blue", "Umber",
                "Light Dark", "Light Slate", "Light Purple", "Yellow", "Light Red", "Light Green", "Light Blue",
                "Light Umber", "Purple", "Violet", "Teal", "Mud", "Light Yellow", "Magenta-Pink", "Light Teal",
                "Light Violet", "Light Pink", "Mustard", "Blue Slate", "Deep Light Blue");

        for (int row = 0; row < names.size(); row++) {
            String name = names.get(row);
            if (name.contains("-")) continue; // not a tag at all: see aHyphenatedColourNameIsNotATag

            hook.calls.clear();
            textOut.textOutE("{%s}x{/}", name);

            assertEquals(1, hook.calls.size(), name);
            assertEquals(row, hook.calls.get(0).colour().ordinal(), name);
        }
    }

    /**
     * The hyphen is neither a letter nor a space, so {@code next_section} does not take
     * {@code {magenta-pink}} as a tag, and the markup is printed as it stands.
     */
    @Test
    void aHyphenatedColourNameIsNotATag() {
        textOut.textOutE("{magenta-pink}a{/}");

        assertEquals(List.of(new Call(ColourEnum.COLOUR_WHITE, "{magenta-pink}a{/}")), hook.calls);
    }

    /**
     * {@code strstr} finds the first {@code {/}}, so a tag inside a tag is text, and the second
     * {@code {/}} is left over as plain text.
     */
    @Test
    void tagsDoNotNest() {
        textOut.textOutE("{red}a{blue}b{/}c{/}");

        assertEquals(List.of(
                new Call(ColourEnum.COLOUR_RED, "a{blue}b"),
                new Call(ColourEnum.COLOUR_WHITE, "c{/}")), hook.calls);
    }

    /**
     * The tags are read from the formatted buffer, so markup passed in an argument is obeyed.
     */
    @Test
    void markupInAnArgumentIsObeyed() {
        textOut.textOutE("a %s c", "{red}b{/}");

        assertEquals(List.of(
                new Call(ColourEnum.COLOUR_WHITE, "a "),
                new Call(ColourEnum.COLOUR_RED, "b"),
                new Call(ColourEnum.COLOUR_WHITE, " c")), hook.calls);
    }

    /**
     * {@code {red}}, 1015 letters and {@code {/}} make 1023 bytes, which is the most the buffer
     * holds, so the closing tag survives.
     */
    @Test
    void aTaggedTextThatJustFitsKeepsItsColour() {
        textOut.textOutE("{red}%s{/}", "A".repeat(1015));

        assertEquals(List.of(new Call(ColourEnum.COLOUR_RED, "A".repeat(1015))), hook.calls);
    }

    /**
     * One letter more and the cut takes the last brace of {@code {/}}. With no closing tag left,
     * the whole buffer is one white section, markup and all.
     */
    @Test
    void aTaggedTextOneByteTooLongLosesItsColour() {
        textOut.textOutE("{red}%s{/}", "A".repeat(1016));

        assertEquals(List.of(new Call(ColourEnum.COLOUR_WHITE, "{red}" + "A".repeat(1016) + "{/")), hook.calls);
    }

    private record Call(ColourEnum colour, String string) {
    }

    private static class RecordingTextOutHook implements TextOutHook {
        private final List<Call> calls = new ArrayList<>();

        @Override
        public void output(ColourEnum attribute, String string) {
            calls.add(new Call(attribute, string));
        }

        @Override
        public void out(ColourEnum colour, String toFormat, Object... objects) {
            throw new AssertionError("TextOut never calls TextOutHook.out(ColourEnum, String, Object...)");
        }

        @Override
        public void out(String toFormat, Object... objects) {
            throw new AssertionError("TextOut never calls TextOutHook.out(String, Object...)");
        }
    }
}
