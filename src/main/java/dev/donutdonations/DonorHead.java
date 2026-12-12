package dev.donutdonations;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.component.ResolvableProfile;

import java.util.regex.Pattern;

/**
 * The donor's face. Uses the tab list skin when the donor is online (instant), otherwise looks the
 * skin up by name in the background (the default skin shows for the moment it takes to load).
 */
public final class DonorHead {
	private static final Pattern JAVA_NAME = Pattern.compile("^[A-Za-z0-9_]{1,16}$");

	private PlayerInfo info;
	private ResolvableProfile profile;

	private DonorHead() {
	}

	public static DonorHead of(String name) {
		DonorHead head = new DonorHead();
		Minecraft mc = Minecraft.getInstance();
		ClientPacketListener connection = mc.getConnection();
		if (connection != null) {
			head.info = connection.getPlayerInfoIgnoreCase(name);
		}
		if (head.info == null && JAVA_NAME.matcher(name).matches()) {
			try {
				head.profile = ResolvableProfile.createUnresolved(name);
			} catch (Exception e) {
				head.profile = null;
			}
		}
		return head;
	}

	public void draw(GuiGraphicsExtractor g, int x, int y, int size) {
		try {
			if (info != null) {
				PlayerSkin skin = info.getSkin();
				PlayerFaceExtractor.extractRenderState(g, skin, x, y, size);
				return;
			}
			if (profile != null) {
				PlayerFaceExtractor.extractRenderState(g, profile, x, y, size);
				return;
			}
		} catch (Exception e) {
			// never crash the HUD over a skin; fall back to the default skin from now on
			info = null;
			profile = null;
		}
		PlayerFaceExtractor.extractRenderState(g, DefaultPlayerSkin.getDefaultSkin(), x, y, size);
	}
}
