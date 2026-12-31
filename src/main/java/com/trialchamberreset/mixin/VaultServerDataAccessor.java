package com.trialchamberreset.mixin;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.vault.VaultServerData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(VaultServerData.class)
public interface VaultServerDataAccessor {
	@Accessor("rewardedPlayers")
	Set<UUID> tcr$getRewardedPlayers();

	@Accessor("stateUpdatingResumesAt")
	void tcr$setStateUpdatingResumesAt(long tick);

	@Accessor("itemsToEject")
	List<ItemStack> tcr$getItemsToEject();

	@Accessor("isDirty")
	void tcr$setDirty(boolean dirty);
}
