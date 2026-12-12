package dev.donutdonations;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Saved at .minecraft/config/donutdonations.json */
public final class DonationConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

	/**
	 * Regexes matched against each incoming server (system) chat line, after colour codes are stripped
	 * and DonutSMP's small-caps letters are turned into normal letters. Matching is case-insensitive.
	 * Named groups: name (donor), amount (number), suffix (optional K/M/B/T/Q).
	 * They are anchored with ^ so a player typing "X paid you $1B" in public chat can't fake a donation
	 * (their own name and the chat arrow appear in front of it).
	 */
	public static final List<String> DEFAULT_PATTERNS = List.of(
			"^(?<name>\\.?[A-Za-z0-9_*-]{1,19}) (?:has )?paid you \\$\\s?(?<amount>[0-9][0-9,]*+(?:\\.[0-9]++)?+)\\s?(?<suffix>[KMBTQ]?+)(?![A-Za-z0-9]).*$",
			"^You (?:have )?received \\$\\s?(?<amount>[0-9][0-9,]*+(?:\\.[0-9]++)?+)\\s?(?<suffix>[KMBTQ]?+) from (?<name>\\.?[A-Za-z0-9_*-]{1,19})(?![A-Za-z0-9_*-]).*$"
	);

	public boolean enabled = true;
	/** 0.0 - 1.0, applied on top of Minecraft's own Master / Interface volume sliders. */
	public float volume = 1.0f;
	/** Full-screen animations for $100M and up. */
	public boolean cinematics = true;
	/** Client-side particles around you for $100K and up (only you can see them). */
	public boolean worldParticles = true;
	/** Totem-pop animation for $100M and up. */
	public boolean totemAnimation = true;
	/** Donations below this amount are ignored. */
	public double minimumAmount = 0;
	/** How many toasts can be on screen at once; extra ones wait in line. */
	public int maxToasts = 5;
	/** Multiplies how long toasts stay on screen. */
	public float toastDurationMultiplier = 1.0f;
	/** Distance of the toasts from the right / top edges of the screen. */
	public int offsetX = 4;
	public int offsetY = 4;
	public List<String> patterns = new ArrayList<>(DEFAULT_PATTERNS);

	private static Path path() {
		return FabricLoader.getInstance().getConfigDir().resolve("donutdonations.json");
	}

	public static DonationConfig load() {
		Path p = path();
		DonationConfig cfg = null;
		if (Files.exists(p)) {
			try (Reader r = Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
				cfg = GSON.fromJson(r, DonationConfig.class);
			} catch (Exception e) {
				DonutDonationsClient.LOGGER.error("Could not read {}, using defaults", p, e);
			}
		}
		if (cfg == null) cfg = new DonationConfig();
		cfg.sanitize();
		cfg.save();
		return cfg;
	}

	private void sanitize() {
		if (patterns == null || patterns.isEmpty()) patterns = new ArrayList<>(DEFAULT_PATTERNS);
		if (Float.isNaN(volume)) volume = 1.0f;
		volume = Math.max(0f, Math.min(1f, volume));
		if (Float.isNaN(toastDurationMultiplier) || toastDurationMultiplier <= 0f) toastDurationMultiplier = 1.0f;
		toastDurationMultiplier = Math.min(toastDurationMultiplier, 10f);
		maxToasts = Math.max(1, Math.min(10, maxToasts));
		if (Double.isNaN(minimumAmount) || minimumAmount < 0) minimumAmount = 0;
		offsetX = Math.max(0, offsetX);
		offsetY = Math.max(0, offsetY);
	}

	public void save() {
		Path p = path();
		try {
			Files.createDirectories(p.getParent());
			try (Writer w = Files.newBufferedWriter(p, StandardCharsets.UTF_8)) {
				GSON.toJson(this, w);
			}
		} catch (IOException e) {
			DonutDonationsClient.LOGGER.error("Could not save {}", p, e);
		}
	}
}
