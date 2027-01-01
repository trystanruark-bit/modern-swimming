package com.modernswimming;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.event.entity.EntityEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * Common (client + server) Forge event handler.
 * Registers the synchronized Pose/Swimming DataParameter on all players.
 */
public class CommonEventHandler {

    @SubscribeEvent
    public void onEntityConstructing(EntityEvent.EntityConstructing event) {
        if (event.getEntity() instanceof EntityPlayer) {
            SwimmingState.register((EntityPlayer) event.getEntity());
        }
    }

    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.START) {
            return;
        }
        EntityPlayer player = event.player;
        // Stop sprinting if crawling on land (matches 1.14+ LocalPlayer/PlayerEntity)
        if (SwimmingState.isVisuallyCrawling(player) && player.isSprinting()) {
            player.setSprinting(false);
        }
    }
}
