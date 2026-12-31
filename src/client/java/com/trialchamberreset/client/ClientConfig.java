package com.trialchamberreset.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.trialchamberreset.ResetMode;
import com.trialchamberreset.ResetOptions;
import com.trialchamberreset.TrialChamberResetMod;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

public final class ClientConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path CONFIG_PATH = FabricLoader.getInstance()
			.getConfigDir()
			.resolve("trialchamberreset-client.json");

	public String selectedMode = ResetMode.ENTIRE_CHAMBER.id();
	public boolean resetCooldownOnly = true;
	public boolean resetVaults = false;
	public boolean clearOminous = true;
	public boolean despawnActiveMobs = false;
	public boolean playEffects = true;
	public boolean closeAfterReset = false;
	public boolean showActionBarFeedback = true;
	public int customRadius = 32;
	public int searchChunkRadius = 8;

	public static ClientConfig load() {
		if (Files.exists(CONFIG_PATH)) {
			try {
				String json = Files.readString(CONFIG_PATH);
				ClientConfig loaded = GSON.fromJson(json, ClientConfig.class);
				if (loaded != null) {
					loaded.sanitize();
					return loaded;
				}
			} catch (Exception e) {
				TrialChamberResetMod.LOGGER.warn("Failed to read {}, using defaults.", CONFIG_PATH, e);
			}
		}
		ClientConfig defaults = new ClientConfig();
		defaults.save();
		return defaults;
	}

	public void resetToDefaults() {
		this.selectedMode = ResetMode.ENTIRE_CHAMBER.id();
		this.resetCooldownOnly = true;
		this.resetVaults = false;
		this.clearOminous = true;
		this.despawnActiveMobs = false;
		this.playEffects = true;
		this.closeAfterReset = false;
		this.showActionBarFeedback = true;
		this.customRadius = 32;
		this.searchChunkRadius = 8;
		this.save();
	}

	public ResetMode getSelectedMode() {
		return ResetMode.byId(this.selectedMode);
	}

	public void setSelectedMode(ResetMode mode) {
		this.selectedMode = mode.id();
	}

	public ResetOptions toResetOptions() {
		return new ResetOptions(
				this.resetCooldownOnly,
				this.resetVaults,
				this.clearOminous,
				this.despawnActiveMobs,
				this.playEffects,
				Math.clamp(this.customRadius, 8, 128),
				Math.clamp(this.searchChunkRadius, 4, 12)
		);
	}

	private void sanitize() {
		this.selectedMode = ResetMode.byId(this.selectedMode).id();
		this.customRadius = Math.clamp(this.customRadius, 8, 128);
		this.searchChunkRadius = Math.clamp(this.searchChunkRadius, 4, 12);
	}

	public void save() {
		this.sanitize();
		try {
			Files.createDirectories(CONFIG_PATH.getParent());
			Files.writeString(CONFIG_PATH, GSON.toJson(this));
		} catch (IOException e) {
			TrialChamberResetMod.LOGGER.warn("Failed to save {}", CONFIG_PATH, e);
		}
	}
}
