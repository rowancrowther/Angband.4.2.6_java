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

package uk.co.jackoftradesltd.channel.utils;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Static string-manipulation helpers ported from the original C source's string
 * utilities ({@code src/z-util.c} / {@code src/z-form.c}). Because the C game
 * works with raw {@code char *} buffers it needs explicit helpers for
 * formatting, length-bounded copies/concatenation, prefix/suffix tests,
 * case-insensitive comparison, pluralization and so on; these methods provide
 * the same behaviour over Java {@link String}s so ported code can keep its
 * original shapes. Abstract because it is a pure utility holder.
 *
 * @author Rowan Crowther
 */
public abstract class StringUtils {
    /**
     * Shared logger (reserved for diagnostics in this utility holder).
     */
    private final static Logger logger = LogManager.getLogger();
    /**
     * The running program's name, mirroring the C global {@code argv0}; used in
     * messages that need to identify the executable.
     */
    public static String programmeName;

    /**
     * concatenate a string with a formated string
     * @param string The string to put at the front of the concatenated string
     * @param format The string to format and put at the end of the concatenated string
     * @param objects The objects to use to create the formatted string from format
     * @return A string consisting of string followed by format which has been formatted
     *         with the objects passed in.
     */
    @Contract(pure = true)
    @CheckReturnValue
    public static @NotNull String strnfcat(@NotNull String string, @NotNull String format, Object... objects) {
        return string + String.format(format, objects);
    }

    /**
     * Create a formatted string which is max characters long
     * @param max the length of the resultant string
     * @param format the string to format
     * @param objects the objects to use to format the string
     * @return A formatted string of length max
     */
    @Contract(pure = true)
    @CheckReturnValue
    public static @NotNull String vstrnfmt(int max, @NotNull String format, Object... objects) {
        String string = String.format(format, objects);

        int length = Math.min(string.length(), max - 1);

        return string.substring(0, length);
    }

    /**
     * Create a standard formatted string and return it with no size limit
     * @param stringToFormat The string to format
     * @param objects The objects to format the string with
     * @return A formatted string
     */
    @CheckReturnValue
    @Contract(pure = true)
    public static @NotNull String vformat(@NotNull String stringToFormat, Object... objects) {
        return String.format(stringToFormat, objects);
    }

    /**
     * Return a substring of a formatted string from 0 to max - 1
     * @param stringToFormat The string to format
     * @param max The length of the return value
     * @param objects The objects to use in formatting the string
     * @return A formatted string of size max
     */
    @Contract(pure = true)
    @CheckReturnValue
    public static @NotNull String strnfmt(@NotNull String stringToFormat, int max, Object... objects) {
        return String.format(stringToFormat, objects).substring(0, max - 1);
    }

    /**
     * Format a string with a set of objects
     * @param format The string to format
     * @param objects The objects used to format that string
     * @return A formatted string
     */
    @CheckReturnValue
    @Contract(pure = true)
    public static @NotNull String format(@NotNull String format, Object... objects) {
        return String.format(format, objects);
    }

    /**
     * Pluralize a verb based on the number of them
     * @param number The number of items we are pluralizing
     * @return nothing in number is one, the string "s" if it is more than that
     */
    @CheckReturnValue
    @Contract(pure = true)
    public static @NotNull String plural(int number) {
        return (number == 1) ? "" : "s";
    }

    /**
     * Get the singular or plural of a word based on the number of items
     * we are dealing with
     * @param number The number of items we are dealing with
     * @param singular The result if it is a single item we are dealing with
     * @param plural The result if it is more than one item we are dealing with
     * @return singular if there is only one item (number == 1), plural otherwise
     */
    @CheckReturnValue
    @Contract(pure = true)
    public static String verbAgreement(int number, @NotNull String singular, @NotNull String plural) {
        return (number == 1) ? singular : plural;
    }

    /**
     * Perform a substring of the first number characters of string
     * @param string the string to substring
     * @param number the number of characters to return
     * @return THe first number characters of string
     */
    @CheckReturnValue
    @Contract(pure = true)
    public static @NotNull String clipTo(@NotNull String string, int number) {
        return string.substring(0, number);
    }

    /**
     * Determine whether two strings are equal
     * @param s one of the strings to determine if it is equal to the other (t)
     * @param t one of the strings to determine if it is equal to the other (s)
     * @return true if s.equals(t), false otherwise
     */
    @Contract(pure = true)
    @CheckReturnValue
    public static boolean streq(@NotNull String s, @NotNull String t) {
        return s.equals(t);
    }

    /**
     * Determines if a character is printable or not return a character
     * @param c The character we are testing
     * @return the character if it is printable, '\0' if it is not
     */
    @Contract(pure = true)
    @CheckReturnValue
    public static char isPrint(char c) {
        String s = String.valueOf(c);
        String stripped = s.replaceAll("[^\\x20-\\x7E]", "");
        return !stripped.isEmpty()
                ? stripped.charAt(0)
                : '\0';
    }

    /**
     * Returns whether a particular string contains a given character
     * @param string The string to search
     * @param ch The character to look for
     * @return true if it is found in the string, false otherwise
     */
    @CheckReturnValue
    @Contract(pure = true)
    public static boolean textSchr(@NotNull String string, char ch) {
        return string.indexOf(ch) >= 0;
    }

    /**
     * Util to return the length of a string
     * TODO: Change all of these to string.length() as we find them.
     * @param string The string we are looking at
     * @return The number of characters in this string
     */
    @CheckReturnValue
    @Contract(pure = true)
    public static int stringLength(@NotNull String string) {
        return string.length();
    }

    /**
     * Compare two strings case insensitively
     * @param string1 The first string to compare
     * @param string2 The second string to compare
     * @return -1 if string1 is before string2 alphabetically ignoring case<br>
     *          1 if string1 is after string2 alphabetically ignoring case<br>
     *          0 if they are identical ignoring case
     */
    @CheckReturnValue
    @Contract(pure = true)
    public static int strICmp(@NotNull String string1, @NotNull String string2) {
        return string1.compareToIgnoreCase(string2);
    }

    /**
     * Compare the first n characters case insensitively of two different strings
     * @param string1 The first string
     * @param string2 The second string
     * @param n The number of characters to compare
     * @return -1 if string1's first n characters are before string2's first n characters alphabetically ignoring case<br>
     *          1 if string1's first n characters are after string2's first n characters alphabetically ignoring case<br>
     *          0 if the first n characters of both strings are identical ignoring case
     */
    @CheckReturnValue
    @Contract(pure = true)
    public static int strNICmp(@NotNull String string1, @NotNull String string2, int n) {
        int strLen = Math.min(string1.length(), string2.length());
        int maxLength = Math.min(strLen, n);
        String a = string1.substring(0, maxLength);
        String b = string2.substring(0, maxLength);

        return strICmp(a, b);
    }

    /**
     * Search a given string for a substring, and return the substring and all subsequent characters from the search
     * string. This comparison is case-insensitive.
     * @param toSearch The string to search through
     * @param toFind The string to search for
     * @return If the string toFind is found in the string toSearch, then the return the substring of toSearch starting
     * at the first point the toFind string is found, otherwise return the toFind string.
     */
    @CheckReturnValue
    @Contract(pure = true)
    public static @NotNull String strIStr(@NotNull String toSearch, @NotNull String toFind) {
        int foundAt = toSearch.toLowerCase().indexOf(toFind.toLowerCase());
        return foundAt == -1 ? toFind : toSearch.substring(foundAt);
    }

    /**
     * Copy a source string of size length to a target string, and then return that target string
     * @param source The source string to copy
     * @param length The number of characters to copy
     * @return A string of length length consisting of the first length characters of the source string.
     */
    @CheckReturnValue
    @Contract(pure = true)
    public static @NotNull String strCpy(@NotNull String source, int length) {
        if (length < 0) return "";
        int size = Math.min(length, source.length());

        return source.substring(0, size);
    }

    /**
     * Concatenates two strings together and returns the resultant concatenated string of a specified size.
     * @param toConcatenateTo The first string to concatenate
     * @param source The second string to concatenate
     * @param size The length of the returned string
     * @return A substring of length size of the concatenation of the two strings
     */
    @Contract(pure = true)
    @CheckReturnValue
    public static @NotNull String strCat(@NotNull String toConcatenateTo, @NotNull String source, int size) {
        if (size < 0) return "";
        String result = toConcatenateTo + source;
        int length = Math.min(size, result.length());
        return result.substring(0, length);
    }

    /**
     * Return a string with a capitalized first character
     * @param toCapitalize The string to capitalize
     * @return The incoming string with a capital first letter
     */
    @CheckReturnValue
    @Contract(pure = true)
    public static @NotNull String strCap(@NotNull String toCapitalize) {
        return toCapitalize.isEmpty() ? "" : Character.toUpperCase(toCapitalize.charAt(0)) + toCapitalize.substring(1);
    }

    /**
     * Determines whether a string has a particular suffix.
     * @param string The string to check
     * @param suffix The suffix to check the string for
     * @return true if the suffix is the end of the string, false otherwise. Note, if the length of the string is less
     * than the length of the suffix or the string is empty then false will be returned; if the suffix is empty then
     * true will be returned.
     */
    @CheckReturnValue
    @Contract(pure = true)
    public static boolean suffix(@NotNull String string, @NotNull String suffix) {
        if (string.length() < suffix.length()) return false;
        if (string.isEmpty()) return false;
        if (suffix.isEmpty()) return true;
        return (suffix.equals(string.substring(string.length() - suffix.length())));
    }

    /**
     * Determines whether a string has a particular suffix case-insensitive.
     * @param string The string to check
     * @param suffix The suffix to check the string for
     * @return true if the suffix is the end of the string case-insensitive, false otherwise. Note, if the length of the
     * string is less than the length of the suffix or the string is empty then false will be returned; if the suffix is
     * empty then true will be returned.
     */
    @CheckReturnValue
    @Contract(pure = true)
    public static boolean suffixI(@NotNull String string, @NotNull String suffix) {
        if (suffix.isEmpty()) return true;
        return suffix(string.toUpperCase(), suffix.toUpperCase());
    }

    /**
     * Determines whether a string is a prefix of another string
     * @param string The string to see if prefix is a prefix of
     * @param prefix The potential prefix
     * @return True if prefix is a prefix of string, false otherwise
     */
    @CheckReturnValue
    @Contract(pure = true)
    public static boolean prefix(@NotNull String string, @NotNull String prefix) {
        if (prefix.length() > string.length()) return false;
        return (prefix.equals(string.substring(0, prefix.length())));
    }

    /**
     * Determines whether a string is a prefix of another string case insensitive
     * @param string The string to see if prefix is a prefix of
     * @param prefix The potential prefix
     * @return True if prefix is a prefix of string, false otherwise
     */
    @CheckReturnValue
    @Contract(pure = true)
    public static boolean prefixI(@NotNull String string, @NotNull String prefix) {
        return prefix(string.toUpperCase(), prefix.toUpperCase());
    }

  /**
   * Remove all the characters c in a string, except where they are preceded by escapeChar
   * @param start The string to replace
   * @param removeChar The character to remove
     * @param escapeChar The character to mark as not to remove
     * @return A string where all the characters removeChar NOT preceeded by a character escapeChar have been removed.
     */
  @CheckReturnValue
  @Contract(pure = true)
  public static @NotNull String strSkip(@NotNull String start, char removeChar, char escapeChar) {
          Pattern pattern = Pattern.compile("(^|[^" + escapeChar + "])" + removeChar +"+");
          Matcher matcher = pattern.matcher(start);
          if (!matcher.find()) return start;
          return matcher.replaceAll("$1");
      }

    /**
     * Remove all the characters of a particular type in a string, leaving one where two existed
     * @param string The string to strip of the character
     * @param escapeChar The character to strip from the string
     * @return A string with all entries of the character removed, except for the case where there were two adjacent
     * characters, in which case one remains.
     */
    @CheckReturnValue
    @Contract(pure = true)
    public static String strEscape(@NotNull String string, char escapeChar) {
        // TODO: Write this
        String regex = "(^|[^" + escapeChar + "])[[e][e]]";
        Pattern pattern = Pattern.compile(regex);
        Matcher matcher = pattern.matcher(string);
        return matcher.replaceAll("$1");
    }

    /**
     * Returns a decimal integer value of a single hexidecimal character
     * @param ch The character to convert to a hex value, i.e. 0-9, A-F
     * @return the integer between 0 and 15 if the conversion worked, or -1 if there was an error.
     */
    @CheckReturnValue
    @Contract(pure = true)
    public static int hexCharToInt(char ch) {
        if (ch >= '0' && ch <= '9') return ch - '0';
        if (ch >= 'A' && ch <= 'F') return ch - 'A' + 10;
        if (ch >= 'a' && ch <= 'f') return ch - 'a' + 10;
        return -1;
    }

    /**
     * Return a decimal value of a hexidecimal string
     * @param string the string to convert from hex characters to an int
     * @return the integer calculated from the string, or -1 if an error occurred
     */
    @CheckReturnValue
    @Contract(pure = true)
    public static int hexStrToInt(@NotNull String string) {
        int result;

        try {
            result = Integer.parseInt(string, 16);
        } catch (NumberFormatException e) {
            return -1;
        }

        return result;
    }

    /**
     * Returns true if the string only contains white space
     * @param string The string to check
     * @return true if string is blank, false otherwise
     */
    @CheckReturnValue
    @Contract(pure = true)
    public static boolean containsOnlySpaces(@NotNull String string) {
        return string.isBlank();
    }

    /**
     * Check to see if a character is a vowel
     * @param ch The character to check
     * @return true if ch is one of (AEIOUaeiou), false otherwise
     */
    @CheckReturnValue
    @Contract(pure = true)
    public static boolean isVowel(char ch) {
        char lower = Character.toLowerCase(ch);

        return lower == 'a' || lower == 'e' || lower == 'i' || lower == 'o' || lower == 'u';
    }

    /**
     * Turn a lower-case letter into its zero-based index, C's {@code A2I} macro from
     * {@code h-basic.h}. {@code 'a'} gives 0 through to {@code 'z'} giving 25, which is how
     * the game addresses menu entries, inventory slots and the letter tables in the name
     * file.
     *
     * <p>C names the macro for its argument ({@code A2I}, letter to index) and this port
     * names it for the types ({@code C2I}, char to int); the arithmetic is the same
     * subtraction of {@code 'a'} in both. The macro's own comment records the contract that
     * neither version enforces: the argument must be a lower-case letter. Anything else
     * subtracts just as happily, so {@code 'A'} yields -32 and {@code '0'} yields -49 rather
     * than any kind of error, exactly as C behaves.
     *
     * <p>Method C2I coded on 260901, commented in full on 260901.
     *
     * @param ch The lower-case letter to convert
     * @return The letter's offset from {@code 'a'}, so 0 to 25 for {@code 'a'} to {@code 'z'}
     */
    @CheckReturnValue
    @Contract(pure = true)
    public static int C2I(char ch) {
        return ch - 'a';
    }

    /**
     * Turn a zero-based index into its lower-case letter, C's {@code I2A} macro from
     * {@code h-basic.h} and the inverse of {@link #C2I}. 0 gives {@code 'a'} through to 25
     * giving {@code 'z'}, which is how the game labels the entries it later reads back with
     * {@link #C2I}.
     *
     * <p>C names the macro for its result ({@code I2A}, index to letter) and this port names
     * it for the types ({@code I2C}, int to char); both add {@code 'a'}. The cast to
     * {@code char} is the one thing C does not write, because its macro yields an {@code int}
     * that the caller assigns to a character. The two agree over the contract the macro's
     * comment states — indices 0 to 25 — and diverge only outside it, where C wraps in a
     * narrow character type and Java in an unsigned 16-bit one. No caller passes such a value.
     *
     * <p>Method I2C coded on 260901, commented in full on 260901.
     *
     * @param c The index to convert, 0 to 25
     * @return The letter that many places after {@code 'a'}
     */
    @CheckReturnValue
    @Contract(pure = true)
    public static char I2C(int c) {
        return (char) (c + 'a');
    }

    /**
     * Determine whether a character is an ASCII letter, standing in for C's {@code isalpha}
     * from {@code <ctype.h>}.
     *
     * <p>The explicit {@code 'a'}-{@code 'z'} and {@code 'A'}-{@code 'Z'} ranges are the point
     * of the method rather than an expansion of it. C's {@code isalpha} is locale-dependent in
     * principle, but the game runs in the default {@code "C"} locale, in which it is exactly
     * these fifty-two characters — and every call site casts to {@code unsigned char} to keep
     * it there. {@link Character#isLetter} would be a wider test, accepting letters from every
     * script Unicode knows, so it is deliberately not used.
     *
     * <p>Method isAlpha coded on 260901, commented in full on 260901.
     *
     * @param ch The character to test
     * @return true if ch is one of {@code a}-{@code z} or {@code A}-{@code Z}, false otherwise
     */
    @CheckReturnValue
    @Contract(pure = true)
    public static boolean isAlpha(char ch) {
        return (ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z');
    }

    /**
     * Determine whether a character is an ASCII decimal digit, standing in for C's
     * {@code isdigit} from {@code <ctype.h>}.
     *
     * <p>As with {@link #isAlpha}, the literal {@code '0'}-{@code '9'} range is what C's
     * {@code isdigit} amounts to in the {@code "C"} locale the game runs in, and is narrower
     * than {@link Character#isDigit}, which also accepts the decimal digits of other scripts.
     * The places that lean on this — dice strings, inscriptions, keypress handling — all
     * expect the ASCII ten only.
     *
     * <p>Method isDigit coded on 260901, commented in full on 260901.
     *
     * @param ch The character to test
     * @return true if ch is one of {@code 0}-{@code 9}, false otherwise
     */
    @CheckReturnValue
    @Contract(pure = true)
    public static boolean isDigit(char ch) {
        return (ch >= '0' && ch <= '9');
    }

    /**
     * Determine whether a character is ASCII whitespace, standing in for C's {@code isspace}
     * from {@code <ctype.h>}. Called at the tag-scanning boundary in {@code next_section}
     * ({@code [C] src/z-textblock.c:591-593}), which this class does not yet port.
     *
     * <p>As with {@link #isAlpha} and {@link #isDigit}, the explicit characters are the point.
     * In the {@code "C"} locale the game runs in, {@code isspace} is fixed to exactly six:
     * space, {@code \t}, {@code \n}, {@code \r}, {@code \f}, and the vertical tab control
     * character (code point 0x0B). {@link Character#isWhitespace} is not used because it is
     * wider than that set — it also treats the four ASCII separator controls (0x1C-0x1F) and
     * the Unicode line and paragraph separators as whitespace, none of which C's {@code isspace}
     * recognizes. (The vertical tab is spelled here as a code point rather than a Java escape,
     * because Unicode escapes are resolved everywhere in a source file, comments included,
     * before javac even recognizes what is a comment — writing the escape literally in this
     * prose would leave a raw control byte here instead of the six visible characters.)
     *
     * <p>Method isSpace coded on 260910, commented in full on 260910.
     *
     * @param ch The character to test
     * @return true if ch is one of space, {@code \t}, {@code \n}, {@code \r}, {@code \f}, or
     * the vertical tab control character (0x0B), false otherwise
     */
    @CheckReturnValue
    @Contract(pure = true)
    public static boolean isSpace(char ch) {
        return (ch == ' ' || ch == '\t' || ch == '\r' || ch == '\n' || ch == '\f' || ch == '\u000B');
    }
}