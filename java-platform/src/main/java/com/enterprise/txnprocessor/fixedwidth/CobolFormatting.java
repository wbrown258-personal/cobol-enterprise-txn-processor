package com.enterprise.txnprocessor.fixedwidth;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/**
 * COBOL fixed-width field parsing, formatting, and report edit-mask utilities.
 *
 * All decimal arithmetic and formatting uses {@link RoundingMode#DOWN} (truncation)
 * to replicate COBOL COMPUTE without ROUNDED.
 */
public final class CobolFormatting {

    private CobolFormatting() {}

    public static String padRight(String value, int width) {
        String safe = value == null ? "" : value;
        if (safe.length() >= width) {
            return safe.substring(0, width);
        }
        return safe + " ".repeat(width - safe.length());
    }

    public static String padLine(String line, int width) {
        return padRight(line, width);
    }

    public static String stripTrailingSpaces(String line) {
        int end = line.length();
        while (end > 0 && line.charAt(end - 1) == ' ') {
            end--;
        }
        return line.substring(0, end);
    }

    public static String formatUnsignedLong(long value, int width) {
        long safe = Math.max(0L, value);
        String digits = Long.toString(safe);
        if (digits.length() > width) {
            return digits.substring(digits.length() - width);
        }
        return "0".repeat(width - digits.length()) + digits;
    }

    public static long parseUnsignedLong(String raw) {
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return 0L;
        }
        return Long.parseLong(trimmed);
    }

    public static int parseUnsignedInt(String raw) {
        return (int) parseUnsignedLong(raw);
    }

    /**
     * Formats PIC 9(integerDigits)V9(fracDigits) with truncation (RoundingMode.DOWN).
     */
    public static String formatUnsignedDecimal(BigDecimal value, int integerDigits, int fracDigits) {
        BigDecimal safe = (value == null ? BigDecimal.ZERO : value).abs()
                .setScale(fracDigits, RoundingMode.DOWN);
        String unscaled = safe.unscaledValue().toString();
        int totalWidth = integerDigits + fracDigits;
        if (unscaled.length() > totalWidth) {
            return unscaled.substring(unscaled.length() - totalWidth);
        }
        return "0".repeat(totalWidth - unscaled.length()) + unscaled;
    }

    /**
     * Parses PIC 9(n)V9(fracDigits).
     */
    public static BigDecimal parseUnsignedDecimal(String raw, int fracDigits) {
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return BigDecimal.ZERO.setScale(fracDigits, RoundingMode.DOWN);
        }
        return new BigDecimal(trimmed).movePointLeft(fracDigits).setScale(fracDigits, RoundingMode.DOWN);
    }

    /**
     * Formats PIC S9(integerDigits)V9(fracDigits) using GnuCOBOL ASCII trailing overpunch
     * ('p'..'y' for negative digits 0..9, '0'..'9' for non-negative).
     */
    public static String formatSignedDecimal(BigDecimal value, int integerDigits, int fracDigits) {
        BigDecimal safe = (value == null ? BigDecimal.ZERO : value)
                .setScale(fracDigits, RoundingMode.DOWN);
        boolean negative = safe.signum() < 0;
        String digits = formatUnsignedDecimal(safe.abs(), integerDigits, fracDigits);
        if (!negative) {
            return digits;
        }
        int lastDigit = digits.charAt(digits.length() - 1) - '0';
        char overpunched = (char) ('p' + lastDigit);
        return digits.substring(0, digits.length() - 1) + overpunched;
    }

    /**
     * Parses PIC S9(n)V9(fracDigits) supporting GnuCOBOL ASCII overpunch ('p'..'y'),
     * mainframe EBCDIC overpunch ('{'/'A'..'I' positive, '}'/'J'..'R' negative),
     * and standard leading '-'/'+' signs.
     */
    public static BigDecimal parseSignedDecimal(String raw, int fracDigits) {
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return BigDecimal.ZERO.setScale(fracDigits, RoundingMode.DOWN);
        }
        if (trimmed.startsWith("-") || trimmed.startsWith("+")) {
            return new BigDecimal(trimmed).movePointLeft(fracDigits).setScale(fracDigits, RoundingMode.DOWN);
        }
        char last = trimmed.charAt(trimmed.length() - 1);
        boolean negative = false;
        char decodedLast = last;

        if (last >= 'p' && last <= 'y') {
            negative = true;
            decodedLast = (char) ('0' + (last - 'p'));
        } else if (last == '}') {
            negative = true;
            decodedLast = '0';
        } else if (last >= 'J' && last <= 'R') {
            negative = true;
            decodedLast = (char) ('1' + (last - 'J'));
        } else if (last == '{') {
            decodedLast = '0';
        } else if (last >= 'A' && last <= 'I') {
            decodedLast = (char) ('1' + (last - 'A'));
        }

        String digits = trimmed.substring(0, trimmed.length() - 1) + decodedLast;
        BigDecimal result = new BigDecimal(digits).movePointLeft(fracDigits).setScale(fracDigits, RoundingMode.DOWN);
        return negative ? result.negate() : result;
    }

    public static BigDecimal truncate(BigDecimal value, int scale) {
        return (value == null ? BigDecimal.ZERO : value).setScale(scale, RoundingMode.DOWN);
    }

    // --- Report Edit-Mask Formatters (for exact COBOL report parity) ---

    /** Formats PIC Z(12)9.99 (width 16). */
    public static String formatPicZ12_9v99(BigDecimal value) {
        BigDecimal v = truncate(value, 2).abs();
        String s = v.toPlainString();
        return leftPad(s, 16);
    }

    /** Formats PIC -(13)9.99 (width 17). */
    public static String formatPicMinus13_9v99(BigDecimal value) {
        BigDecimal v = truncate(value, 2);
        String s = v.toPlainString();
        return leftPad(s, 17);
    }

    /** Formats PIC -(15)9.99 (width 19). */
    public static String formatPicMinus15_9v99(BigDecimal value) {
        BigDecimal v = truncate(value, 2);
        String s = v.toPlainString();
        return leftPad(s, 19);
    }

    /** Formats PIC $$$,$$$,$$$,$$9.99 (width 18). */
    public static String formatPicCurrency18(BigDecimal value) {
        BigDecimal v = truncate(value, 2).abs();
        DecimalFormat df = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.US));
        String s = "$" + df.format(v);
        return leftPad(s, 18);
    }

    /** Formats PIC Z(n)9 (width n+1). */
    public static String formatPicZInt(long value, int width) {
        return leftPad(Long.toString(Math.max(0L, value)), width);
    }

    /** Formats PIC ZZ9.99 (width 6). */
    public static String formatPicZZ9v99(BigDecimal value) {
        BigDecimal v = truncate(value, 2).abs();
        return leftPad(v.toPlainString(), 6);
    }

    /** Formats PIC 9.99 (width 4). */
    public static String formatPic9v99(BigDecimal value) {
        BigDecimal v = truncate(value, 2).abs();
        return leftPad(v.toPlainString(), 4);
    }

    /** Formats PIC 9(03)V9(04) implied decimal display (width 7). */
    public static String formatPic9_3V9_4(BigDecimal value) {
        return formatUnsignedDecimal(value, 3, 4);
    }

    public static String formatDateHyphenated(String yyyymmdd) {
        String s = padRight(yyyymmdd, 8);
        return s.substring(0, 4) + "-" + s.substring(4, 6) + "-" + s.substring(6, 8);
    }

    public static String formatTimeColon(String hhmmss) {
        String s = padRight(hhmmss, 6);
        return s.substring(0, 2) + ":" + s.substring(2, 4) + ":" + s.substring(4, 6);
    }

    private static String leftPad(String s, int width) {
        if (s.length() >= width) {
            return s.substring(s.length() - width);
        }
        return " ".repeat(width - s.length()) + s;
    }
}
