package com.trialchamberreset.mixin;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.entity.trialspawner.TrialSpawnerStateData;
import net.minecraft.world.level.storage.loot.LootTable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(TrialSpawnerStateData.class)
public interface TrialSpawnerStateDataAccessor {
	@Accessor("cooldownEndsAt")
	long tcr$getCooldownEndsAt();

	@Accessor("cooldownEndsAt")
	void tcr$setCooldownEndsAt(long cooldownEndsAt);

	@Accessor("currentMobs")
	Set<UUID> tcr$getCurrentMobs();

	@Accessor("ejectingLootTable")
	void tcr$setEjectingLootTable(Optional<ResourceKey<LootTable>> lootTable);
}
