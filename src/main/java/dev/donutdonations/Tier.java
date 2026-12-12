package dev.donutdonations;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

/**
 * Donation tiers. Every tier keeps all effects of the tiers below it and adds more.
 * GODLIKE ($5B) is the final tier: anything above $5B plays the GODLIKE animation.
 */
public enum Tier {
	//         threshold          label                 color        toastMs  cinematicMs
	TIP(0D, "Tip", 0xFFC8C8C8, 4500, 0),
	NICE(1_000D, "Nice!", 0xFF55FF55, 5000, 0),
	SWEET(10_000D, "Sweet!", 0xFF55FFFF, 5500, 0),
	BIG(100_000D, "Big Donation!", 0xFF4F9CFF, 6000, 0),
	HUGE(1_000_000D, "HUGE Donation!", 0xFFC062FF, 7000, 0),
	MASSIVE(10_000_000D, "MASSIVE Donation!", 0xFFFFC21F, 8000, 0),
	MEGA(100_000_000D, "MEGA DONATION", 0xFFFF5A2A, 8000, 6000),
	LEGENDARY(500_000_000D, "LEGENDARY DONATION", 0xFFFF3FC4, 9000, 7000),
	MYTHIC(1_000_000_000D, "MYTHIC DONATION", 0xFF66FFE0, 10000, 8000),
	GODLIKE(5_000_000_000D, "GODLIKE DONATION", 0xFFFFFFFF, 12000, 10000);

	public final double threshold;
	public final String label;
	public final int color;
	public final int toastMs;
	public final int cinematicMs;

	Tier(double threshold, String label, int color, int toastMs, int cinematicMs) {
		this.threshold = threshold;
		this.label = label;
		this.color = color;
		this.toastMs = toastMs;
		this.cinematicMs = cinematicMs;
	}

	public static Tier of(double amount) {
		Tier[] all = values();
		for (int i = all.length - 1; i >= 0; i--) {
			if (amount >= all[i].threshold) return all[i];
		}
		return TIP;
	}

	public int level() {
		return ordinal();
	}

	public boolean atLeast(Tier other) {
		return ordinal() >= other.ordinal();
	}

	public boolean hasCinematic() {
		return cinematicMs > 0;
	}

	public boolean rainbow() {
		return atLeast(MYTHIC);
	}

	/** Plays this tier's sound. Each tier gets its own, more epic sound. */
	public void playSound(float volume) {
		if (volume <= 0f) return;
		SoundManager sm = Minecraft.getInstance().getSoundManager();
		switch (this) {
			case TIP -> play(sm, SoundEvents.EXPERIENCE_ORB_PICKUP, 1.0f, 0.7f * volume, 0);
			case NICE -> {
				play(sm, SoundEvents.NOTE_BLOCK_PLING.value(), 1.0f, 0.8f * volume, 0);
				play(sm, SoundEvents.NOTE_BLOCK_PLING.value(), 1.5f, 0.8f * volume, 3);
			}
			case SWEET -> {
				play(sm, SoundEvents.AMETHYST_BLOCK_CHIME, 1.0f, 1.0f * volume, 0);
				play(sm, SoundEvents.NOTE_BLOCK_PLING.value(), 1.0f, 0.8f * volume, 0);
				play(sm, SoundEvents.NOTE_BLOCK_PLING.value(), 1.26f, 0.8f * volume, 2);
				play(sm, SoundEvents.NOTE_BLOCK_PLING.value(), 1.5f, 0.8f * volume, 4);
			}
			case BIG -> {
				play(sm, SoundEvents.PLAYER_LEVELUP, 1.0f, 0.8f * volume, 0);
				play(sm, SoundEvents.NOTE_BLOCK_CHIME.value(), 1.0f, 0.8f * volume, 2);
				play(sm, SoundEvents.NOTE_BLOCK_CHIME.value(), 1.26f, 0.8f * volume, 4);
				play(sm, SoundEvents.NOTE_BLOCK_CHIME.value(), 1.5f, 0.8f * volume, 6);
				play(sm, SoundEvents.NOTE_BLOCK_CHIME.value(), 2.0f, 0.8f * volume, 8);
			}
			case HUGE -> {
				play(sm, SoundEvents.NOTE_BLOCK_BELL.value(), 0.8f, 1.0f * volume, 0);
				play(sm, SoundEvents.NOTE_BLOCK_BELL.value(), 1.0f, 1.0f * volume, 3);
				play(sm, SoundEvents.NOTE_BLOCK_BELL.value(), 1.2f, 1.0f * volume, 6);
				play(sm, SoundEvents.NOTE_BLOCK_BELL.value(), 1.6f, 1.0f * volume, 9);
				play(sm, SoundEvents.FIREWORK_ROCKET_TWINKLE, 1.0f, 0.8f * volume, 10);
				play(sm, SoundEvents.PLAYER_LEVELUP, 1.3f, 0.6f * volume, 10);
			}
			case MASSIVE -> {
				play(sm, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.0f * volume, 0);
				play(sm, SoundEvents.FIREWORK_ROCKET_LAUNCH, 1.0f, 0.8f * volume, 2);
				play(sm, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 1.0f, 0.9f * volume, 14);
				play(sm, SoundEvents.FIREWORK_ROCKET_TWINKLE, 1.0f, 0.8f * volume, 22);
			}
			case MEGA -> {
				megaBase(sm, volume);
			}
			case LEGENDARY -> {
				megaBase(sm, volume);
				play(sm, SoundEvents.ENDER_DRAGON_GROWL, 1.0f, 0.5f * volume, 6);
				play(sm, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST_FAR, 0.9f, 0.9f * volume, 50);
				play(sm, SoundEvents.FIREWORK_ROCKET_TWINKLE_FAR, 1.0f, 0.9f * volume, 60);
			}
			case MYTHIC -> {
				megaBase(sm, volume);
				play(sm, SoundEvents.BEACON_ACTIVATE, 1.0f, 1.0f * volume, 0);
				play(sm, SoundEvents.RAID_HORN.value(), 1.0f, 0.5f * volume, 4);
				play(sm, SoundEvents.ENDER_DRAGON_GROWL, 1.2f, 0.4f * volume, 20);
				play(sm, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST_FAR, 0.9f, 0.9f * volume, 50);
				play(sm, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 1.1f, 0.9f * volume, 70);
				play(sm, SoundEvents.FIREWORK_ROCKET_TWINKLE_FAR, 1.0f, 0.9f * volume, 80);
			}
			case GODLIKE -> {
				megaBase(sm, volume);
				play(sm, SoundEvents.END_PORTAL_SPAWN, 1.0f, 0.8f * volume, 0);
				play(sm, SoundEvents.ENDER_DRAGON_DEATH, 1.0f, 0.45f * volume, 2);
				play(sm, SoundEvents.BEACON_ACTIVATE, 0.8f, 1.0f * volume, 6);
				play(sm, SoundEvents.RAID_HORN.value(), 0.9f, 0.5f * volume, 10);
				for (int i = 0; i < 8; i++) {
					play(sm, i % 2 == 0 ? SoundEvents.FIREWORK_ROCKET_LARGE_BLAST : SoundEvents.FIREWORK_ROCKET_LARGE_BLAST_FAR,
							0.85f + i * 0.05f, 0.9f * volume, 50 + i * 12);
				}
				play(sm, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.0f * volume, 120);
				play(sm, SoundEvents.FIREWORK_ROCKET_TWINKLE_FAR, 1.0f, 0.9f * volume, 140);
			}
		}
	}

	/** Shared core of every cinematic sound (MEGA and up). */
	private static void megaBase(SoundManager sm, float volume) {
		play(sm, SoundEvents.TOTEM_USE, 1.0f, 0.8f * volume, 0);
		play(sm, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.0f * volume, 4);
		play(sm, SoundEvents.FIREWORK_ROCKET_LAUNCH, 1.0f, 0.8f * volume, 8);
		play(sm, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 1.0f, 1.0f * volume, 20);
		play(sm, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST_FAR, 1.1f, 0.9f * volume, 28);
		// "ding" when the amount finishes counting up (~2s in)
		play(sm, SoundEvents.PLAYER_LEVELUP, 1.0f, 0.9f * volume, 40);
		play(sm, SoundEvents.FIREWORK_ROCKET_TWINKLE, 1.0f, 0.9f * volume, 42);
	}

	private static void play(SoundManager sm, SoundEvent event, float pitch, float volume, int delayTicks) {
		SimpleSoundInstance instance = SimpleSoundInstance.forUI(event, pitch, Math.min(volume, 1.0f));
		if (delayTicks <= 0) {
			sm.play(instance);
		} else {
			sm.playDelayed(instance, delayTicks);
		}
	}
}
