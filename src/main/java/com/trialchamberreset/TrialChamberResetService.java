package com.trialchamberreset;

import com.trialchamberreset.mixin.TrialSpawnerStateDataAccessor;
import com.trialchamberreset.mixin.VaultServerDataAccessor;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.VaultBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.TrialSpawnerBlockEntity;
import net.minecraft.world.level.block.entity.trialspawner.TrialSpawner;
import net.minecraft.world.level.block.entity.trialspawner.TrialSpawnerState;
import net.minecraft.world.level.block.entity.trialspawner.TrialSpawnerStateData;
import net.minecraft.world.level.block.entity.vault.VaultBlockEntity;
import net.minecraft.world.level.block.entity.vault.VaultServerData;
import net.minecraft.world.level.block.entity.vault.VaultState;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;

public final class TrialChamberResetService {
	private static final Map<UUID, Long> LAST_RESET_MS = new HashMap<>();

	public record ResetOutcome(
			boolean success,
			int spawnersReset,
			int vaultsReset,
			String message
	) {
	}

	private record ChamberCounts(int cooldownSpawners, int totalSpawners, int vaultsUsed) {
	}

	private record NearestChamberInfo(StructureStart start, int distanceBlocks) {
	}

	private TrialChamberResetService() {
	}

	public static boolean hasPermission(ServerPlayer player) {
		ServerConfig cfg = TrialChamberResetMod.getServerConfig();
		MinecraftServer server = player.level().getServer();
		if (server == null) {
			return false;
		}
		if (!server.isDedicatedServer()) {
			if (cfg.allowNonOpInSingleplayer) {
				return true;
			}
			return player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
		}
		if (!cfg.requireOpOnMultiplayer) {
			return true;
		}
		return player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
	}

	public static int getServerCooldownRemainingSeconds(ServerPlayer player) {
		int cooldownSeconds = TrialChamberResetMod.getServerConfig().serverCooldownSeconds;
		if (cooldownSeconds <= 0) {
			return 0;
		}
		Long last = LAST_RESET_MS.get(player.getUUID());
		if (last == null) {
			return 0;
		}
		long elapsedMs = System.currentTimeMillis() - last;
		long remainingMs = (cooldownSeconds * 1000L) - elapsedMs;
		return remainingMs > 0 ? (int) Math.ceil(remainingMs / 1000.0) : 0;
	}

	public static ScanSummary scan(ServerPlayer player, ResetOptions rawOptions) {
		ServerConfig cfg = TrialChamberResetMod.getServerConfig();
		ResetOptions options = rawOptions.clamped(cfg);
		ServerLevel level = player.level();
		BlockPos playerPos = player.blockPosition();

		boolean canUse = hasPermission(player);
		int serverCd = getServerCooldownRemainingSeconds(player);

		Structure trialChamberStructure = resolveTrialChamberStructure(level);
		StructureStart currentChamber = trialChamberStructure != null
				? findCurrentChamber(level, playerPos, trialChamberStructure)
				: null;
		boolean inChamber = isValidStart(currentChamber);

		NearestChamberInfo nearestInfo = trialChamberStructure != null
				? findNearestChamber(level, playerPos, trialChamberStructure, options.searchChunkRadius())
				: null;

		StructureStart entireTarget = inChamber
				? currentChamber
				: (nearestInfo != null ? nearestInfo.start() : null);

		ChamberCounts entireCounts = entireTarget != null
				? countInBox(level, entireTarget.getBoundingBox(), false, options)
				: new ChamberCounts(0, 0, 0);

		BoundingBox roomBox = resolveCurrentRoomBox(currentChamber, playerPos, cfg.fallbackRoomRadius);
		ChamberCounts roomCounts = countInBox(level, roomBox, false, options);

		ChamberCounts nearestCounts = nearestInfo != null
				? countInBox(level, nearestInfo.start().getBoundingBox(), false, options)
				: new ChamberCounts(0, 0, 0);
		int nearestDist = nearestInfo != null ? nearestInfo.distanceBlocks() : -1;

		BoundingBox radiusBox = createRadiusBox(playerPos, options.customRadius());
		ChamberCounts radiusCounts = countInBox(level, radiusBox, false, options);

		// Find nearest spawner (preferring one on cooldown; otherwise nearest spawner overall)
		List<TrialSpawnerBlockEntity> nearbySpawners = collectSpawnersInBox(
				level,
				createRadiusBox(playerPos, Math.max(options.customRadius(), 64)),
				false
		);
		TrialSpawnerBlockEntity bestCooldownSpawner = null;
		double bestCooldownDistSq = Double.MAX_VALUE;
		TrialSpawnerBlockEntity bestAnySpawner = null;
		double bestAnyDistSq = Double.MAX_VALUE;

		for (TrialSpawnerBlockEntity spawnerBe : nearbySpawners) {
			double distSq = spawnerBe.getBlockPos().distSqr(playerPos);
			if (distSq < bestAnyDistSq) {
				bestAnyDistSq = distSq;
				bestAnySpawner = spawnerBe;
			}
			if (isResettableSpawner(spawnerBe, options) && distSq < bestCooldownDistSq) {
				bestCooldownDistSq = distSq;
				bestCooldownSpawner = spawnerBe;
			}
		}

		int nearestSpawnerCdSec = -1;
		int nearestSpawnerDist = -1;
		boolean nearestSpawnerOnCd = false;
		TrialSpawnerBlockEntity featured = bestCooldownSpawner != null ? bestCooldownSpawner : bestAnySpawner;
		if (featured != null) {
			nearestSpawnerDist = (int) Math.round(Math.sqrt(featured.getBlockPos().distSqr(playerPos)));
			TrialSpawnerState state = featured.getTrialSpawner().getState();
			nearestSpawnerOnCd = state == TrialSpawnerState.COOLDOWN;
			if (nearestSpawnerOnCd) {
				long endsAt = ((TrialSpawnerStateDataAccessor) featured.getTrialSpawner().getStateData())
						.tcr$getCooldownEndsAt();
				long remainingTicks = Math.max(0L, endsAt - level.getGameTime());
				nearestSpawnerCdSec = (int) Math.ceil(remainingTicks / 20.0);
			} else {
				nearestSpawnerCdSec = 0;
			}
		}

		return new ScanSummary(
				inChamber,
				canUse,
				cfg.allowVaultReset,
				serverCd,
				entireCounts.cooldownSpawners(),
				entireCounts.totalSpawners(),
				entireCounts.vaultsUsed(),
				roomCounts.cooldownSpawners(),
				roomCounts.totalSpawners(),
				roomCounts.vaultsUsed(),
				nearestCounts.cooldownSpawners(),
				nearestCounts.totalSpawners(),
				nearestCounts.vaultsUsed(),
				nearestDist,
				nearestSpawnerCdSec,
				nearestSpawnerDist,
				nearestSpawnerOnCd,
				radiusCounts.cooldownSpawners(),
				radiusCounts.totalSpawners(),
				radiusCounts.vaultsUsed()
		);
	}

	public static ResetOutcome reset(ServerPlayer player, ResetMode mode, ResetOptions rawOptions) {
		ServerConfig cfg = TrialChamberResetMod.getServerConfig();
		if (!hasPermission(player)) {
			return new ResetOutcome(false, 0, 0, "Permission denied: Operator permission required on this server.");
		}

		int remainingCd = getServerCooldownRemainingSeconds(player);
		if (remainingCd > 0) {
			return new ResetOutcome(false, 0, 0, "Please wait " + remainingCd + "s before resetting again.");
		}

		ResetOptions options = rawOptions.clamped(cfg);
		ServerLevel level = player.level();
		BlockPos playerPos = player.blockPosition();
		Structure trialChamberStructure = resolveTrialChamberStructure(level);

		int spawnersReset = 0;
		int vaultsReset = 0;

		switch (mode) {
			case ENTIRE_CHAMBER -> {
				StructureStart target = trialChamberStructure != null
						? findCurrentChamber(level, playerPos, trialChamberStructure)
						: null;
				if (!isValidStart(target)) {
					NearestChamberInfo nearest = trialChamberStructure != null
							? findNearestChamber(level, playerPos, trialChamberStructure, options.searchChunkRadius())
							: null;
					if (nearest != null) {
						target = nearest.start();
					}
				}
				if (!isValidStart(target)) {
					return new ResetOutcome(false, 0, 0, "No Trial Chamber found nearby.");
				}
				int[] counts = resetInBox(level, target.getBoundingBox(), cfg.loadUnloadedChamberChunks, options);
				spawnersReset = counts[0];
				vaultsReset = counts[1];
			}
			case CURRENT_ROOM -> {
				StructureStart current = trialChamberStructure != null
						? findCurrentChamber(level, playerPos, trialChamberStructure)
						: null;
				BoundingBox roomBox = resolveCurrentRoomBox(current, playerPos, cfg.fallbackRoomRadius);
				int[] counts = resetInBox(level, roomBox, false, options);
				spawnersReset = counts[0];
				vaultsReset = counts[1];
			}
			case NEAREST_CHAMBER -> {
				NearestChamberInfo nearest = trialChamberStructure != null
						? findNearestChamber(level, playerPos, trialChamberStructure, options.searchChunkRadius())
						: null;
				if (nearest == null || !isValidStart(nearest.start())) {
					return new ResetOutcome(false, 0, 0,
							"No loaded Trial Chamber found within " + options.searchChunkRadius() + " chunks.");
				}
				int[] counts = resetInBox(level, nearest.start().getBoundingBox(), cfg.loadUnloadedChamberChunks, options);
				spawnersReset = counts[0];
				vaultsReset = counts[1];
			}
			case NEAREST_SPAWNER -> {
				BoundingBox searchBox = createRadiusBox(playerPos, Math.max(options.customRadius(), 64));
				List<TrialSpawnerBlockEntity> spawners = collectSpawnersInBox(level, searchBox, false);
				TrialSpawnerBlockEntity closest = null;
				double closestDistSq = Double.MAX_VALUE;
				for (TrialSpawnerBlockEntity spawnerBe : spawners) {
					if (!isResettableSpawner(spawnerBe, options)) {
						continue;
					}
					double distSq = spawnerBe.getBlockPos().distSqr(playerPos);
					if (distSq < closestDistSq) {
						closestDistSq = distSq;
						closest = spawnerBe;
					}
				}
				if (closest == null) {
					return new ResetOutcome(false, 0, 0, "No Trial Spawner needing reset found nearby.");
				}
				if (resetTrialSpawner(level, closest, options)) {
					spawnersReset = 1;
				}
			}
			case CUSTOM_RADIUS -> {
				BoundingBox radiusBox = createRadiusBox(playerPos, options.customRadius());
				int[] counts = resetInBox(level, radiusBox, false, options);
				spawnersReset = counts[0];
				vaultsReset = counts[1];
			}
		}

		if (spawnersReset == 0 && vaultsReset == 0) {
			return new ResetOutcome(true, 0, 0,
					"All Trial Spawners in " + mode.displayName() + " are already ready!");
		}

		if (cfg.serverCooldownSeconds > 0) {
			LAST_RESET_MS.put(player.getUUID(), System.currentTimeMillis());
		}

		if (options.playEffects()) {
			level.playSound(
					null,
					playerPos,
					SoundEvents.TRIAL_SPAWNER_OPEN_SHUTTER,
					SoundSource.BLOCKS,
					0.9F,
					1.15F
			);
		}

		StringBuilder msg = new StringBuilder("Reset ");
		if (spawnersReset > 0) {
			msg.append(spawnersReset).append(spawnersReset == 1 ? " Trial Spawner" : " Trial Spawners");
		}
		if (vaultsReset > 0) {
			if (spawnersReset > 0) {
				msg.append(" & ");
			}
			msg.append(vaultsReset).append(vaultsReset == 1 ? " Vault" : " Vaults");
		}
		msg.append(" (").append(mode.displayName()).append(")");
		return new ResetOutcome(true, spawnersReset, vaultsReset, msg.toString());
	}

	private static int[] resetInBox(ServerLevel level, BoundingBox box, boolean loadUnloaded, ResetOptions options) {
		int spawnersReset = 0;
		int vaultsReset = 0;
		for (BlockEntity be : collectBlockEntitiesInBox(level, box, loadUnloaded)) {
			if (be instanceof TrialSpawnerBlockEntity spawnerBe) {
				if (isResettableSpawner(spawnerBe, options) && resetTrialSpawner(level, spawnerBe, options)) {
					spawnersReset++;
				}
			} else if (options.resetVaults() && be instanceof VaultBlockEntity vaultBe) {
				if (resetVault(level, vaultBe, options)) {
					vaultsReset++;
				}
			}
		}
		return new int[] { spawnersReset, vaultsReset };
	}

	private static ChamberCounts countInBox(ServerLevel level, BoundingBox box, boolean loadUnloaded, ResetOptions options) {
		int cooldownOrTarget = 0;
		int total = 0;
		int vaultsUsed = 0;

		for (BlockEntity be : collectBlockEntitiesInBox(level, box, loadUnloaded)) {
			if (be instanceof TrialSpawnerBlockEntity spawnerBe) {
				total++;
				if (isResettableSpawner(spawnerBe, options)) {
					cooldownOrTarget++;
				}
			} else if (be instanceof VaultBlockEntity vaultBe) {
				VaultServerData serverData = vaultBe.getServerData();
				if (serverData != null) {
					Set<UUID> rewarded = ((VaultServerDataAccessor) serverData).tcr$getRewardedPlayers();
					if (rewarded != null && !rewarded.isEmpty()) {
						vaultsUsed++;
					}
				}
			}
		}
		return new ChamberCounts(cooldownOrTarget, total, vaultsUsed);
	}

	private static boolean isResettableSpawner(TrialSpawnerBlockEntity spawnerBe, ResetOptions options) {
		TrialSpawner spawner = spawnerBe.getTrialSpawner();
		TrialSpawnerState state = spawner.getState();
		if (state == TrialSpawnerState.COOLDOWN) {
			return true;
		}
		if (!options.resetCooldownOnly()) {
			return state != TrialSpawnerState.WAITING_FOR_PLAYERS && state != TrialSpawnerState.INACTIVE;
		}
		return false;
	}

	private static boolean resetTrialSpawner(ServerLevel level, TrialSpawnerBlockEntity spawnerBe, ResetOptions options) {
		TrialSpawner spawner = spawnerBe.getTrialSpawner();
		TrialSpawnerStateData stateData = spawner.getStateData();
		TrialSpawnerStateDataAccessor accessor = (TrialSpawnerStateDataAccessor) stateData;
		BlockPos pos = spawnerBe.getBlockPos();

		if (options.despawnActiveMobs() && !options.resetCooldownOnly()) {
			Set<UUID> activeMobs = new HashSet<>(accessor.tcr$getCurrentMobs());
			for (UUID mobId : activeMobs) {
				Entity entity = level.getEntity(mobId);
				if (entity != null && entity.isAlive()) {
					entity.discard();
				}
			}
		}

		// Clear cooldownEndsAt, nextMobSpawnsAt, totalMobsSpawned, detectedPlayers, currentMobs, nextSpawnData
		stateData.reset();
		accessor.tcr$setCooldownEndsAt(0L);
		accessor.tcr$setEjectingLootTable(Optional.empty());

		boolean wasOminous = spawner.isOminous();
		if (options.clearOminous() && wasOminous) {
			spawner.removeOminous(level, pos);
		}

		spawner.setState(level, TrialSpawnerState.WAITING_FOR_PLAYERS);
		spawner.markUpdated();
		spawnerBe.setChanged();

		BlockState updatedState = level.getBlockState(pos);
		level.sendBlockUpdated(pos, updatedState, updatedState, Block.UPDATE_ALL);

		if (options.playEffects()) {
			level.sendParticles(
					wasOminous ? ParticleTypes.TRIAL_SPAWNER_DETECTED_PLAYER_OMINOUS : ParticleTypes.TRIAL_SPAWNER_DETECTED_PLAYER,
					pos.getX() + 0.5,
					pos.getY() + 1.1,
					pos.getZ() + 0.5,
					10,
					0.3,
					0.25,
					0.3,
					0.04
			);
		}
		return true;
	}

	private static boolean resetVault(ServerLevel level, VaultBlockEntity vaultBe, ResetOptions options) {
		VaultServerData serverData = vaultBe.getServerData();
		if (serverData == null) {
			return false;
		}
		VaultServerDataAccessor accessor = (VaultServerDataAccessor) serverData;
		Set<UUID> rewarded = accessor.tcr$getRewardedPlayers();
		if (rewarded == null || rewarded.isEmpty()) {
			return false;
		}

		rewarded.clear();
		accessor.tcr$setStateUpdatingResumesAt(0L);
		accessor.tcr$getItemsToEject().clear();
		accessor.tcr$setDirty(true);

		BlockPos pos = vaultBe.getBlockPos();
		BlockState current = level.getBlockState(pos);
		if (current.hasProperty(VaultBlock.STATE) && current.getValue(VaultBlock.STATE) != VaultState.INACTIVE) {
			BlockState next = current.setValue(VaultBlock.STATE, VaultState.INACTIVE);
			level.setBlock(pos, next, Block.UPDATE_ALL);
		}

		vaultBe.setChanged();
		BlockState synced = level.getBlockState(pos);
		level.sendBlockUpdated(pos, synced, synced, Block.UPDATE_ALL);

		if (options.playEffects()) {
			level.sendParticles(
					ParticleTypes.VAULT_CONNECTION,
					pos.getX() + 0.5,
					pos.getY() + 1.0,
					pos.getZ() + 0.5,
					8,
					0.25,
					0.25,
					0.25,
					0.03
			);
		}
		return true;
	}

	private static Structure resolveTrialChamberStructure(ServerLevel level) {
		try {
			Registry<Structure> registry = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
			Optional<Holder.Reference<Structure>> holder = registry.get(BuiltinStructures.TRIAL_CHAMBERS);
			return holder.map(Holder.Reference::value).orElse(null);
		} catch (Exception e) {
			TrialChamberResetMod.LOGGER.debug("Could not resolve trial_chambers structure in level {}", level.dimension(), e);
			return null;
		}
	}

	private static boolean isValidStart(StructureStart start) {
		return start != null && !start.getPieces().isEmpty();
	}

	private static StructureStart findCurrentChamber(ServerLevel level, BlockPos pos, Structure trialChamberStructure) {
		StructureManager sm = level.structureManager();
		StructureStart byPiece = sm.getStructureWithPieceAt(pos.getX(), pos.getY(), pos.getZ(), trialChamberStructure);
		if (isValidStart(byPiece)) {
			return byPiece;
		}
		StructureStart byBox = sm.getStructureAt(pos, trialChamberStructure);
		if (isValidStart(byBox)) {
			return byBox;
		}
		return null;
	}

	private static NearestChamberInfo findNearestChamber(
			ServerLevel level,
			BlockPos playerPos,
			Structure trialChamberStructure,
			int chunkRadius
	) {
		StructureManager sm = level.structureManager();
		int centerCx = playerPos.getX() >> 4;
		int centerCz = playerPos.getZ() >> 4;

		Set<StructureStart> uniqueStarts = new LinkedHashSet<>();
		for (int dx = -chunkRadius; dx <= chunkRadius; dx++) {
			for (int dz = -chunkRadius; dz <= chunkRadius; dz++) {
				int cx = centerCx + dx;
				int cz = centerCz + dz;
				// Never trigger new chunk generation during scans
				if (level.getChunkSource().getChunkNow(cx, cz) == null) {
					continue;
				}
				List<StructureStart> starts = sm.startsForStructure(cx, cz, trialChamberStructure);
				for (StructureStart start : starts) {
					if (isValidStart(start)) {
						uniqueStarts.add(start);
					}
				}
			}
		}

		StructureStart best = null;
		double bestDistSq = Double.MAX_VALUE;
		for (StructureStart start : uniqueStarts) {
			BoundingBox box = start.getBoundingBox();
			double distSq = distanceSqToBox(playerPos, box);
			if (distSq < bestDistSq) {
				bestDistSq = distSq;
				best = start;
			}
		}

		if (best == null) {
			return null;
		}
		return new NearestChamberInfo(best, (int) Math.round(Math.sqrt(bestDistSq)));
	}

	private static BoundingBox resolveCurrentRoomBox(StructureStart currentChamber, BlockPos playerPos, int fallbackRadius) {
		if (isValidStart(currentChamber)) {
			List<BoundingBox> matchingPieces = new ArrayList<>();
			for (StructurePiece piece : currentChamber.getPieces()) {
				BoundingBox pieceBox = piece.getBoundingBox();
				if (pieceBox.inflatedBy(2).isInside(playerPos)) {
					matchingPieces.add(pieceBox.inflatedBy(2));
				}
			}
			if (!matchingPieces.isEmpty()) {
				return BoundingBox.encapsulatingBoxes(matchingPieces)
						.orElseGet(() -> createRadiusBox(playerPos, fallbackRadius));
			}
		}
		return createRadiusBox(playerPos, fallbackRadius);
	}

	private static BoundingBox createRadiusBox(BlockPos center, int radius) {
		return new BoundingBox(
				center.getX() - radius,
				center.getY() - radius,
				center.getZ() - radius,
				center.getX() + radius,
				center.getY() + radius,
				center.getZ() + radius
		);
	}

	private static double distanceSqToBox(BlockPos pos, BoundingBox box) {
		int clampedX = Math.clamp(pos.getX(), box.minX(), box.maxX());
		int clampedY = Math.clamp(pos.getY(), box.minY(), box.maxY());
		int clampedZ = Math.clamp(pos.getZ(), box.minZ(), box.maxZ());
		double dx = pos.getX() - clampedX;
		double dy = pos.getY() - clampedY;
		double dz = pos.getZ() - clampedZ;
		return dx * dx + dy * dy + dz * dz;
	}

	private static List<TrialSpawnerBlockEntity> collectSpawnersInBox(
			ServerLevel level,
			BoundingBox box,
			boolean loadUnloaded
	) {
		List<TrialSpawnerBlockEntity> result = new ArrayList<>();
		for (BlockEntity be : collectBlockEntitiesInBox(level, box, loadUnloaded)) {
			if (be instanceof TrialSpawnerBlockEntity spawnerBe) {
				result.add(spawnerBe);
			}
		}
		return result;
	}

	private static Collection<BlockEntity> collectBlockEntitiesInBox(
			ServerLevel level,
			BoundingBox box,
			boolean loadUnloaded
	) {
		List<BlockEntity> found = new ArrayList<>();
		int minCx = box.minX() >> 4;
		int maxCx = box.maxX() >> 4;
		int minCz = box.minZ() >> 4;
		int maxCz = box.maxZ() >> 4;

		for (int cx = minCx; cx <= maxCx; cx++) {
			for (int cz = minCz; cz <= maxCz; cz++) {
				LevelChunk chunk = loadUnloaded
						? level.getChunk(cx, cz)
						: level.getChunkSource().getChunkNow(cx, cz);
				if (chunk == null) {
					continue;
				}
				for (Map.Entry<BlockPos, BlockEntity> entry : chunk.getBlockEntities().entrySet()) {
					if (box.isInside(entry.getKey())) {
						found.add(entry.getValue());
					}
				}
			}
		}
		return found;
	}
}
