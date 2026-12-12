package dev.donutdonations;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

public final class DonutDonationsClient implements ClientModInitializer {
	public static final String MOD_ID = "donutdonations";
	public static final Logger LOGGER = LoggerFactory.getLogger("Donut Donation Alerts");

	private static DonationConfig config;
	private static DonationParser parser;
	private static final DonationHud HUD = new DonationHud();

	// the same payment can show up in chat and in the action bar; only alert once
	private static String lastKey = "";
	private static long lastTime;

	public static DonationConfig config() {
		return config;
	}

	@Override
	public void onInitializeClient() {
		reload();

		ClientReceiveMessageEvents.GAME.register((message, overlay) -> onServerMessage(message));
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(MOD_ID, "alerts"), HUD::render);
		ClientTickEvents.END_CLIENT_TICK.register(HUD::tick);
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> registerCommands(dispatcher));

		LOGGER.info("Donut Donation Alerts ready ({} payment patterns)", parser.patternCount());
	}

	private static void reload() {
		config = DonationConfig.load();
		parser = new DonationParser(config.patterns);
	}

	private static void onServerMessage(Component message) {
		if (config == null || !config.enabled || message == null) return;
		DonationParser.Result r;
		try {
			r = parser.parse(message.getString());
		} catch (Exception e) {
			LOGGER.warn("Failed to read chat message", e);
			return;
		}
		if (r == null || r.amount() < config.minimumAmount) return;

		long now = Util.getMillis();
		String key = r.name().toLowerCase(java.util.Locale.ROOT) + "|" + r.amount();
		if (key.equals(lastKey) && now - lastTime < 1500) return;
		lastKey = key;
		lastTime = now;

		HUD.submit(r.name(), r.amount());
	}

	// ================================================================ commands

	private static void registerCommands(CommandDispatcher<FabricClientCommandSource> dispatcher) {
		dispatcher.register(literal("donationalert")
				.executes(DonutDonationsClient::help)
				.then(literal("test")
						.then(argument("amount", StringArgumentType.word())
								.executes(ctx -> test(ctx, null))
								.then(argument("player", StringArgumentType.word())
										.executes(ctx -> test(ctx, StringArgumentType.getString(ctx, "player"))))))
				.then(literal("testall").executes(DonutDonationsClient::testAll))
				.then(literal("simulate")
						.then(argument("message", StringArgumentType.greedyString())
								.executes(DonutDonationsClient::simulate)))
				.then(literal("toggle").executes(DonutDonationsClient::toggle))
				.then(literal("volume")
						.then(argument("percent", StringArgumentType.word()).executes(DonutDonationsClient::volume)))
				.then(literal("clear").executes(ctx -> {
					HUD.clear();
					feedback(ctx, Component.literal("Cleared all alerts.").withStyle(ChatFormatting.GRAY));
					return 1;
				}))
				.then(literal("reload").executes(ctx -> {
					reload();
					feedback(ctx, Component.literal("Config reloaded (" + parser.patternCount() + " patterns).").withStyle(ChatFormatting.GREEN));
					return 1;
				}))
				.then(literal("tiers").executes(DonutDonationsClient::tiers)));
	}

	private static void feedback(CommandContext<FabricClientCommandSource> ctx, Component text) {
		MutableComponent prefix = Component.literal("[Donations] ").withStyle(ChatFormatting.GOLD);
		ctx.getSource().sendFeedback(prefix.append(text));
	}

	private static String selfName() {
		Minecraft mc = Minecraft.getInstance();
		return mc.getUser().getName();
	}

	private static int help(CommandContext<FabricClientCommandSource> ctx) {
		feedback(ctx, Component.literal("Commands:").withStyle(ChatFormatting.YELLOW));
		String[] lines = {
				"/donationalert test <amount> [player]  - preview, e.g. test 100M",
				"/donationalert testall  - preview every tier",
				"/donationalert simulate <chat line>  - test a real chat message",
				"/donationalert toggle  - turn alerts on/off",
				"/donationalert volume <0-100>",
				"/donationalert tiers  - list tiers",
				"/donationalert clear  - stop all alerts",
				"/donationalert reload  - reload config/donutdonations.json"
		};
		for (String l : lines) ctx.getSource().sendFeedback(Component.literal(" " + l).withStyle(ChatFormatting.GRAY));
		return 1;
	}

	private static int test(CommandContext<FabricClientCommandSource> ctx, String player) {
		String raw = StringArgumentType.getString(ctx, "amount");
		double amount = Money.parse(raw);
		if (amount < 0 || Double.isInfinite(amount)) {
			ctx.getSource().sendError(Component.literal("Bad amount \"" + raw + "\". Try 500, 25K, 1.5M, 100M, 5B."));
			return 0;
		}
		String name = player != null ? player : selfName();
		HUD.submit(name, amount);
		Tier tier = Tier.of(amount);
		feedback(ctx, Component.literal("Testing " + Money.format(amount) + " from " + name + " (" + tier.label + ")")
				.withStyle(ChatFormatting.GRAY));
		return 1;
	}

	private static int testAll(CommandContext<FabricClientCommandSource> ctx) {
		String name = selfName();
		double[] amounts = {500, 2_500, 50_000, 250_000, 2_500_000, 25_000_000, 150_000_000, 750_000_000, 2_000_000_000D, 5_000_000_000D};
		for (double a : amounts) HUD.submit(name, a);
		feedback(ctx, Component.literal("Queued one donation for every tier. /donationalert clear to stop.").withStyle(ChatFormatting.GRAY));
		return 1;
	}

	private static int simulate(CommandContext<FabricClientCommandSource> ctx) {
		String msg = StringArgumentType.getString(ctx, "message");
		DonationParser.Result r = parser.parse(msg);
		if (r == null) {
			ctx.getSource().sendError(Component.literal("No pattern matched: \"" + DonationParser.normalize(msg) + "\""));
			return 0;
		}
		feedback(ctx, Component.literal("Matched! " + r.name() + " -> " + Money.format(r.amount())).withStyle(ChatFormatting.GREEN));
		HUD.submit(r.name(), r.amount());
		return 1;
	}

	private static int toggle(CommandContext<FabricClientCommandSource> ctx) {
		config.enabled = !config.enabled;
		config.save();
		if (!config.enabled) HUD.clear();
		feedback(ctx, Component.literal("Donation alerts " + (config.enabled ? "ON" : "OFF"))
				.withStyle(config.enabled ? ChatFormatting.GREEN : ChatFormatting.RED));
		return 1;
	}

	private static int volume(CommandContext<FabricClientCommandSource> ctx) {
		String raw = StringArgumentType.getString(ctx, "percent").replace("%", "");
		float pct;
		try {
			pct = Float.parseFloat(raw);
		} catch (NumberFormatException e) {
			ctx.getSource().sendError(Component.literal("Use a number from 0 to 100."));
			return 0;
		}
		if (Float.isNaN(pct)) pct = 100f;
		config.volume = Math.max(0f, Math.min(100f, pct)) / 100f;
		config.save();
		feedback(ctx, Component.literal("Alert volume set to " + Math.round(config.volume * 100) + "%").withStyle(ChatFormatting.GRAY));
		return 1;
	}

	private static int tiers(CommandContext<FabricClientCommandSource> ctx) {
		feedback(ctx, Component.literal("Tiers (each one adds more effects):").withStyle(ChatFormatting.YELLOW));
		for (Tier t : Tier.values()) {
			String extra = t.hasCinematic() ? "  [full-screen animation]" : "";
			if (t == Tier.GODLIKE) extra += "  [max tier]";
			ctx.getSource().sendFeedback(Component.literal(" " + Money.format(t.threshold) + "+  ")
					.withStyle(ChatFormatting.GRAY)
					.append(Component.literal(t.label).withColor(t.color & 0xFFFFFF))
					.append(Component.literal(extra).withStyle(ChatFormatting.DARK_GRAY)));
		}
		return 1;
	}
}
