package dev.donutdonations;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/** Simple 2D particle system drawn on the HUD: confetti, sparks, firework bursts, warp streaks. */
public final class ScreenParticles {
	private static final int MAX = 1800;
	public static final int CONFETTI = 0, SPARK = 1, STREAK = 2;

	private static final class P {
		float x, y, vx, vy, life, maxLife, size, rot, vrot, gravity, drag, flutter;
		int color, kind;
	}

	private final List<P> particles = new ArrayList<>();
	private final Random random = new Random();

	public boolean isEmpty() {
		return particles.isEmpty();
	}

	public void clear() {
		particles.clear();
	}

	private P add() {
		if (particles.size() >= MAX) return null;
		P p = new P();
		particles.add(p);
		return p;
	}

	public void confetti(float x, float y, float vx, float vy, int color) {
		P p = add();
		if (p == null) return;
		p.kind = CONFETTI;
		p.x = x;
		p.y = y;
		p.vx = vx;
		p.vy = vy;
		p.maxLife = p.life = 2.5f + random.nextFloat() * 2.0f;
		p.size = 2.5f + random.nextFloat() * 2.5f;
		p.rot = random.nextFloat() * 6.283f;
		p.vrot = (random.nextFloat() - 0.5f) * 12f;
		p.gravity = 140f;
		p.drag = 1.4f;
		p.flutter = random.nextFloat() * 6.283f;
		p.color = color;
	}

	public void spark(float x, float y, float vx, float vy, int color, float life, float gravity) {
		P p = add();
		if (p == null) return;
		p.kind = SPARK;
		p.x = x;
		p.y = y;
		p.vx = vx;
		p.vy = vy;
		p.maxLife = p.life = life;
		p.size = 1.5f + random.nextFloat() * 1.5f;
		p.gravity = gravity;
		p.drag = 1.8f;
		p.color = color;
	}

	public void streak(float x, float y, float vx, float vy, int color) {
		P p = add();
		if (p == null) return;
		p.kind = STREAK;
		p.x = x;
		p.y = y;
		p.vx = vx;
		p.vy = vy;
		p.maxLife = p.life = 1.6f;
		p.size = 1f + random.nextFloat();
		p.gravity = 0;
		p.drag = -1.6f; // accelerate outward
		p.color = color;
	}

	/** Burst of confetti shooting out from a point. */
	public void confettiBurst(float x, float y, int count, float speed, boolean rainbow, int baseColor) {
		for (int i = 0; i < count; i++) {
			float a = random.nextFloat() * 6.283f;
			float s = speed * (0.35f + random.nextFloat() * 0.65f);
			int c = rainbow || random.nextFloat() < 0.4f ? Fx.hsv(random.nextFloat(), 0.75f, 1f) : baseColor;
			confetti(x, y, (float) Math.cos(a) * s, (float) Math.sin(a) * s - speed * 0.35f, c);
		}
	}

	/** Firework-style spherical burst of sparks. */
	public void firework(float x, float y, int count, float speed, int color, boolean multicolor) {
		for (int i = 0; i < count; i++) {
			float a = (i / (float) count) * 6.283f + random.nextFloat() * 0.2f;
			float s = speed * (0.8f + random.nextFloat() * 0.3f);
			int c = multicolor ? Fx.hsv(random.nextFloat(), 0.8f, 1f) : color;
			spark(x, y, (float) Math.cos(a) * s, (float) Math.sin(a) * s, c, 1.1f + random.nextFloat() * 0.6f, 60f);
		}
	}

	/** Confetti falling from the top edge of the screen. */
	public void rain(int screenW, int count, boolean rainbow, int baseColor) {
		for (int i = 0; i < count; i++) {
			int c = rainbow || random.nextFloat() < 0.5f ? Fx.hsv(random.nextFloat(), 0.75f, 1f) : baseColor;
			confetti(random.nextFloat() * screenW, -8f, (random.nextFloat() - 0.5f) * 40f, 20f + random.nextFloat() * 50f, c);
		}
	}

	public void update(float dt) {
		Iterator<P> it = particles.iterator();
		while (it.hasNext()) {
			P p = it.next();
			p.life -= dt;
			if (p.life <= 0) {
				it.remove();
				continue;
			}
			float dragFactor = (float) Math.exp(-p.drag * dt);
			p.vx *= dragFactor;
			p.vy *= dragFactor;
			p.vy += p.gravity * dt;
			p.x += p.vx * dt;
			p.y += p.vy * dt;
			p.rot += p.vrot * dt;
			p.flutter += dt * 9f;
			if (p.y > 4000 || p.x < -4000 || p.x > 8000) it.remove();
		}
	}

	public void draw(GuiGraphicsExtractor g) {
		for (P p : particles) {
			float lifeFrac = p.life / p.maxLife;
			float alpha = Math.min(1f, lifeFrac * 3f);
			int color = Fx.withAlpha(p.color, alpha);
			if (Fx.alpha(color) < 6) continue;
			var pose = g.pose();
			pose.pushMatrix();
			pose.translate(p.x, p.y);
			switch (p.kind) {
				case CONFETTI -> {
					pose.rotate(p.rot);
					pose.scale(p.size * Math.max(0.15f, Math.abs((float) Math.cos(p.flutter))), p.size * 0.6f);
					g.fill(-1, -1, 1, 1, color);
				}
				case SPARK -> {
					pose.scale(p.size, p.size);
					g.fill(-1, -1, 1, 1, color);
				}
				case STREAK -> {
					float speed = (float) Math.sqrt(p.vx * p.vx + p.vy * p.vy);
					pose.rotate((float) Math.atan2(p.vy, p.vx));
					pose.scale(Math.max(2f, speed * 0.04f), p.size);
					g.fill(-1, -1, 1, 1, color);
				}
				default -> {
				}
			}
			pose.popMatrix();
		}
	}
}
