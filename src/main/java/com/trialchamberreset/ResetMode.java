package com.trialchamberreset;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

public enum ResetMode {
	ENTIRE_CHAMBER(
			"entire",
			"Entire Trial Chamber",
			"Resets every spawner in the entire Trial Chamber structure you are in (or nearest).",
			0xFF4ADE62
	),
	CURRENT_ROOM(
			"room",
			"Current Room",
			"Resets only the specific Trial Chamber room/section you are standing inside.",
			0xFF52A5F7
	),
	NEAREST_CHAMBER(
			"nearest",
			"Nearest Trial Chamber",
			"Finds the closest Trial Chamber structure within search range and resets it.",
			0xFFEBB852
	),
	NEAREST_SPAWNER(
			"spawner",
			"Nearest Spawner",
			"Immediately resets only the single closest Trial Spawner to you.",
			0xFFEB7A34
	),
	CUSTOM_RADIUS(
			"radius",
			"Custom Radius",
			"Resets all Trial Spawners within a configurable block radius around you.",
			0xFFA678E2
	);

	public static final StreamCodec<ByteBuf, ResetMode> STREAM_CODEC =
			ByteBufCodecs.VAR_INT.map(ResetMode::byOrdinal, Enum::ordinal);

	private final String id;
	private final String displayName;
	private final String description;
	private final int accentColor;

	ResetMode(String id, String displayName, String description, int accentColor) {
		this.id = id;
		this.displayName = displayName;
		this.description = description;
		this.accentColor = accentColor;
	}

	public String id() {
		return this.id;
	}

	public String displayName() {
		return this.displayName;
	}

	public String description() {
		return this.description;
	}

	public int accentColor() {
		return this.accentColor;
	}

	public static ResetMode byOrdinal(int ordinal) {
		ResetMode[] values = values();
		if (ordinal < 0 || ordinal >= values.length) {
			return ENTIRE_CHAMBER;
		}
		return values[ordinal];
	}

	public static ResetMode byId(String id) {
		if (id == null) {
			return ENTIRE_CHAMBER;
		}
		for (ResetMode mode : values()) {
			if (mode.id.equalsIgnoreCase(id)) {
				return mode;
			}
		}
		return ENTIRE_CHAMBER;
	}
}
