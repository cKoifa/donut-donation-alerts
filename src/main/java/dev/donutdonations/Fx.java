package dev.donutdonations;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.joml.Matrix3x2fStack;

/** Colour, easing and drawing helpers. */
public final class Fx {
	private Fx() {
	}

	// ---------------------------------------------------------------- colours

	public static int alpha(int argb) {
		return (argb >>> 24) & 0xFF;
	}

	public static int withAlpha(int argb, float alphaMul) {
		float a = alpha(argb) / 255f * clamp01(alphaMul);
		return ((int) (a * 255f + 0.5f) << 24) | (argb & 0x00FFFFFF);
	}

	public static int argb(float a, int rgb) {
		return ((int) (clamp01(a) * 255f + 0.5f) << 24) | (rgb & 0x00FFFFFF);
	}

	public static int lerpColor(int c1, int c2, float t) {
		t = clamp01(t);
		int a = (int) (alpha(c1) + (alpha(c2) - alpha(c1)) * t);
		int r = (int) (((c1 >> 16) & 0xFF) + (((c2 >> 16) & 0xFF) - ((c1 >> 16) & 0xFF)) * t);
		int gr = (int) (((c1 >> 8) & 0xFF) + (((c2 >> 8) & 0xFF) - ((c1 >> 8) & 0xFF)) * t);
		int b = (int) ((c1 & 0xFF) + ((c2 & 0xFF) - (c1 & 0xFF)) * t);
		return (a << 24) | (r << 16) | (gr << 8) | b;
	}

	/** Opaque colour from hue/saturation/value, all 0..1 (hue wraps). */
	public static int hsv(float h, float s, float v) {
		h = h - (float) Math.floor(h);
		float c = v * s;
		float x = c * (1 - Math.abs((h * 6f) % 2f - 1));
		float m = v - c;
		float r, g, b;
		int sector = (int) (h * 6f) % 6;
		switch (sector) {
			case 0 -> { r = c; g = x; b = 0; }
			case 1 -> { r = x; g = c; b = 0; }
			case 2 -> { r = 0; g = c; b = x; }
			case 3 -> { r = 0; g = x; b = c; }
			case 4 -> { r = x; g = 0; b = c; }
			default -> { r = c; g = 0; b = x; }
		}
		return 0xFF000000 | ((int) ((r + m) * 255) << 16) | ((int) ((g + m) * 255) << 8) | (int) ((b + m) * 255);
	}

	public static int rainbow(long timeMs, float offset) {
		return hsv(timeMs / 2000f + offset, 0.7f, 1f);
	}

	// ---------------------------------------------------------------- easing

	public static float clamp01(float v) {
		return v < 0 ? 0 : (v > 1 ? 1 : v);
	}

	public static float progress(long elapsed, long start, long duration) {
		if (duration <= 0) return 1f;
		return clamp01((elapsed - start) / (float) duration);
	}

	public static float easeOutCubic(float t) {
		t = clamp01(t);
		float f = 1 - t;
		return 1 - f * f * f;
	}

	public static float easeInCubic(float t) {
		t = clamp01(t);
		return t * t * t;
	}

	public static float easeOutBack(float t) {
		t = clamp01(t);
		float c1 = 1.70158f, c3 = c1 + 1f;
		float f = t - 1f;
		return 1f + c3 * f * f * f + c1 * f * f;
	}

	public static float easeOutElastic(float t) {
		t = clamp01(t);
		if (t == 0f || t == 1f) return t;
		return (float) (Math.pow(2, -10 * t) * Math.sin((t * 10 - 0.75) * (2 * Math.PI / 3)) + 1);
	}

	// ---------------------------------------------------------------- shapes

	/** Light rays spinning around a point. Each ray widens and fades towards its tip. */
	public static void rays(GuiGraphicsExtractor g, float cx, float cy, int count, float length, float width,
							float angle, int color, float alpha, boolean rainbow, long time) {
		if (alpha <= 0.01f || length < 1f) return;
		Matrix3x2fStack pose = g.pose();
		int segments = 4;
		for (int i = 0; i < count; i++) {
			int c = rainbow ? hsv(time / 2500f + i / (float) count, 0.65f, 1f) : color;
			pose.pushMatrix();
			pose.translate(cx, cy);
			pose.rotate(angle + (float) (i * 2 * Math.PI / count));
			for (int s = 0; s < segments; s++) {
				float y0 = length * s / segments;
				float y1 = length * (s + 1) / segments;
				float w = width * (s + 1) / segments;
				float a0 = alpha * (1f - s / (float) segments) * 0.55f;
				float a1 = alpha * (1f - (s + 1) / (float) segments) * 0.55f;
				int top = withAlpha(c, a0);
				int bottom = withAlpha(c, a1);
				g.fillGradient(Math.round(-w), Math.round(y0), Math.round(w), Math.round(y1), top, bottom);
			}
			pose.popMatrix();
		}
	}

	/** Ring made of short rotated dashes (shockwaves, halos). */
	public static void ring(GuiGraphicsExtractor g, float cx, float cy, float radius, float thickness, int color) {
		if (alpha(color) < 4 || radius < 1f) return;
		Matrix3x2fStack pose = g.pose();
		int dashes = Math.max(24, Math.min(160, (int) (radius * 0.9f)));
		float dashLen = (float) (2 * Math.PI * radius / dashes) * 0.6f + 1f;
		for (int i = 0; i < dashes; i++) {
			float a = (float) (i * 2 * Math.PI / dashes);
			pose.pushMatrix();
			pose.translate(cx + (float) Math.cos(a) * radius, cy + (float) Math.sin(a) * radius);
			pose.rotate(a + (float) (Math.PI / 2));
			pose.scale(dashLen / 2f, thickness / 2f);
			g.fill(-1, -1, 1, 1, color);
			pose.popMatrix();
		}
	}

	/** Glow made of stacked translucent outlines around a rectangle. */
	public static void glow(GuiGraphicsExtractor g, int x, int y, int w, int h, int color, float strength, int size) {
		for (int i = 1; i <= size; i++) {
			float a = strength * (1f - (i - 1) / (float) size) * 0.45f;
			int c = withAlpha(color, a);
			if (alpha(c) < 4) continue;
			g.outline(x - i, y - i, w + i * 2, h + i * 2, c);
		}
	}

	// ---------------------------------------------------------------- text

	/** Draws text centred on (cx, cy) at the given scale. */
	public static void centered(GuiGraphicsExtractor g, Font font, String text, float cx, float cy, float scale, int color) {
		if (alpha(color) < 6) return;
		Matrix3x2fStack pose = g.pose();
		pose.pushMatrix();
		pose.translate(cx, cy);
		pose.scale(scale, scale);
		int w = font.width(text);
		g.text(font, text, -w / 2, -font.lineHeight / 2, color, true);
		pose.popMatrix();
	}

	/** Centred text where every letter cycles through the rainbow and bobs a little. */
	public static void rainbowCentered(GuiGraphicsExtractor g, Font font, String text, float cx, float cy, float scale,
									   float alpha, long time, boolean wave) {
		if (alpha <= 0.02f) return;
		Matrix3x2fStack pose = g.pose();
		pose.pushMatrix();
		pose.translate(cx, cy);
		pose.scale(scale, scale);
		int total = font.width(text);
		float x = -total / 2f;
		for (int i = 0; i < text.length(); i++) {
			String ch = String.valueOf(text.charAt(i));
			int color = argb(alpha, hsv(time / 1500f - i * 0.06f, 0.7f, 1f));
			float dy = wave ? (float) Math.sin(time / 180.0 + i * 0.6) * 1.5f : 0f;
			pose.pushMatrix();
			pose.translate(x, -font.lineHeight / 2f + dy);
			g.text(font, ch, 0, 0, color, true);
			pose.popMatrix();
			x += font.width(ch);
		}
		pose.popMatrix();
	}
}
