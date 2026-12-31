package com.trialchamberreset.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.trialchamberreset.ResetMode;
import com.trialchamberreset.ResetOptions;
import com.trialchamberreset.ScanSummary;
import com.trialchamberreset.TrialChamberResetService;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public final class TrialResetCommand {
	private TrialResetCommand() {
	}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("trialreset")
				.executes(ctx -> executeReset(ctx, ResetMode.ENTIRE_CHAMBER, ResetOptions.DEFAULT))
				.then(Commands.literal("entire")
						.executes(ctx -> executeReset(ctx, ResetMode.ENTIRE_CHAMBER, ResetOptions.DEFAULT))
						.then(Commands.argument("resetVaults", BoolArgumentType.bool())
								.executes(ctx -> executeReset(ctx, ResetMode.ENTIRE_CHAMBER,
										withVaults(BoolArgumentType.getBool(ctx, "resetVaults"))))))
				.then(Commands.literal("room")
						.executes(ctx -> executeReset(ctx, ResetMode.CURRENT_ROOM, ResetOptions.DEFAULT))
						.then(Commands.argument("resetVaults", BoolArgumentType.bool())
								.executes(ctx -> executeReset(ctx, ResetMode.CURRENT_ROOM,
										withVaults(BoolArgumentType.getBool(ctx, "resetVaults"))))))
				.then(Commands.literal("nearest")
						.executes(ctx -> executeReset(ctx, ResetMode.NEAREST_CHAMBER, ResetOptions.DEFAULT))
						.then(Commands.argument("resetVaults", BoolArgumentType.bool())
								.executes(ctx -> executeReset(ctx, ResetMode.NEAREST_CHAMBER,
										withVaults(BoolArgumentType.getBool(ctx, "resetVaults"))))))
				.then(Commands.literal("spawner")
						.executes(ctx -> executeReset(ctx, ResetMode.NEAREST_SPAWNER, ResetOptions.DEFAULT)))
				.then(Commands.literal("radius")
						.then(Commands.argument("blocks", IntegerArgumentType.integer(4, 128))
								.executes(ctx -> executeReset(ctx, ResetMode.CUSTOM_RADIUS,
										withRadius(IntegerArgumentType.getInteger(ctx, "blocks"), false)))
								.then(Commands.argument("resetVaults", BoolArgumentType.bool())
										.executes(ctx -> executeReset(ctx, ResetMode.CUSTOM_RADIUS,
												withRadius(
														IntegerArgumentType.getInteger(ctx, "blocks"),
														BoolArgumentType.getBool(ctx, "resetVaults")))))))
				.then(Commands.literal("status")
						.executes(TrialResetCommand::executeStatus))
		);
	}

	private static ResetOptions withVaults(boolean vaults) {
		return new ResetOptions(
				ResetOptions.DEFAULT.resetCooldownOnly(),
				vaults,
				ResetOptions.DEFAULT.clearOminous(),
				ResetOptions.DEFAULT.despawnActiveMobs(),
				ResetOptions.DEFAULT.playEffects(),
				ResetOptions.DEFAULT.customRadius(),
				ResetOptions.DEFAULT.searchChunkRadius()
		);
	}

	private static ResetOptions withRadius(int radius, boolean vaults) {
		return new ResetOptions(
				ResetOptions.DEFAULT.resetCooldownOnly(),
				vaults,
				ResetOptions.DEFAULT.clearOminous(),
				ResetOptions.DEFAULT.despawnActiveMobs(),
				ResetOptions.DEFAULT.playEffects(),
				radius,
				ResetOptions.DEFAULT.searchChunkRadius()
		);
	}

	private static int executeReset(CommandContext<CommandSourceStack> ctx, ResetMode mode, ResetOptions options) {
		ServerPlayer player = ctx.getSource().getPlayer();
		if (player == null) {
			ctx.getSource().sendFailure(Component.literal("This command must be run by a player."));
			return 0;
		}
		TrialChamberResetService.ResetOutcome outcome = TrialChamberResetService.reset(player, mode, options);
		if (outcome.success()) {
			ctx.getSource().sendSuccess(() -> Component.literal("[Trial Reset] " + outcome.message())
					.withStyle(ChatFormatting.GREEN), false);
			return Math.max(1, outcome.spawnersReset() + outcome.vaultsReset());
		} else {
			ctx.getSource().sendFailure(Component.literal("[Trial Reset] " + outcome.message()));
			return 0;
		}
	}

	private static int executeStatus(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = ctx.getSource().getPlayer();
		if (player == null) {
			ctx.getSource().sendFailure(Component.literal("This command must be run by a player."));
			return 0;
		}
		if (!TrialChamberResetService.hasPermission(player)) {
			ctx.getSource().sendFailure(Component.literal("[Trial Reset] Permission denied: Operator permission required on this server."));
			return 0;
		}
		ScanSummary s = TrialChamberResetService.scan(player, ResetOptions.DEFAULT);
		ctx.getSource().sendSuccess(() -> Component.literal(
				"[Trial Reset] Status: "
						+ (s.inTrialChamber() ? "Inside Trial Chamber" : "Outside Trial Chamber")
						+ " | Entire: " + s.entireCooldown() + "/" + s.entireTotal() + " on cooldown"
						+ " | Room: " + s.roomCooldown() + "/" + s.roomTotal()
						+ (s.nearestChamberDistance() >= 0
								? " | Nearest Chamber: " + s.nearestChamberDistance() + "m"
								: " | Nearest Chamber: None in range")
		).withStyle(ChatFormatting.GOLD), false);
		return 1;
	}
}
