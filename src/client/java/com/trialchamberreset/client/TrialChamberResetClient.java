package com.trialchamberreset.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.trialchamberreset.ResetMode;
import com.trialchamberreset.TrialChamberResetMod;
import com.trialchamberreset.client.ui.TrialResetScreen;
import com.trialchamberreset.network.TrialResetPayloads;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

public final class TrialChamberResetClient implements ClientModInitializer {
	private static final KeyMapping.Category KEY_CATEGORY = KeyMapping.Category.register(
			Identifier.fromNamespaceAndPath(TrialChamberResetMod.MOD_ID, "main")
	);

	private static KeyMapping openMenuKey;
	private static KeyMapping quickResetKey;
	private static ClientConfig clientConfig;

	@Override
	public void onInitializeClient() {
		clientConfig = ClientConfig.load();

		openMenuKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.trialchamberreset.open_menu",
				InputConstants.Type.KEYBOARD,
				InputConstants.KEY_R,
				KEY_CATEGORY
		));

		quickResetKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.trialchamberreset.quick_reset",
				InputConstants.Type.KEYBOARD,
				InputConstants.UNKNOWN.getValue(),
				KEY_CATEGORY
		));

		ClientPlayNetworking.registerGlobalReceiver(TrialResetPayloads.ScanResponsePayload.TYPE, (payload, context) ->
				context.client().execute(() -> {
					if (context.client().gui.screen() instanceof TrialResetScreen screen) {
						screen.onScanResponse(payload.summary());
					}
				})
		);

		ClientPlayNetworking.registerGlobalReceiver(TrialResetPayloads.ResetResultPayload.TYPE, (payload, context) ->
				context.client().execute(() -> {
					Minecraft mc = context.client();
					if (mc.gui.screen() instanceof TrialResetScreen screen) {
						screen.onResetResult(payload);
						if (payload.success() && clientConfig.closeAfterReset) {
							mc.gui.setScreen(null);
						}
					}
					if (mc.player != null && clientConfig.showActionBarFeedback) {
						ChatFormatting color = payload.success() ? ChatFormatting.GREEN : ChatFormatting.RED;
						mc.player.sendOverlayMessage(Component.literal(payload.feedbackMessage()).withStyle(color));
					}
				})
		);

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (client.player == null) {
				return;
			}
			while (openMenuKey.consumeClick()) {
				if (client.gui.screen() == null) {
					client.gui.setScreen(new TrialResetScreen(clientConfig));
				}
			}
			while (quickResetKey.consumeClick()) {
				if (client.gui.screen() == null) {
					triggerQuickReset(client);
				}
			}
		});
	}

	private static void triggerQuickReset(Minecraft client) {
		if (!ClientPlayNetworking.canSend(TrialResetPayloads.ResetRequestPayload.TYPE)) {
			if (client.player != null) {
				client.player.sendOverlayMessage(Component.literal(
						"Trial Chamber Reset mod is not installed on this server."
				).withStyle(ChatFormatting.RED));
			}
			return;
		}
		ResetMode mode = clientConfig.getSelectedMode();
		ClientPlayNetworking.send(new TrialResetPayloads.ResetRequestPayload(mode, clientConfig.toResetOptions()));
	}

	public static ClientConfig getClientConfig() {
		if (clientConfig == null) {
			clientConfig = ClientConfig.load();
		}
		return clientConfig;
	}
}
