package com.trialchamberreset;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

public final class ServerConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path CONFIG_PATH = FabricLoader.getInstance()
			.getConfigDir()
			.resolve("trialchamberreset-server.json");

	public boolean allowNonOpInSingleplayer = true;
	public boolean requireOpOnMultiplayer = true;
	public boolean allowVaultReset = true;
	public boolean loadUnloadedChamberChunks = true;
	public int maxCustomRadius = 128;
	public int maxSearchChunkRadius = 12;
	public int fallbackRoomRadius = 24;
	public int serverCooldownSeconds = 0;

	public static ServerConfig load() {
		if (Files.exists(CONFIG_PATH)) {
			try {
				String json = Files.readString(CONFIG_PATH);
				ServerConfig loaded = GSON.fromJson(json, ServerConfig.class);
				if (loaded != null) {
					loaded.sanitize();
					loaded.save();
					return loaded;
				}
			} catch (Exception e) {
				TrialChamberResetMod.LOGGER.warn("Failed to read {}, using defaults.", CONFIG_PATH, e);
			}
		}
		ServerConfig defaults = new ServerConfig();
		defaults.save();
		return defaults;
	}

	private void sanitize() {
		this.maxCustomRadius = Math.clamp(this.maxCustomRadius, 8, 256);
		this.maxSearchChunkRadius = Math.clamp(this.maxSearchChunkRadius, 2, 16);
		this.fallbackRoomRadius = Math.clamp(this.fallbackRoomRadius, 8, 64);
		this.serverCooldownSeconds = Math.max(0, this.serverCooldownSeconds);
	}

	public void save() {
		try {
			Files.createDirectories(CONFIG_PATH.getParent());
			Files.writeString(CONFIG_PATH, GSON.toJson(this));
		} catch (IOException e) {
			TrialChamberResetMod.LOGGER.warn("Failed to save {}", CONFIG_PATH, e);
		}
	}
}
