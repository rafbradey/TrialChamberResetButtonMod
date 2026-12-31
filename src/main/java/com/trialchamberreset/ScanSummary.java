package com.trialchamberreset;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;

public record ScanSummary(
		boolean inTrialChamber,
		boolean canUse,
		boolean vaultResetAllowed,
		int serverCooldownRemainingSeconds,
		int entireCooldown,
		int entireTotal,
		int entireVaultsUsed,
		int roomCooldown,
		int roomTotal,
		int roomVaultsUsed,
		int nearestChamberCooldown,
		int nearestChamberTotal,
		int nearestChamberVaultsUsed,
		int nearestChamberDistance,
		int nearestSpawnerCooldownSeconds,
		int nearestSpawnerDistance,
		boolean nearestSpawnerOnCooldown,
		int radiusCooldown,
		int radiusTotal,
		int radiusVaultsUsed
) {
	public static final ScanSummary EMPTY = new ScanSummary(
			false, true, true, 0,
			0, 0, 0,
			0, 0, 0,
			0, 0, 0, -1,
			-1, -1, false,
			0, 0, 0
	);

	public static final StreamCodec<ByteBuf, ScanSummary> STREAM_CODEC = new StreamCodec<>() {
		@Override
		public ScanSummary decode(ByteBuf buf) {
			return new ScanSummary(
					buf.readBoolean(),
					buf.readBoolean(),
					buf.readBoolean(),
					buf.readInt(),
					buf.readInt(),
					buf.readInt(),
					buf.readInt(),
					buf.readInt(),
					buf.readInt(),
					buf.readInt(),
					buf.readInt(),
					buf.readInt(),
					buf.readInt(),
					buf.readInt(),
					buf.readInt(),
					buf.readInt(),
					buf.readBoolean(),
					buf.readInt(),
					buf.readInt(),
					buf.readInt()
			);
		}

		@Override
		public void encode(ByteBuf buf, ScanSummary value) {
			buf.writeBoolean(value.inTrialChamber);
			buf.writeBoolean(value.canUse);
			buf.writeBoolean(value.vaultResetAllowed);
			buf.writeInt(value.serverCooldownRemainingSeconds);
			buf.writeInt(value.entireCooldown);
			buf.writeInt(value.entireTotal);
			buf.writeInt(value.entireVaultsUsed);
			buf.writeInt(value.roomCooldown);
			buf.writeInt(value.roomTotal);
			buf.writeInt(value.roomVaultsUsed);
			buf.writeInt(value.nearestChamberCooldown);
			buf.writeInt(value.nearestChamberTotal);
			buf.writeInt(value.nearestChamberVaultsUsed);
			buf.writeInt(value.nearestChamberDistance);
			buf.writeInt(value.nearestSpawnerCooldownSeconds);
			buf.writeInt(value.nearestSpawnerDistance);
			buf.writeBoolean(value.nearestSpawnerOnCooldown);
			buf.writeInt(value.radiusCooldown);
			buf.writeInt(value.radiusTotal);
			buf.writeInt(value.radiusVaultsUsed);
		}
	};
}
