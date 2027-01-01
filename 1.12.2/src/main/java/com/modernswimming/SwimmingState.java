package com.modernswimming;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.DataSerializers;
import net.minecraft.network.datasync.EntityDataManager;

/**
 * Synchronized per-player state for modern swimming and crawling.
 * Packed into a single Byte DataParameter registered on EntityPlayer:
 *   bits 0..2 = PlayerPose.id (0..4)
 *   bit  3    = isSwimming (actively swimming in water)
 */
public final class SwimmingState {

    public static final DataParameter<Byte> SWIM_POSE_DATA =
            EntityDataManager.createKey(EntityPlayer.class, DataSerializers.BYTE);

    private static final int POSE_MASK = 0x07;
    private static final int SWIMMING_BIT = 0x08;

    private SwimmingState() {}

    public static void register(EntityPlayer player) {
        player.getDataManager().register(SWIM_POSE_DATA, (byte) 0);
    }

    private static byte getRaw(EntityPlayer player) {
        try {
            return player.getDataManager().get(SWIM_POSE_DATA);
        } catch (Exception e) {
            return 0;
        }
    }

    private static void setRaw(EntityPlayer player, byte value) {
        try {
            player.getDataManager().set(SWIM_POSE_DATA, value);
        } catch (Exception ignored) {
        }
    }

    public static PlayerPose getPose(EntityPlayer player) {
        return PlayerPose.byId(getRaw(player) & POSE_MASK);
    }

    public static void setPose(EntityPlayer player, PlayerPose pose) {
        byte raw = getRaw(player);
        byte updated = (byte) ((raw & ~POSE_MASK) | (pose.id & POSE_MASK));
        if (updated != raw) {
            setRaw(player, updated);
        }
    }

    public static boolean isSwimming(EntityPlayer player) {
        return (getRaw(player) & SWIMMING_BIT) != 0;
    }

    public static void setSwimming(EntityPlayer player, boolean swimming) {
        byte raw = getRaw(player);
        byte updated = swimming ? (byte) (raw | SWIMMING_BIT) : (byte) (raw & ~SWIMMING_BIT);
        if (updated != raw) {
            setRaw(player, updated);
        }
    }

    /**
     * True when the player is in the prone SWIMMING pose (either actively swimming in water OR crawling on land).
     */
    public static boolean isVisuallySwimming(EntityPlayer player) {
        return getPose(player) == PlayerPose.SWIMMING;
    }

    /**
     * True when the player is crawling on land (in SWIMMING pose while not in water).
     */
    public static boolean isVisuallyCrawling(EntityPlayer player) {
        return getPose(player) == PlayerPose.SWIMMING && !player.isInWater();
    }

    /**
     * True when the player is in the CROUCHING pose (either holding sneak or forced under a 1.5-block gap).
     */
    public static boolean isCrouchingPose(EntityPlayer player) {
        return getPose(player) == PlayerPose.CROUCHING;
    }
}
