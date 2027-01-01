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
 *    Java code and ANTLR4 grammars copyright (c) Rowan Crowther 2027
 */

package uk.co.jackoftradesltd.channel.utils;

import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Static string-manipulation helpers ported from the original C source's string
 * utilities ({@code src/z-util.c} / {@code src/z-form.c}). Because the C game
 * works with raw {@code char *} buffers it needs explicit helpers for
 * formatting, length-bounded copies/concatenation, prefix/suffix tests,
 * case-insensitive comparison, pluralization and so on; these methods provide
 * them over Java {@link String}s so ported code can keep its original shape.
 * Abstract because it is a pure utility holder.
 *
 * <p>Three differences from C run through the class. A method returns its result, where C
 * fills the caller's buffer. The formatters read Java format strings, so a specifier only C
 * knows, such as {@code %ld} or {@code %u}, throws. The methods that ignore case also match
 * accented letters whatever their case, where C does so for ASCII letters only.
 *
 * <p>Class StringUtils coded before 261228, commented in full on 261229.
 *
 * @author Rowan Crowther
 */
public abstract class StringUtils {
    /**
     * Add a formatted string to the end of another string, C's {@code strnfcat()}
     * ({@code z-form.c}).
     *
     * <p>C also takes the size of the buffer and cuts the result to fit it. This has no such
     * limit, so the whole result always comes back.
     *
     * <p>Function strnfcat coded before 261228, commented in full on 261228.
     *
     * @param string The string to put at the front of the concatenated string
     * @param format The string to format and put at the end of the concatenated string
     * @param objects The objects to use to create the formatted string from format
     * @return A string consisting of string followed by format which has been formatted
     *         with the objects passed in.
     */
    @Contract(pure = true)
    @CheckReturnValue
    public static @NotNull String strnfcat(@NotNull String string, @NotNull String format, Object... objects) {
        return string + String.format(Locale.ROOT, format, sanitizeObjects(objects).toArray());
    }

    /**
     * Create a formatted string of at most {@code max - 1} bytes of UTF-8, C's {@code vstrnfmt()}
     * ({@code z-form.c}). Shorter text comes back whole.
     *
     * <p>{@code max} is the size of the buffer C would fill, and C keeps the last place in it
     * for the terminating NUL. A {@code max} of 0 throws, where C fails an {@code assert}. The cut
     * never splits a character; see {@link #cutToBuffer}.
     *
     * <p>Function vstrnfmt coded before 261228, commented in full on 261228, updated on 261229 to
     * count bytes as C does.
     *
     * @param format  the string to format
     * @param max     the size of the buffer in C, one more than the longest result in bytes
     * @param objects the objects to use to format the string
     * @return The formatted string, cut to {@code max - 1} bytes if it is longer
     */
    @Contract(pure = true)
    @CheckReturnValue
    public static @NotNull String vstrnfmt(@NotNull String format, int max, Object... objects) {
        String string = String.format(Locale.ROOT, format, sanitizeObjects(objects).toArray());

        return cutToBuffer(string, max);
    }

    /**
     * Create a formatted string of at most {@code max - 1} bytes of UTF-8, C's {@code strnfmt()}
     * ({@code z-form.c}). Shorter text comes back whole.
     *
     * <p>This does the same as {@link #vstrnfmt}. In C the two differ only in how they are passed
     * the values to format, and Java has one way to do that. Both names are kept so that ported
     * code can use the one C uses.
     *
     * <p>Function strnfmt coded before 261228, commented in full on 261228, updated on 261229 to
     * count bytes as C does.
     *
     * @param stringToFormat The string to format
     * @param max The size of the buffer in C, one more than the longest result in bytes
     * @param objects The objects to use in formatting the string
     * @return The formatted string, cut to {@code max - 1} bytes if it is longer
     */
    @Contract(pure = true)
    @CheckReturnValue
    public static @NotNull String strnfmt(@NotNull String stringToFormat, int max, Object... objects) {
        String result = String.format(Locale.ROOT, stringToFormat, sanitizeObjects(objects).toArray());

        return cutToBuffer(result, max);
    }

    /**
     * Format a string with a set of objects, C's {@code format()} ({@code z-form.c}).
     *
     * <p>There is no limit on the length of the result. C writes to one shared buffer, which it
     * makes bigger until the text fits, and the next call overwrites it. Each call here returns a
     * string of its own.
     *
     * <p>A {@code null} argument prints as nothing, as in C.
     *
     * <p>Function format coded before 261228, commented in full on 261229.
     *
     * @param format The string to format
     * @param objects The objects used to format that string
     * @return The whole formatted string
     */
    @CheckReturnValue
    @Contract(pure = true)
    public static @NotNull String format(@NotNull String format, Object... objects) {
        return String.format(Locale.ROOT, format, sanitizeObjects(objects).toArray());
    }

    /**
     * Copy the arguments of a formatter, with every {@code null} replaced by an empty string.
     *
     * <p>C's {@code vstrnfmt()} ({@code z-form.c}) prints a {@code NULL} string as nothing at
     * all, where {@link String#format} would print the word {@code null}. A {@code null} array
     * is what a call such as {@code format("%s", null)} passes, so it stands for one
     * {@code null} argument and becomes one empty string. No arguments at all stay as none.
     *
     * <p>The caller's array is not changed. A {@code null} meant for a number becomes an empty
     * string too, so {@code %d} throws on it; C cannot pass one there.
     *
     * <p>Function sanitizeObjects coded on 261228, commented in full on 261228.
     *
     * @param objects The arguments as the formatter received them, possibly {@code null}
     * @return A new list of the same arguments, holding no {@code null}
     */
    private static List<Object> sanitizeObjects(Object... objects) {
        if (objects == null)
            objects = new Object[] {""};

        List<Object> objectList = new ArrayList<>();
        for (Object object : objects) {
            if (object != null) {
                objectList.add(object);
            } else {
                objectList.add("");
            }
        }

        return objectList;
    }

    /**
     * Cut a string to what fits in a C buffer: at most {@code bufferSize - 1} bytes of UTF-8.
     *
     * <p>C keeps text as UTF-8 and counts bytes, so an accented letter takes two or more places.
     * Counting Java characters instead would keep more of an accented name than C does.
     *
     * <p>C can cut a character in half and leave its first bytes behind. This drops the whole
     * character, so the result can be up to 3 bytes shorter than C's.
     *
     * <p>Function cutToBuffer coded on 261229, commented in full on 261229.
     *
     * @param string The string to cut
     * @param bufferSize The size of the buffer in C, which includes the place for the terminating NUL
     * @return The string itself if it fits, otherwise as many whole characters from its start as do
     * @throws StringIndexOutOfBoundsException if bufferSize is 0 or less, as there is no place for the NUL
     */
    private static @NotNull String cutToBuffer(@NotNull String string, int bufferSize) {
        if (bufferSize <= 0)
            throw new StringIndexOutOfBoundsException("Buffer size must be at least 1, but was " + bufferSize);

        byte[] bytes = string.getBytes(StandardCharsets.UTF_8);
        int cut = bufferSize - 1; // the - 1 is the place C keeps for the terminating NUL

        if (bytes.length <= cut) return string;

        // 10xxxxxx is a byte inside a character, so step back to the byte that starts it
        while ((bytes[cut] & 0xC0) == 0x80) {
            cut--;
        }

        return new String(bytes, 0, cut, StandardCharsets.UTF_8);
    }

    /**
     * Get the ending that makes a noun agree with a number, C's {@code PLURAL} macro
     * ({@code z-util.h}).
     *
     * <p>Function plural coded before 261228, commented in full on 261228.
     *
     * @param number The number of items we are pluralizing
     * @return An empty string if number is one, or "s" for any other number, zero included
     */
    @CheckReturnValue
    @Contract(pure = true)
    public static @NotNull String plural(int number) {
        return (number == 1) ? "" : "s";
    }

    /**
     * Choose the form of a verb that agrees with a number, C's {@code VERB_AGREEMENT} macro
     * ({@code z-util.h}).
     *
     * <p>Only exactly 1 is singular, so zero and negative numbers take the plural.
     *
     * <p>Function verbAgreement coded before 261228, commented in full on 261229.
     *
     * @param number The number of items the verb is about
     * @param singular The form for one item, such as "is"
     * @param plural The form for any other number, such as "are"
     * @return singular if number is 1, plural otherwise
     */
    @CheckReturnValue
    @Contract(pure = true)
    public static String verbAgreement(int number, @NotNull String singular, @NotNull String plural) {
        return (number == 1) ? singular : plural;
    }

    /**
     * Get the first characters of a string.
     *
     * <p>C has no function for this. It gives a length in a format string instead, as
     * {@code obj_desc_name_format()} ({@code obj-desc.c}) does with {@code %.*s}. That length
     * counts bytes, where this counts characters.
     *
     * <p>Unlike {@link #strCpy}, this keeps no place for a terminating NUL: 3 gives three
     * characters, not two. A negative number throws.
     *
     * <p>Function clipTo coded before 261228, commented in full on 261229.
     *
     * @param string the string to take the characters from
     * @param number the most characters to return, 0 or more
     * @return The first number characters of string, or all of it if it is no longer than that
     */
    @CheckReturnValue
    @Contract(pure = true)
    public static @NotNull String clipTo(@NotNull String string, int number) {
        if (number >= string.length()) {
            return string;
        }

        return string.substring(0, number);
    }

    /**
     * Determine whether two strings are exactly equal, C's {@code streq()} ({@code z-util.c}).
     *
     * <p>Case counts, so {@code "Orc"} and {@code "orc"} are different. {@link #strICmp} gives 0
     * for strings that differ only in case.
     *
     * <p>Function streq coded before 261228, commented in full on 261229.
     *
     * @param s The first string to compare
     * @param t The second string to compare
     * @return true if both strings hold the same characters, false otherwise
     */
    @Contract(pure = true)
    @CheckReturnValue
    public static boolean streq(@NotNull String s, @NotNull String t) {
        return s.equals(t);
    }

    /**
     * Determine whether a Unicode code point is a printable character, C's
     * {@code utf32_isprint()} ({@code z-util.c}).
     *
     * <p>Everything counts as printable except the ranges in the body, so accented letters and
     * other scripts do. So does a code point that has no character assigned to it yet, unless it
     * is in planes 4 to 14. {@link Character#getType(int)} is not used because its answers change
     * with the version of Unicode in the JDK.
     *
     * <p>The Escape key is not ruled out here. C gives it the code 0xE000, which this accepts, and
     * {@code keycode_isprint()} ({@code ui-event.c}) refuses it separately.
     *
     * <p>Function isPrint coded before 261228, commented in full on 261228, updated on 261228 to
     * follow C beyond ASCII and return a boolean.
     *
     * @param codePoint The Unicode code point to test; a {@code char} can be passed as it is
     * @return true if codePoint is printable, false if it is not or is not a Unicode code point
     */
    @Contract(pure = true)
    @CheckReturnValue
    public static boolean isPrint(int codePoint) {
        int plane = codePoint >>> 16;

        if (plane > 16 || (plane >= 4 && plane <= 14)) return false; // unassigned, tags or not Unicode
        if ((codePoint & 0xFFFE) == 0xFFFE) return false;            // last two of any plane

        return !Character.isISOControl(codePoint)
                && !within(codePoint, 0xD800, 0xDFFF)      // surrogates
                && !within(codePoint, 0xFDD0, 0xFDEF)      // never used for characters
                && !within(codePoint, 0xFE00, 0xFE0F)      // variation selectors
                && codePoint != 0xFEFF                     // byte-order mark
                && !within(codePoint, 0xFFF9, 0xFFFB);     // annotation marks
    }

    /**
     * Determine whether a number is in a range that includes both of its ends.
     *
     * <p>Function within coded on 261228, commented in full on 261228.
     *
     * @param value The number to test
     * @param first The lowest number in the range
     * @param last The highest number in the range
     * @return true if value is first, last or anything between them, false otherwise
     */
    private static boolean within(int value, int first, int last) {
        return value >= first && value <= last;
    }

    /**
     * Determine whether a string contains a character, standing in for C's {@code strchr} from
     * {@code <string.h>} where it is used as a test.
     *
     * <p>{@code strchr} returns a pointer to the character it finds. This says only whether there
     * is one, so code that needs the place should use {@link String#indexOf(int)}. {@code strchr}
     * also finds the NUL that ends every C string, which a Java string does not have.
     *
     * <p>Function textSchr coded before 261228, commented in full on 261229.
     *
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
     * Compare two strings case insensitively, C's {@code my_stricmp()} ({@code z-util.c}).
     *
     * <p>Both strings are upper-cased first, as in C, and not lower-cased. That decides where
     * the characters between {@code 'Z'} and {@code 'a'} sort: {@code '_'}, the square brackets,
     * the backslash, {@code '^'} and the backtick all come after every letter.
     *
     * <p>Only the sign of the result has a meaning. Its size can differ from C's.
     *
     * <p>Function strICmp coded before 261228, commented in full on 261228.
     *
     * @param string1 The first string to compare
     * @param string2 The second string to compare
     * @return A negative number if string1 is before string2 alphabetically ignoring case<br>
     *         A positive number if string1 is after string2 alphabetically ignoring case<br>
     *         0 if they are identical ignoring case
     */
    @CheckReturnValue
    @Contract(pure = true)
    public static int strICmp(@NotNull String string1, @NotNull String string2) {
        return string1.toUpperCase(Locale.ROOT).compareTo(string2.toUpperCase(Locale.ROOT));
    }

    /**
     * Compare the first n characters of two strings case insensitively, C's
     * {@code my_strnicmp()} ({@code z-util.c}).
     *
     * <p>Each string is cut to n characters on its own, so one that ends early still sorts
     * before a longer one: {@code "or"} is before {@code "orcish"} for an n of 99.
     *
     * <p>The order is that of {@link #strICmp}. Only the sign of the result has a meaning; C
     * returns exactly -1 or 1 here.
     *
     * <p>Function strNICmp coded before 261228, commented in full on 261228.
     *
     * @param string1 The first string
     * @param string2 The second string
     * @param n The number of characters to compare; 0 or less compares nothing
     * @return A negative number if string1's first n characters are before string2's ignoring case<br>
     *         A positive number if string1's first n characters are after string2's ignoring case<br>
     *         0 if the first n characters of both strings are identical ignoring case
     */
    @CheckReturnValue
    @Contract(pure = true)
    public static int strNICmp(@NotNull String string1, @NotNull String string2, int n) {
        if (n < 0) return 0;

        if (n < string1.length())
            string1 = string1.substring(0, n);

        if (n < string2.length())
            string2 = string2.substring(0, n);

        return strICmp(string1, string2);
    }

    /**
     * Search a given string for a substring, and return the substring and all subsequent characters from the search
     * string. This comparison is case-insensitive. C's {@code my_stristr()} ({@code z-util.c}).
     *
     * <p>An empty pattern is never found, as in C, although {@link String#indexOf(String)} would
     * find it at once.
     *
     * <p>The characters are compared one at a time in the original string, as in C, and not in a
     * copy changed to one case. Changing the case of a whole string can change its length, so a
     * place found in the copy could be the wrong place in the original.
     *
     * <p>Function strIStr coded before 261228, commented in full on 261229, updated on 261229 to
     * search the original string as C does.
     *
     * @param string  The string to search through
     * @param pattern The string to search for
     * @return The part of string that starts where pattern is first found, or {@code null} if it is not found
     */
    @CheckReturnValue
    @Contract(pure = true)
    @Nullable
    public static String strIStr(@NotNull String string, @NotNull String pattern) {
        if (pattern.isEmpty()) return null;

        int stringIndex;
        int patternIndex;
        int startIndex;

        for (startIndex = 0; startIndex < string.length(); startIndex++) {
            while (startIndex < string.length() && Character.toUpperCase(string.charAt(startIndex)) != Character.toUpperCase(pattern.charAt(0))) {
                startIndex++;
            }
            if (startIndex == string.length())
                return null;

            patternIndex = 0;
            stringIndex = startIndex;

            while (stringIndex < string.length() && Character.toUpperCase(string.charAt(stringIndex)) == Character.toUpperCase(pattern.charAt(patternIndex))) {
                patternIndex++;
                stringIndex++;

                if (patternIndex == pattern.length())
                    return string.substring(startIndex);
            }
        }

        return null;
    }

    /**
     * Copy at most {@code length - 1} bytes of a string in UTF-8, C's {@code my_strcpy()}
     * ({@code z-util.c}). Shorter text is copied whole.
     *
     * <p>{@code length} is the size of the buffer C would fill, and C keeps the last place in it
     * for the terminating NUL. The cut never splits a character; see {@link #cutToBuffer}.
     *
     * <p>Function strCpy coded before 261228, commented in full on 261228, updated on 261229 to
     * count bytes as C does.
     *
     * @param source The source string to copy
     * @param length The size of the buffer in C, one more than the longest result in bytes
     * @return The source string, cut to {@code length - 1} bytes if it is longer; empty if length is 0 or less
     */
    @CheckReturnValue
    @Contract(pure = true)
    public static @NotNull String strCpy(@NotNull String source, int length) {
        if (length <= 0) return "";

        return cutToBuffer(source, length);
    }

    /**
     * Join two strings and return at most {@code size - 1} bytes of the result in UTF-8, C's
     * {@code my_strcat()} ({@code z-util.c}).
     *
     * <p>{@code size} is the size of the buffer C would fill, and C keeps the last place in it
     * for the terminating NUL. If the first string is too long on its own, it is cut as well;
     * C would leave it alone, but there the first string is already in the buffer, so it fits.
     * The cut never splits a character; see {@link #cutToBuffer}.
     *
     * <p>Function strCat coded before 261228, commented in full on 261228, updated on 261229 to
     * count bytes as C does.
     *
     * @param toConcatenateTo The first string to concatenate
     * @param source The second string to concatenate
     * @param size The size of the buffer in C, one more than the longest result in bytes
     * @return The two strings joined, cut to {@code size - 1} bytes if longer; empty if size is 0 or less
     */
    @Contract(pure = true)
    @CheckReturnValue
    public static @NotNull String strCat(@NotNull String toConcatenateTo, @NotNull String source, int size) {
        if (size <= 0) return "";

        return cutToBuffer(toConcatenateTo + source, size);
    }

    /**
     * Capitalize the first letter of a string, C's {@code my_strcap()} ({@code z-util.c}).
     *
     * <p>The rest of the string is not changed. Nor is one that is empty or does not start with a
     * letter. C changes ASCII letters only, so it leaves an accented first letter as it is, where
     * this capitalizes it.
     *
     * <p>Function strCap coded before 261228, commented in full on 261229.
     *
     * @param toCapitalize The string to capitalize
     * @return The string with a capital first letter
     */
    @CheckReturnValue
    @Contract(pure = true)
    public static @NotNull String strCap(@NotNull String toCapitalize) {
        return toCapitalize.isEmpty() ? "" : Character.toUpperCase(toCapitalize.charAt(0)) + toCapitalize.substring(1);
    }

    /**
     * Determines whether a string has a particular suffix.
     *
     * <p>An empty suffix is at the end of every string, the empty one included, as in C's
     * {@code suffix()} ({@code z-util.c}).
     *
     * <p>Function suffix coded before 261228, commented in full on 261228.
     *
     * @param string The string to check
     * @param suffix The suffix to check the string for
     * @return true if the string ends with the suffix, false otherwise
     */
    @CheckReturnValue
    @Contract(pure = true)
    public static boolean suffix(@NotNull String string, @NotNull String suffix) {
        if (string.length() < suffix.length()) return false;
        if (string.isEmpty() || suffix.isEmpty()) return true;
        return (suffix.equals(string.substring(string.length() - suffix.length())));
    }

    /**
     * Determines whether a string has a particular suffix case-insensitive.
     *
     * <p>An empty suffix is at the end of every string, the empty one included, as in C's
     * {@code suffix_i()} ({@code z-util.c}).
     *
     * <p>Function suffixI coded before 261228, commented in full on 261228.
     *
     * @param string The string to check
     * @param suffix The suffix to check the string for
     * @return true if the string ends with the suffix ignoring case, false otherwise
     */
    @CheckReturnValue
    @Contract(pure = true)
    public static boolean suffixI(@NotNull String string, @NotNull String suffix) {
        if (suffix.isEmpty()) return true;
        return suffix(string.toUpperCase(Locale.ROOT), suffix.toUpperCase(Locale.ROOT));
    }

    /**
     * Determine whether a string starts with a prefix, C's {@code prefix()} ({@code z-util.c}).
     *
     * <p>Case counts. An empty prefix starts every string, the empty one included, as in C. The
     * order of the arguments is C's too: the whole string first, then the prefix.
     *
     * <p>Function prefix coded before 261228, commented in full on 261229.
     *
     * @param string The string to check
     * @param prefix The prefix to check the string for
     * @return true if the string starts with the prefix, false otherwise
     */
    @CheckReturnValue
    @Contract(pure = true)
    public static boolean prefix(@NotNull String string, @NotNull String prefix) {
        if (prefix.length() > string.length()) return false;
        return (prefix.equals(string.substring(0, prefix.length())));
    }

    /**
     * Determine whether a string starts with a prefix, ignoring case, C's {@code prefix_i()}
     * ({@code z-util.c}).
     *
     * <p>Apart from case this follows {@link #prefix}, the empty prefix included.
     *
     * <p>Function prefixI coded before 261228, commented in full on 261229.
     *
     * @param string The string to check
     * @param prefix The prefix to check the string for
     * @return true if the string starts with the prefix ignoring case, false otherwise
     */
    @CheckReturnValue
    @Contract(pure = true)
    public static boolean prefixI(@NotNull String string, @NotNull String prefix) {
        return prefix(string.toUpperCase(Locale.ROOT), prefix.toUpperCase(Locale.ROOT));
    }

  /**
   * Remove every removeChar from a string, except where escapeChar comes before it. C's
   * {@code strskip()} ({@code z-util.c}).
   *
   * <p>An escapeChar that saves a removeChar is dropped, so removing {@code 'x'} with the escape
   * {@code 'q'} turns {@code "aqxbxc"} into {@code "axbc"}. One in front of any other character
   * is kept, and one at the very end of the string is dropped, as in C.
   *
   * <p>Function strSkip coded before 261228, commented in full on 261228.
   *
   * @param start The string to remove characters from
   * @param removeChar The character to remove
   * @param escapeChar The character that saves the removeChar after it; {@code '\0'} for none
   * @return The string without its unescaped removeChars
   */
  @CheckReturnValue
  @Contract(pure = true)
  public static @NotNull String strSkip(@NotNull String start, char removeChar, char escapeChar) {
      StringBuilder out = new StringBuilder();
      boolean escapeSeen = false;

      for (char c : start.toCharArray()) {
          if (c != removeChar && (c != escapeChar || escapeSeen)) {
              if (escapeSeen) {
                  out.append(escapeChar);
              }
              out.append(c);
              escapeSeen = false;
          } else if (c == escapeChar) {
              escapeSeen = true;
          } else if (escapeSeen) {
              out.append(c);
              escapeSeen = false;
          }
      }

      return out.toString();
  }

    /**
     * Return the integer value of a single hexadecimal digit, C's {@code hex_char_to_int()}
     * ({@code z-util.c}). {@link #hexStrToInt} reads its string with this.
     *
     * <p>Letters count in either case. {@link Character#digit(char, int)} is not used because it
     * is wider: it also accepts digits from outside ASCII, which C does not.
     *
     * <p>Function hexCharToInt coded before 261228, commented in full on 261229.
     *
     * @param ch The character to convert: 0-9, A-F or a-f
     * @return the integer from 0 to 15, or -1 if ch is not a hexadecimal digit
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
     * Return the integer value of a hexadecimal string, C's {@code hex_str_to_int()}
     * ({@code z-util.c}).
     *
     * <p>Only hexadecimal digits are allowed, so a sign or a {@code 0x} in front is an error. An
     * empty string gives 0, as in C. There is no size check, as in C, so a value too big for an
     * {@code int} wraps round: {@code "80000000"} gives {@link Integer#MIN_VALUE}. That overflow is
     * undefined in C, though it normally wraps there too. {@code "ffffffff"} wraps to -1, which
     * looks the same as an error.
     *
     * <p>{@link Integer#parseInt(String, int)} is not used because it is wider: it also accepts a
     * sign and digits from outside ASCII, which C does not.
     *
     * <p>Function hexStrToInt coded before 261228, commented in full on 261229, updated on 261229 to
     * read one character at a time as C does.
     *
     * @param string the string to convert from hex characters to an int
     * @return the integer calculated from the string, or -1 if an error occurred
     */
    @CheckReturnValue
    @Contract(pure = true)
    public static int hexStrToInt(@NotNull String string) {
        int result = 0;

        for (char c : string.toCharArray()) {
            int current = hexCharToInt(c);
            if (current == -1) return -1;

            result *= 16;
            result += current;
        }

        return result;
    }

    /**
     * Determine whether a string holds nothing but spaces and tabs, C's
     * {@code contains_only_spaces()} ({@code z-util.c}).
     *
     * <p>{@link String#isBlank} is not used because it is wider: it also accepts line ends and
     * other whitespace, which C does not.
     *
     * <p>Function containsOnlySpaces coded before 261228, commented in full on 261228.
     *
     * @param string The string to check
     * @return true if every character is a space or a tab, or string is empty; false otherwise
     */
    @CheckReturnValue
    @Contract(pure = true)
    public static boolean containsOnlySpaces(@NotNull String string) {
        for (char c : string.toCharArray()) {
            if (c != ' ' && c != '\t') {
                return false;
            }
        }
        return true;
    }

    /**
     * Determine whether a character is a vowel, C's {@code is_a_vowel()} ({@code z-util.c}).
     *
     * <p>Only a, e, i, o and u count, in either case. {@code 'y'} does not, and nor does an
     * accented vowel such as {@code 'é'}, whose bytes C does not recognize either.
     *
     * <p>Function isVowel coded before 261228, commented in full on 261229.
     *
     * @param ch The character to check
     * @return true if ch is one of AEIOUaeiou, false otherwise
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
     * of the method rather than an expansion of it. C's {@code isalpha} depends on the locale,
     * and {@code main.c} takes the user's own and insists that it is UTF-8. C tests one byte at a
     * time, though, and in UTF-8 no single byte above 0x7F is a letter, so the answer is exactly
     * these fifty-two characters. {@link Character#isLetter} would be a wider test, accepting
     * letters from every script Unicode knows, so it is deliberately not used.
     *
     * <p>Method isAlpha coded on 260901, commented in full on 260901, updated on 261228 to correct
     * the locale.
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
     * {@code isdigit} amounts to in the UTF-8 locale the game runs in, and is narrower
     * than {@link Character#isDigit}, which also accepts the decimal digits of other scripts.
     * Among the places C leans on it are dice strings, inscriptions and keypress handling,
     * which expect the ASCII ten only.
     *
     * <p>Method isDigit coded on 260901, commented in full on 260901, updated on 261228 to correct
     * the locale.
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
     * from {@code <ctype.h>}. {@code TextOut.nextSection}, the port of {@code next_section()}
     * ({@code z-textblock.c}), uses it to scan the name inside a colour tag.
     *
     * <p>As with {@link #isAlpha} and {@link #isDigit}, the explicit characters are the point.
     * In the UTF-8 locale the game runs in, {@code isspace} accepts exactly six single bytes:
     * space, {@code \t}, {@code \n}, {@code \r}, {@code \f}, and the vertical tab control
     * character (code point 0x0B). {@link Character#isWhitespace} is not used because it is
     * wider than that set — it also treats the four ASCII separator controls (0x1C-0x1F) and
     * the Unicode line and paragraph separators as whitespace, none of which C's {@code isspace}
     * recognizes. (The vertical tab is spelled here as a code point rather than a Java escape,
     * because Unicode escapes are resolved everywhere in a source file, comments included,
     * before javac even recognizes what is a comment — writing the escape literally in this
     * prose would leave a raw control byte here instead of the six visible characters.)
     *
     * <p>Method isSpace coded on 260910, commented in full on 260910, updated on 261228 to correct
     * the locale and name its caller.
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

    /**
     * Cuts a label to at most {@code codePointMax} characters, and gives back shorter text whole. The
     * Java form of the limit C passes to {@code text_mbstowcs} in {@code parse_entry_label},
     * {@code parse_entry_shortened_label}, {@code hatch_embryo} and {@code finish_parse_ui_entry}, and
     * of the copy of N characters in {@code fill_out_shortened} (all in {@code ui-entry.c}).
     * <p>
     * It counts code points, not {@code char}s. C's limit is a number of {@code wchar_t}s, and on Linux
     * each holds a whole character, where a Java {@code char} holds only half of one above
     * {@code U+FFFF}. So {@code "😀ab"} cut to 2 is {@code "😀a"}, where {@link String#substring} would
     * give {@code "😀"} alone. The limit is the number of characters kept: C puts the terminating null
     * in an extra slot of its buffer, so nothing is taken off for it here. For a C buffer measured in
     * bytes, {@code StringUtils.strnfmt} makes the cut instead.
     *
     * <p>Function cutToSize coded on 270101, commented in full on 270101, moved here from
     * {@code UIEntryAssembler} on 270101.
     *
     * @param in           the text to cut, not {@code null}; empty text comes back empty
     * @param codePointMax the most characters to keep, {@code 0} or more
     * @return the first {@code codePointMax} characters of {@code in}, or all of it if it has no more
     * than that
     */
    public static String cutToSize(String in, int codePointMax) {
        int[] toCPs = in.codePoints().toArray();
        int cut = Math.min(toCPs.length, codePointMax);
        return new String(toCPs, 0, cut);
    }
}