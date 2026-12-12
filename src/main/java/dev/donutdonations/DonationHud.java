package dev.donutdonations;

import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Matrix3x2fStack;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/** Owns every donation on screen: the toast stack (top-right), the big cinematics and the world effects. */
public final class DonationHud {
	private static final int TOAST_H = 40;
	private static final int TOAST_GAP = 4;
	private static final int HEAD = 28;
	private static final long INTRO_MS = 350;
	private static final long OUTRO_MS = 300;
	private static final int MONEY_GREEN = 0xFF5CFF6E;
	private static final int MAX_QUEUE = 100;

	static final class Donation {
		final String name;
		final double amount;
		final Tier tier;
		final DonorHead head;
		final String amountText;
		final int seed;
		boolean soundPlayed;
		long start = -1;
		float y = Float.NaN;
		boolean burstDone;

		Donation(String name, double amount, Tier tier, int seed) {
			this.name = name;
			this.amount = amount;
			this.tier = tier;
			this.head = DonorHead.of(name);
			this.amountText = Money.format(amount);
			this.seed = seed;
		}

		long duration(DonationConfig cfg) {
			return (long) (tier.toastMs * cfg.toastDurationMultiplier);
		}
	}

	static final class Cinematic {
		final Donation d;
		final long start;
		final long duration;
		final long[] lightning;
		long nextFirework;
		boolean countDone;
		float rainAccumulator;
		float streakAccumulator;

		Cinematic(Donation d, long start, Random random) {
			this.d = d;
			this.start = start;
			this.duration = d.tier.cinematicMs;
			int strikes = d.tier.atLeast(Tier.GODLIKE) ? 9 : d.tier.atLeast(Tier.MYTHIC) ? 5 : 0;
			this.lightning = new long[strikes];
			for (int i = 0; i < strikes; i++) {
				lightning[i] = 200 + (long) (random.nextFloat() * (duration - 1200));
			}
			this.nextFirework = 500;
		}
	}

	private final Deque<Donation> toastQueue = new ArrayDeque<>();
	private final List<Donation> toasts = new ArrayList<>();
	private final Deque<Donation> cinematicQueue = new ArrayDeque<>();
	private Cinematic cinematic;
	private final ScreenParticles particles = new ScreenParticles();
	private final Random random = new Random();
	private long lastFrame = -1;
	private int screenW = 320;
	private int screenH = 240;

	private long worldFxUntil;
	private Tier worldFxTier = Tier.TIP;

	// ================================================================ input

	public void submit(String name, double amount) {
		DonationConfig cfg = DonutDonationsClient.config();
		Tier tier = Tier.of(amount);
		Donation d = new Donation(name, amount, tier, random.nextInt());
		if (tier.hasCinematic() && cfg.cinematics) {
			if (cinematicQueue.size() < MAX_QUEUE) cinematicQueue.add(d);
		} else {
			if (toastQueue.size() < MAX_QUEUE) toastQueue.add(d);
		}
	}

	public void clear() {
		toastQueue.clear();
		toasts.clear();
		cinematicQueue.clear();
		cinematic = null;
		particles.clear();
		worldFxUntil = 0;
	}

	public int pending() {
		return toastQueue.size() + cinematicQueue.size() + (cinematic != null ? 1 : 0);
	}

	// ================================================================ state

	private void show(Donation d, long now) {
		d.start = now;
		toasts.add(d);
		if (!d.soundPlayed) {
			d.soundPlayed = true;
			d.tier.playSound(DonutDonationsClient.config().volume);
			startWorldFx(d.tier, now);
		}
	}

	private void startCinematic(Donation d, long now) {
		cinematic = new Cinematic(d, now, random);
		d.soundPlayed = true;
		d.tier.playSound(DonutDonationsClient.config().volume);
		startWorldFx(d.tier, now);
		if (DonutDonationsClient.config().totemAnimation) {
			Minecraft mc = Minecraft.getInstance();
			if (mc.player != null) {
				mc.player.displayItemActivation(new ItemStack(Items.TOTEM_OF_UNDYING));
			}
		}
	}

	private void update(long now) {
		DonationConfig cfg = DonutDonationsClient.config();
		toasts.removeIf(d -> now - d.start > d.duration(cfg) + OUTRO_MS);

		if (cinematic != null && now - cinematic.start >= cinematic.duration) {
			// the big animation "lands" in the corner as a normal toast
			toastQueue.addFirst(cinematic.d);
			cinematic = null;
		}
		if (cinematic == null && !cinematicQueue.isEmpty()) {
			startCinematic(cinematicQueue.poll(), now);
		}
		while (toasts.size() < cfg.maxToasts && !toastQueue.isEmpty()) {
			show(toastQueue.poll(), now);
		}
	}

	// ================================================================ rendering

	public void render(GuiGraphicsExtractor g, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		long now = Util.getMillis();
		float dt = lastFrame < 0 ? 0f : Math.min(0.05f, Math.max(0f, (now - lastFrame) / 1000f));
		lastFrame = now;
		screenW = g.guiWidth();
		screenH = g.guiHeight();

		update(now);
		if (toasts.isEmpty() && cinematic == null && particles.isEmpty()) return;

		particles.update(dt);
		if (cinematic != null) {
			renderCinematic(g, mc.font, now, dt); // draws particles itself, behind the head and text
		} else {
			particles.draw(g);
		}

		DonationConfig cfg = DonutDonationsClient.config();
		float targetY = cfg.offsetY;
		for (Donation d : toasts) {
			if (Float.isNaN(d.y)) d.y = targetY;
			d.y += (targetY - d.y) * Math.min(1f, dt * 12f);
			renderToast(g, mc.font, d, now, cfg);
			targetY += TOAST_H + TOAST_GAP;
		}
	}

	private int toastWidth(Font font, Donation d) {
		int nameW = font.width(Component.literal(d.name).withStyle(ChatFormatting.BOLD));
		int amountW = font.width("donated " + d.amountText);
		int labelW = (int) Math.ceil(font.width(d.tier.label) * 0.75f);
		int text = Math.max(nameW, Math.max(amountW, labelW));
		return Math.max(140, 6 + HEAD + 7 + text + 8);
	}

	private int borderColor(Donation d, long now) {
		Tier t = d.tier;
		if (t.rainbow()) return Fx.rainbow(now, d.seed * 0.001f);
		if (t.atLeast(Tier.MEGA)) {
			float pulse = 0.5f + 0.5f * (float) Math.sin(now / 160.0);
			return Fx.lerpColor(t.color, 0xFFFFFFFF, pulse * 0.6f);
		}
		if (t == Tier.TIP) return 0x70FFFFFF;
		return t.color;
	}

	private void renderToast(GuiGraphicsExtractor g, Font font, Donation d, long now, DonationConfig cfg) {
		Tier tier = d.tier;
		long age = now - d.start;
		long duration = d.duration(cfg);
		int w = toastWidth(font, d);
		int h = TOAST_H;

		// slide in from the right with a little overshoot, slide back out at the end
		float slide;
		if (age < INTRO_MS) {
			slide = 1f - Fx.easeOutBack(age / (float) INTRO_MS);
		} else if (age > duration) {
			slide = Fx.easeInCubic((age - duration) / (float) OUTRO_MS);
		} else {
			slide = 0f;
		}
		int baseX = screenW - cfg.offsetX - w;
		int x = baseX + Math.round(slide * (w + cfg.offsetX + 12));
		int y = Math.round(d.y);
		int border = borderColor(d, now);

		// confetti burst out of the toast when it lands ($10M+)
		if (tier.atLeast(Tier.MASSIVE) && !d.burstDone && age > INTRO_MS * 0.6f) {
			d.burstDone = true;
			particles.confettiBurst(baseX + w / 2f, y + h / 2f, 30 + tier.level() * 8, 170f, tier.rainbow(), tier.color);
		}

		// pulsing outer glow ($1M+)
		if (tier.atLeast(Tier.HUGE)) {
			float pulse = 0.55f + 0.45f * (float) Math.sin(now / 220.0);
			Fx.glow(g, x, y, w, h, border, pulse, tier.atLeast(Tier.MEGA) ? 6 : 4);
		}

		// background
		if (tier.atLeast(Tier.MASSIVE)) {
			g.fillGradient(x, y, x + w, y + h, Fx.lerpColor(0xF0101016, Fx.withAlpha(border, 0.94f), 0.28f), 0xF0101016);
		} else {
			g.fill(x, y, x + w, y + h, 0xE6101016);
		}

		g.enableScissor(x + 1, y + 1, x + w - 1, y + h - 1);
		// spinning rays behind the head ($10M+)
		if (tier.atLeast(Tier.MASSIVE)) {
			Fx.rays(g, x + 6 + HEAD / 2f, y + 6 + HEAD / 2f, 10, 34, 5, now / 650f, tier.color, 0.85f, tier.rainbow(), now);
		}
		// shine sweeping across the toast ($100K+)
		if (tier.atLeast(Tier.BIG)) {
			long cycle = tier.atLeast(Tier.MEGA) ? 1400 : 2600;
			float p = ((now - d.start) % cycle) / (float) cycle;
			float sx = x - 30 + (w + 60) * p;
			Matrix3x2fStack pose = g.pose();
			pose.pushMatrix();
			pose.translate(sx, y + h / 2f);
			pose.rotate(0.35f);
			g.fill(-7, -h, 7, h, 0x16FFFFFF);
			g.fill(-3, -h, 3, h, 0x22FFFFFF);
			pose.popMatrix();
		}
		g.disableScissor();

		// border + accent bar
		g.outline(x, y, w, h, border);
		g.fill(x, y, x + 2, y + h, border);

		// head (+ frame from $10K)
		int hx = x + 6, hy = y + 6;
		if (tier.atLeast(Tier.SWEET)) g.outline(hx - 1, hy - 1, HEAD + 2, HEAD + 2, border);
		d.head.draw(g, hx, hy, HEAD);

		// text
		int tx = hx + HEAD + 7;
		Component name = Component.literal(d.name).withStyle(ChatFormatting.BOLD);
		if (tier.rainbow()) {
			int cx = tx;
			for (int i = 0; i < d.name.length(); i++) {
				Component ch = Component.literal(String.valueOf(d.name.charAt(i))).withStyle(ChatFormatting.BOLD);
				g.text(font, ch, cx, y + 5, Fx.rainbow(now, -i * 0.07f), true);
				cx += font.width(ch);
			}
		} else {
			g.text(font, name, tx, y + 5, tier == Tier.TIP ? 0xFFFFFFFF : tier.color, true);
		}
		String donated = "donated ";
		g.text(font, donated, tx, y + 16, 0xFFD8D8D8, true);
		g.text(font, d.amountText, tx + font.width(donated), y + 16, MONEY_GREEN, true);

		Matrix3x2fStack pose = g.pose();
		pose.pushMatrix();
		pose.translate(tx, y + 28);
		pose.scale(0.75f, 0.75f);
		g.text(font, tier.label, 0, 0, Fx.withAlpha(tier == Tier.TIP ? 0xFFA0A0A0 : border, 0.9f), true);
		pose.popMatrix();

		// twinkling sparkles around the edge ($10K+)
		if (tier.atLeast(Tier.SWEET)) {
			int count = 4 + tier.level() * 2;
			int perimeter = 2 * (w + h);
			for (int k = 0; k < count; k++) {
				int hash = (d.seed * 31 + k * 7919) & 0x7FFFFFFF;
				float tw = (float) Math.sin(now / (180.0 + (hash % 120)) + k * 1.7);
				if (tw <= 0.2f) continue;
				int pos = (int) (((hash % 1000) / 1000f * perimeter + now / 40f) % perimeter);
				int px, py;
				if (pos < w) {
					px = x + pos;
					py = y;
				} else if (pos < w + h) {
					px = x + w;
					py = y + (pos - w);
				} else if (pos < 2 * w + h) {
					px = x + w - (pos - w - h);
					py = y + h;
				} else {
					px = x;
					py = y + h - (pos - 2 * w - h);
				}
				int c = Fx.withAlpha(k % 3 == 0 ? 0xFFFFFFFF : border, tw);
				g.fill(px - 1, py, px + 2, py + 1, c);
				g.fill(px, py - 1, px + 1, py + 2, c);
			}
		}
	}

	private void renderCinematic(GuiGraphicsExtractor g, Font font, long now, float dt) {
		Cinematic c = cinematic;
		Donation d = c.d;
		Tier tier = d.tier;
		int lvl = tier.level() - Tier.MEGA.level(); // 0 (MEGA) .. 3 (GODLIKE)
		boolean rainbow = tier.rainbow();
		long t = now - c.start;
		long dur = c.duration;
		int w = screenW, h = screenH;
		float k = Math.max(0.6f, Math.min(1.4f, h / 300f));

		float exit = Fx.progress(t, dur - 700, 700);
		float fade = 1f - Fx.easeInCubic(exit);
		long countStart = 600, countEnd = 2000;

		// darken + vignette
		float dark = Fx.easeOutCubic(Fx.progress(t, 0, 350)) * (0.52f + 0.07f * lvl) * fade;
		g.fill(0, 0, w, h, Fx.argb(dark, 0x000000));
		g.fillGradient(0, 0, w, h / 3, Fx.argb(dark * 0.8f, 0x000000), 0x00000000);
		g.fillGradient(0, h - h / 3, w, h, 0x00000000, Fx.argb(dark * 0.8f, 0x000000));
		if (tier.atLeast(Tier.GODLIKE)) {
			g.fill(0, 0, w, h, Fx.argb(0.07f * fade, Fx.rainbow(now, 0f)));
		}

		// opening flash
		float flash = 1f - Fx.progress(t, 0, 450);
		if (flash > 0f) g.fill(0, 0, w, h, Fx.argb(flash * 0.85f, 0xFFFFFF));
		// lightning flashes ($1B+)
		for (long strike : c.lightning) {
			long since = t - strike;
			if (since >= 0 && since < 140) {
				g.fill(0, 0, w, h, Fx.argb((1f - since / 140f) * 0.45f * fade, 0xE8F4FF));
			}
		}

		// screen shake ($500M+)
		float shakeX = 0, shakeY = 0;
		if (tier.atLeast(Tier.LEGENDARY)) {
			float amp = (2.5f + lvl) * Math.max(0f, 1f - t / 1400f);
			long sincePop = t - countEnd;
			if (sincePop >= 0 && sincePop < 450) amp += (3f + lvl) * (1f - sincePop / 450f);
			shakeX = (float) (Math.sin(t * 0.093) + Math.sin(t * 0.21)) * amp * 0.5f;
			shakeY = (float) (Math.cos(t * 0.087) + Math.sin(t * 0.17)) * amp * 0.5f;
		}

		float cx = w / 2f + shakeX;
		int headSize = Math.round((56 + lvl * 8) * k);
		float titleScale0 = (2.4f + lvl * 0.25f) * k;
		float nameScale = 1.5f * k;
		float amountScale0 = (2.6f + lvl * 0.3f) * k;
		float blockH = 10 * titleScale0 + 8 * k + headSize + 6 * k + 9 * nameScale + 6 * k + 9 * amountScale0;
		float top = (h - blockH) / 2f + shakeY;
		float titleY = top + 5 * titleScale0;
		float headCy = top + 10 * titleScale0 + 8 * k + headSize / 2f;
		float nameY = headCy + headSize / 2f + 6 * k + 4.5f * nameScale;
		float amountY = nameY + 4.5f * nameScale + 6 * k + 4.5f * amountScale0;

		// warp starfield ($5B)
		if (tier.atLeast(Tier.GODLIKE) && exit <= 0f) {
			c.streakAccumulator += dt * 180f;
			while (c.streakAccumulator >= 1f) {
				c.streakAccumulator -= 1f;
				float a = random.nextFloat() * 6.283f;
				float s = 60f + random.nextFloat() * 160f;
				int col = random.nextFloat() < 0.5f ? 0xFFFFFFFF : Fx.hsv(random.nextFloat(), 0.5f, 1f);
				particles.streak(cx + (float) Math.cos(a) * 12f, headCy + (float) Math.sin(a) * 12f,
						(float) Math.cos(a) * s, (float) Math.sin(a) * s, col);
			}
		}

		// god rays
		float rayIn = Fx.easeOutBack(Fx.progress(t, 80, 650));
		float rayLen = Math.max(w, h) * (0.55f + 0.08f * lvl) * rayIn;
		int rayCount = 12 + lvl * 4;
		float spin = t / 1000f * (0.5f + 0.15f * lvl);
		Fx.rays(g, cx, headCy, rayCount, rayLen, rayLen * 0.07f, spin, tier.color, 0.9f * fade, rainbow, now);
		if (tier.atLeast(Tier.LEGENDARY)) {
			Fx.rays(g, cx, headCy, rayCount, rayLen * 0.7f, rayLen * 0.045f, -spin * 1.6f, 0xFFFFFFFF, 0.55f * fade, false, now);
		}

		// halo behind the head
		float halo = headSize * (0.85f + 0.06f * (float) Math.sin(t / 200.0)) * Fx.easeOutBack(Fx.progress(t, 150, 600));
		for (int i = 0; i < 4; i++) {
			int col = rainbow ? Fx.rainbow(now, i * 0.1f) : tier.color;
			Fx.ring(g, cx, headCy, halo + i * 3 * k, 2f, Fx.withAlpha(col, (0.6f - i * 0.13f) * fade));
		}

		// shockwaves: at the count "pop" ($500M+), repeating ($1B+)
		if (tier.atLeast(Tier.LEGENDARY)) {
			long interval = tier.atLeast(Tier.MYTHIC) ? (tier.atLeast(Tier.GODLIKE) ? 700 : 1100) : Long.MAX_VALUE / 4;
			for (long ts = countEnd; ts < dur - 700; ts += interval) {
				long since = t - ts;
				if (since < 0) break;
				if (since > 900) continue;
				float rp = since / 900f;
				int col = rainbow ? Fx.rainbow(now, rp) : tier.color;
				Fx.ring(g, cx, headCy, headSize * 0.6f + rp * Math.max(w, h) * 0.6f, 3f * (1f - rp) + 1f,
						Fx.withAlpha(col, (1f - rp) * 0.9f));
				if (interval > dur) break;
			}
		}

		// confetti rain
		if (exit <= 0f) {
			c.rainAccumulator += dt * (35f + lvl * 30f);
			int n = (int) c.rainAccumulator;
			if (n > 0) {
				c.rainAccumulator -= n;
				particles.rain(w, n, rainbow, tier.color);
			}
		}

		// fireworks ($500M+)
		if (tier.atLeast(Tier.LEGENDARY) && exit <= 0f && t >= c.nextFirework) {
			long interval = tier.atLeast(Tier.GODLIKE) ? 260 : tier.atLeast(Tier.MYTHIC) ? 450 : 700;
			c.nextFirework = t + interval;
			float fx = w * (0.1f + random.nextFloat() * 0.8f);
			float fy = h * (0.08f + random.nextFloat() * 0.5f);
			particles.firework(fx, fy, 36 + lvl * 8, 70f + lvl * 15f,
					Fx.hsv(random.nextFloat(), 0.8f, 1f), rainbow);
		}

		// amount count-up finished: big pop
		if (!c.countDone && t >= countEnd) {
			c.countDone = true;
			particles.confettiBurst(cx, amountY, 80 + lvl * 30, 240f + lvl * 30f, rainbow, tier.color);
			if (tier.atLeast(Tier.LEGENDARY)) {
				particles.firework(cx, headCy, 60, 120f, tier.color, rainbow);
			}
		}

		// particles go behind the head and text so the donor's name and amount stay readable
		particles.draw(g);

		// dark backing behind name + amount
		float backIn = Fx.easeOutCubic(Fx.progress(t, 550, 350)) * fade;
		if (backIn > 0.01f) {
			int backW = Math.round(Math.min(w * 0.96f, Math.max(font.width(d.name) * nameScale,
					font.width(d.amountText) * amountScale0) + 24 * k) * backIn);
			int backTop = Math.round(nameY - 4.5f * nameScale - 4 * k);
			int backBottom = Math.round(amountY + 4.5f * amountScale0 + 4 * k);
			int bx = Math.round(cx - backW / 2f);
			g.fill(bx, backTop, bx + backW, backBottom, Fx.argb(0.55f * backIn, 0x000000));
			int edge = rainbow ? Fx.rainbow(now, 0.5f) : tier.color;
			g.fill(bx, backTop, bx + backW, backTop + 1, Fx.withAlpha(edge, 0.8f * backIn));
			g.fill(bx, backBottom - 1, bx + backW, backBottom, Fx.withAlpha(edge, 0.8f * backIn));
		}

		Matrix3x2fStack pose = g.pose();

		// head: elastic pop-in, gentle bob, then flies to the corner as the toast takes over
		float headIn = Fx.easeOutElastic(Fx.progress(t, 150, 900));
		float bob = (float) Math.sin(t / 300.0) * 3f * k;
		float hxPos = cx, hyPos = headCy + bob, hScale = headIn;
		if (exit > 0f) {
			float e = Fx.easeInCubic(exit);
			DonationConfig cfg = DonutDonationsClient.config();
			int toastW = toastWidth(font, d);
			float tx = w - cfg.offsetX - toastW + 6 + HEAD / 2f;
			float ty = cfg.offsetY + 6 + HEAD / 2f;
			hxPos = cx + (tx - cx) * e;
			hyPos = (headCy + bob) + (ty - (headCy + bob)) * e;
			hScale = headIn + (HEAD / (float) headSize - headIn) * e;
		}
		long sincePop = t - countEnd;
		if (sincePop >= 0 && sincePop < 300) hScale *= 1f + 0.12f * (1f - sincePop / 300f);
		if (hScale > 0.01f) {
			pose.pushMatrix();
			pose.translate(hxPos, hyPos);
			pose.scale(hScale, hScale);
			int half = headSize / 2;
			int frame = rainbow ? Fx.rainbow(now, 0f) : tier.color;
			g.fill(-half - 3, -half - 3, half + 3, half + 3, Fx.withAlpha(0xFF000000, 0.6f));
			g.outline(-half - 2, -half - 2, headSize + 4, headSize + 4, frame);
			g.outline(-half - 3, -half - 3, headSize + 6, headSize + 6, Fx.withAlpha(frame, 0.5f));
			d.head.draw(g, -half, -half, headSize);
			pose.popMatrix();
		}

		// title
		float titleIn = Fx.easeOutBack(Fx.progress(t, 350, 450));
		float titleScale = titleScale0 * titleIn * (1f + 0.04f * (float) Math.sin(t / 150.0));
		int titleW = font.width(tier.label);
		if (titleW * titleScale > w * 0.94f) titleScale = w * 0.94f / titleW;
		if (titleScale > 0.05f) {
			if (rainbow) {
				Fx.rainbowCentered(g, font, tier.label, cx, titleY, titleScale, fade, now, true);
			} else {
				int col = tier.atLeast(Tier.LEGENDARY)
						? Fx.lerpColor(tier.color, 0xFFFFFFFF, 0.5f + 0.5f * (float) Math.sin(t / 120.0))
						: tier.color;
				Fx.centered(g, font, tier.label, cx, titleY, titleScale, Fx.withAlpha(col, fade));
			}
		}

		// donor name
		float nameIn = Fx.progress(t, 550, 350);
		if (nameIn > 0f) {
			float ns = nameScale * Fx.easeOutBack(nameIn);
			int nw = font.width(d.name);
			if (nw * ns > w * 0.9f) ns = w * 0.9f / nw;
			Fx.centered(g, font, d.name, cx, nameY, ns, Fx.withAlpha(0xFFFFFFFF, nameIn * fade));
		}

		// amount counting up
		float countP = Fx.easeOutCubic(Fx.progress(t, countStart, countEnd - countStart));
		if (t >= countStart) {
			String amountText = countP >= 1f ? d.amountText : Money.format(d.amount * countP);
			float as = amountScale0;
			if (sincePop >= 0 && sincePop < 350) as *= 1f + 0.3f * (1f - sincePop / 350f);
			int aw = font.width(amountText);
			if (aw * as > w * 0.94f) as = w * 0.94f / aw;
			if (rainbow && countP >= 1f) {
				Fx.rainbowCentered(g, font, amountText, cx, amountY, as, fade, now, false);
			} else {
				Fx.centered(g, font, amountText, cx, amountY, as, Fx.withAlpha(MONEY_GREEN, fade));
			}
		}
	}

	// ================================================================ world particles (client-side only)

	private void startWorldFx(Tier tier, long now) {
		DonationConfig cfg = DonutDonationsClient.config();
		if (!cfg.worldParticles || !tier.atLeast(Tier.BIG)) return;
		long ms = switch (tier) {
			case BIG -> 1000;
			case HUGE -> 1500;
			case MASSIVE -> 2000;
			case MEGA -> 3000;
			case LEGENDARY -> 4000;
			case MYTHIC -> 5000;
			default -> 7000;
		};
		// keep the strongest effect that is still running, and extend the timer
		if (now > worldFxUntil || tier.atLeast(worldFxTier)) worldFxTier = tier;
		worldFxUntil = Math.max(worldFxUntil, now + ms);
		Minecraft mc = Minecraft.getInstance();
		if (tier.atLeast(Tier.MASSIVE) && mc.player != null) {
			mc.particleEngine.createTrackingEmitter(mc.player, ParticleTypes.TOTEM_OF_UNDYING, tier.atLeast(Tier.MEGA) ? 40 : 20);
		}
	}

	/** Called every client tick. */
	public void tick(Minecraft mc) {
		long now = Util.getMillis();
		if (now > worldFxUntil) {
			worldFxTier = Tier.TIP;
			return;
		}
		LocalPlayer player = mc.player;
		ClientLevel level = mc.level;
		if (player == null || level == null || mc.isPaused()) return;
		Tier t = worldFxTier;
		spawnRing(level, player, ParticleTypes.HAPPY_VILLAGER, 3, 0.05);
		if (t.atLeast(Tier.HUGE)) {
			spawnRing(level, player, ParticleTypes.ENCHANT, 6, 0.1);
			spawnRing(level, player, ParticleTypes.END_ROD, 1, 0.08);
		}
		if (t.atLeast(Tier.MASSIVE)) spawnRing(level, player, ParticleTypes.WAX_ON, 3, 0.1);
		if (t.atLeast(Tier.MEGA)) {
			spawnRing(level, player, ParticleTypes.FIREWORK, 4, 0.15);
			spawnRing(level, player, ParticleTypes.TOTEM_OF_UNDYING, 4, 0.25);
		}
		if (t.atLeast(Tier.MYTHIC)) {
			spawnRing(level, player, ParticleTypes.ELECTRIC_SPARK, 5, 0.2);
			spawnRing(level, player, ParticleTypes.GLOW, 3, 0.1);
		}
		if (t.atLeast(Tier.GODLIKE)) spawnRing(level, player, ParticleTypes.END_ROD, 6, 0.3);
	}

	private void spawnRing(ClientLevel level, LocalPlayer player, ParticleOptions type, int count, double speed) {
		for (int i = 0; i < count; i++) {
			double a = random.nextDouble() * Math.PI * 2;
			double r = 0.8 + random.nextDouble() * 0.9;
			double x = player.getX() + Math.cos(a) * r;
			double z = player.getZ() + Math.sin(a) * r;
			double y = player.getY() + random.nextDouble() * 2.2;
			level.addParticle(type, x, y, z, Math.cos(a) * speed * 0.3, speed + random.nextDouble() * speed, Math.sin(a) * speed * 0.3);
		}
	}
}
