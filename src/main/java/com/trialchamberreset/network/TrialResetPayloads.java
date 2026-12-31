package com.trialchamberreset.network;

import com.trialchamberreset.ResetMode;
import com.trialchamberreset.ResetOptions;
import com.trialchamberreset.ScanSummary;
import com.trialchamberreset.TrialChamberResetMod;
import com.trialchamberreset.TrialChamberResetService;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

public final class TrialResetPayloads {
	private TrialResetPayloads() {
	}

	public record ScanRequestPayload(ResetOptions options) implements CustomPacketPayload {
		public static final Type<ScanRequestPayload> TYPE =
				new Type<>(Identifier.fromNamespaceAndPath(TrialChamberResetMod.MOD_ID, "scan_request"));

		public static final StreamCodec<RegistryFriendlyByteBuf, ScanRequestPayload> STREAM_CODEC =
				StreamCodec.composite(
						ResetOptions.STREAM_CODEC,
						ScanRequestPayload::options,
						ScanRequestPayload::new
				);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	public record ScanResponsePayload(ScanSummary summary) implements CustomPacketPayload {
		public static final Type<ScanResponsePayload> TYPE =
				new Type<>(Identifier.fromNamespaceAndPath(TrialChamberResetMod.MOD_ID, "scan_response"));

		public static final StreamCodec<RegistryFriendlyByteBuf, ScanResponsePayload> STREAM_CODEC =
				StreamCodec.composite(
						ScanSummary.STREAM_CODEC,
						ScanResponsePayload::summary,
						ScanResponsePayload::new
				);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	public record ResetRequestPayload(ResetMode mode, ResetOptions options) implements CustomPacketPayload {
		public static final Type<ResetRequestPayload> TYPE =
				new Type<>(Identifier.fromNamespaceAndPath(TrialChamberResetMod.MOD_ID, "reset_request"));

		public static final StreamCodec<RegistryFriendlyByteBuf, ResetRequestPayload> STREAM_CODEC =
				StreamCodec.composite(
						ResetMode.STREAM_CODEC,
						ResetRequestPayload::mode,
						ResetOptions.STREAM_CODEC,
						ResetRequestPayload::options,
						ResetRequestPayload::new
				);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	public record ResetResultPayload(
			boolean success,
			int spawnersReset,
			int vaultsReset,
			ResetMode mode,
			String feedbackMessage,
			ScanSummary updatedSummary
	) implements CustomPacketPayload {
		public static final Type<ResetResultPayload> TYPE =
				new Type<>(Identifier.fromNamespaceAndPath(TrialChamberResetMod.MOD_ID, "reset_result"));

		public static final StreamCodec<RegistryFriendlyByteBuf, ResetResultPayload> STREAM_CODEC =
				StreamCodec.composite(
						ByteBufCodecs.BOOL,
						ResetResultPayload::success,
						ByteBufCodecs.VAR_INT,
						ResetResultPayload::spawnersReset,
						ByteBufCodecs.VAR_INT,
						ResetResultPayload::vaultsReset,
						ResetMode.STREAM_CODEC,
						ResetResultPayload::mode,
						ByteBufCodecs.STRING_UTF8,
						ResetResultPayload::feedbackMessage,
						ScanSummary.STREAM_CODEC,
						ResetResultPayload::updatedSummary,
						ResetResultPayload::new
				);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	public static void registerTypes() {
		PayloadTypeRegistry.serverboundPlay().register(ScanRequestPayload.TYPE, ScanRequestPayload.STREAM_CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ResetRequestPayload.TYPE, ResetRequestPayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(ScanResponsePayload.TYPE, ScanResponsePayload.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(ResetResultPayload.TYPE, ResetResultPayload.STREAM_CODEC);
	}

	public static void registerServerReceivers() {
		ServerPlayNetworking.registerGlobalReceiver(ScanRequestPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			context.server().execute(() -> {
				ScanSummary summary = TrialChamberResetService.scan(player, payload.options());
				ServerPlayNetworking.send(player, new ScanResponsePayload(summary));
			});
		});

		ServerPlayNetworking.registerGlobalReceiver(ResetRequestPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			context.server().execute(() -> {
				TrialChamberResetService.ResetOutcome outcome =
						TrialChamberResetService.reset(player, payload.mode(), payload.options());
				ScanSummary updated = TrialChamberResetService.scan(player, payload.options());
				ServerPlayNetworking.send(player, new ResetResultPayload(
						outcome.success(),
						outcome.spawnersReset(),
						outcome.vaultsReset(),
						payload.mode(),
						outcome.message(),
						updated
				));
			});
		});
	}
}
