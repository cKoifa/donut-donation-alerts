package dev.donutdonations;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;

public final class Money {
	private static final String[] SUFFIXES = {"", "K", "M", "B", "T", "Q"};

	private Money() {
	}

	/** Parses "1,500", "2.5", "250.50" plus an optional K/M/B/T/Q suffix. Returns -1 if invalid. */
	public static double parse(String number, String suffix) {
		if (number == null) return -1;
		String cleaned = number.replace(",", "").replace(" ", "").trim();
		if (cleaned.isEmpty()) return -1;
		BigDecimal value;
		try {
			value = new BigDecimal(cleaned);
		} catch (NumberFormatException e) {
			return -1;
		}
		if (value.signum() < 0) return -1;
		return value.multiply(BigDecimal.valueOf(multiplier(suffix))).doubleValue();
	}

	/** Parses a whole amount string like "100M", "$5b", "1,500", "2.5k". Returns -1 if invalid. */
	public static double parse(String text) {
		if (text == null) return -1;
		String t = text.trim().replace("$", "");
		if (t.isEmpty()) return -1;
		char last = t.charAt(t.length() - 1);
		if (Character.isLetter(last)) {
			if (multiplier(String.valueOf(last)) == 0) return -1;
			return parse(t.substring(0, t.length() - 1), String.valueOf(last));
		}
		return parse(t, "");
	}

	private static double multiplier(String suffix) {
		if (suffix == null || suffix.isEmpty()) return 1D;
		return switch (suffix.toUpperCase(Locale.ROOT)) {
			case "K" -> 1e3;
			case "M" -> 1e6;
			case "B" -> 1e9;
			case "T" -> 1e12;
			case "Q" -> 1e15;
			default -> 0D;
		};
	}

	/** Formats like DonutSMP does: $950, $1.5K, $100M, $5B, $1.25T. */
	public static String format(double amount) {
		if (Double.isNaN(amount) || amount < 0) amount = 0;
		int i = 0;
		double v = amount;
		while (v >= 1000D && i < SUFFIXES.length - 1) {
			v /= 1000D;
			i++;
		}
		String num = BigDecimal.valueOf(v).setScale(2, RoundingMode.DOWN).stripTrailingZeros().toPlainString();
		return "$" + num + SUFFIXES[i];
	}
}
