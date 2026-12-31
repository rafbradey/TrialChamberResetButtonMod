package com.trialchamberreset;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;

public record ResetOptions(
		boolean resetCooldownOnly,
		boolean resetVaults,
		boolean clearOminous,
		boolean despawnActiveMobs,
		boolean playEffects,
		int customRadius,
		int searchChunkRadius
) {
	public static final ResetOptions DEFAULT = new ResetOptions(
			true,
			false,
			true,
			false,
			true,
			32,
			8
	);

	public static final StreamCodec<ByteBuf, ResetOptions> STREAM_CODEC = new StreamCodec<>() {
		@Override
		public ResetOptions decode(ByteBuf buf) {
			boolean cooldownOnly = buf.readBoolean();
			boolean vaults = buf.readBoolean();
			boolean clearOminous = buf.readBoolean();
			boolean despawnMobs = buf.readBoolean();
			boolean effects = buf.readBoolean();
			int radius = Math.clamp(buf.readInt(), 4, 256);
			int searchChunks = Math.clamp(buf.readInt(), 2, 16);
			return new ResetOptions(cooldownOnly, vaults, clearOminous, despawnMobs, effects, radius, searchChunks);
		}

		@Override
		public void encode(ByteBuf buf, ResetOptions value) {
			buf.writeBoolean(value.resetCooldownOnly);
			buf.writeBoolean(value.resetVaults);
			buf.writeBoolean(value.clearOminous);
			buf.writeBoolean(value.despawnActiveMobs);
			buf.writeBoolean(value.playEffects);
			buf.writeInt(value.customRadius);
			buf.writeInt(value.searchChunkRadius);
		}
	};

	public ResetOptions clamped(ServerConfig serverConfig) {
		int clampedRadius = Math.clamp(this.customRadius, 4, Math.max(8, serverConfig.maxCustomRadius));
		int clampedChunks = Math.clamp(this.searchChunkRadius, 2, Math.max(4, serverConfig.maxSearchChunkRadius));
		boolean effectiveVaults = this.resetVaults && serverConfig.allowVaultReset;
		return new ResetOptions(
				this.resetCooldownOnly,
				effectiveVaults,
				this.clearOminous,
				this.despawnActiveMobs,
				this.playEffects,
				clampedRadius,
				clampedChunks
		);
	}
}
