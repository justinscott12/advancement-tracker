package com.advancementTracker.mixin;

import com.advancementTracker.manager.AdvancementTrackingManager;
import net.minecraft.advancements.triggers.ConsumeItemTrigger;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Record food from vanilla's consume_item trigger (the same one A Balanced Diet uses),
 * so only food that was actually eaten counts, not food that was merely right-clicked.
 */
@Mixin(ConsumeItemTrigger.class)
public class ConsumeItemTriggerMixin {

    @Inject(method = "trigger", at = @At("HEAD"))
    private void onConsume(ServerPlayer player, ItemStack itemStack, CallbackInfo ci) {
        AdvancementTrackingManager.onItemConsumed(player, itemStack);
    }
}
