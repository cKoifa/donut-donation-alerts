package dev.donutdonations;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

public final class DonationParser {
	public record Result(String name, double amount) {
	}

	private static final String SMALL_CAPS = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ";
	private static final String NORMAL = "abcdefghijklmnopqrstuvwxyz";
	private static final Pattern COLOR_CODES = Pattern.compile("§[0-9A-FK-ORXa-fk-orx]");

	private final List<Pattern> patterns = new ArrayList<>();
	private final List<Boolean> hasSuffixGroup = new ArrayList<>();

	public DonationParser(List<String> regexes) {
		for (String regex : regexes) {
			if (regex == null || regex.isBlank()) continue;
			try {
				Pattern p = Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
				if (!regex.contains("(?<name>") || !regex.contains("(?<amount>")) {
					DonutDonationsClient.LOGGER.warn("Pattern skipped, it needs (?<name>...) and (?<amount>...) groups: {}", regex);
					continue;
				}
				patterns.add(p);
				hasSuffixGroup.add(regex.contains("(?<suffix>"));
			} catch (PatternSyntaxException e) {
				DonutDonationsClient.LOGGER.warn("Invalid pattern skipped: {} ({})", regex, e.getDescription());
			}
		}
	}

	public int patternCount() {
		return patterns.size();
	}

	/** Turns colour codes / small caps / odd spaces into plain text. */
	public static String normalize(String raw) {
		String s = COLOR_CODES.matcher(raw).replaceAll("");
		StringBuilder sb = new StringBuilder(s.length());
		for (int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			int idx = SMALL_CAPS.indexOf(c);
			if (idx >= 0 && c != 'x') {
				sb.append(NORMAL.charAt(idx));
			} else if (Character.isSpaceChar(c) || c == '\t') {
				sb.append(' ');
			} else {
				sb.append(c);
			}
		}
		return sb.toString().replaceAll(" {2,}", " ").trim();
	}

	public Result parse(String rawMessage) {
		if (rawMessage == null || rawMessage.isEmpty()) return null;
		String msg = normalize(rawMessage);
		for (int i = 0; i < patterns.size(); i++) {
			Matcher m = patterns.get(i).matcher(msg);
			if (!m.matches()) continue;
			String name = m.group("name");
			String suffix = hasSuffixGroup.get(i) ? m.group("suffix") : "";
			double amount = Money.parse(m.group("amount"), suffix);
			if (name == null || name.isEmpty() || amount < 0 || Double.isInfinite(amount)) continue;
			return new Result(name, amount);
		}
		return null;
	}
}
