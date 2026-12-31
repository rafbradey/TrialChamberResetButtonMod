package com.trialchamberreset;

import com.trialchamberreset.command.TrialResetCommand;
import com.trialchamberreset.network.TrialResetPayloads;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class TrialChamberResetMod implements ModInitializer {
	public static final String MOD_ID = "trialchamberreset";
	public static final Logger LOGGER = LoggerFactory.getLogger("TrialChamberReset");

	private static ServerConfig serverConfig;

	@Override
	public void onInitialize() {
		serverConfig = ServerConfig.load();
		TrialResetPayloads.registerTypes();
		TrialResetPayloads.registerServerReceivers();

		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
				TrialResetCommand.register(dispatcher)
		);

		LOGGER.info("Trial Chamber Reset Button initialized (Fabric 26.4.1).");
	}

	public static ServerConfig getServerConfig() {
		if (serverConfig == null) {
			serverConfig = ServerConfig.load();
		}
		return serverConfig;
	}
}
