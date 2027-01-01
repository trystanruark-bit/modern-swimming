package com.modernswimming;

import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.MoverType;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;

import java.lang.reflect.Field;

/**
 * Core gameplay hooks invoked by ASM from EntityPlayer and EntityLivingBase.
 * Implements exact Minecraft 1.13+ Update Aquatic swimming physics and
 * Minecraft 1.14+ pose/crawling collision & eye-height logic.
 */
public final class ModernSwimmingHooks {

    private static final Field IS_JUMPING_FIELD;

    static {
        Field f = null;
        try {
            f = ObfuscationReflectionHelper.findField(EntityLivingBase.class, "field_70703_bu");
        } catch (Exception ignored) {
        }
        IS_JUMPING_FIELD = f;
    }

    private ModernSwimmingHooks() {}

    /**
     * Replaces EntityPlayer.updateSize().
     * Runs on both client and server at the end of EntityPlayer.onUpdate().
     */
    public static void updatePlayerSize(EntityPlayer player) {
        updateSwimming(player);
        updatePose(player);
        applyPoseDimensions(player, SwimmingState.getPose(player));
        FMLCommonHandler.instance().onPlayerPostTick(player);
    }

    /**
     * Exact 1.13+/1.14+ Entity.updateSwimming() logic.
     */
    public static void updateSwimming(EntityPlayer player) {
        if (player.capabilities.isFlying) {
            SwimmingState.setSwimming(player, false);
            return;
        }

        if (SwimmingState.isSwimming(player)) {
            boolean keepSwimming = player.isSprinting() && player.isInWater() && !player.isRiding();
            SwimmingState.setSwimming(player, keepSwimming);
        } else {
            boolean startSwimming = player.isSprinting() && isUnderWater(player) && !player.isRiding();
            SwimmingState.setSwimming(player, startSwimming);
        }
    }

    /**
     * Hooked into Entity.handleWaterMovement() to replace AxisAlignedBB.grow(0, -0.4, 0).
     * In vanilla 1.12.2, shrinking a 0.6-tall swimming player's hitbox by -0.4 on both Y ends
     * inverts/collapses the water check box to [posY+0.2, posY+0.4], causing player.inWater
     * to randomly flicker false in shallow/flowing water and kick the player to standing.
     * Minecraft 1.13+/1.14+ removed the -0.4 Y shrink for swimming entities.
     */
    public static AxisAlignedBB getWaterCheckBox(AxisAlignedBB box, double x, double y, double z, Entity entity) {
        if (entity instanceof EntityPlayer) {
            EntityPlayer player = (EntityPlayer) entity;
            if (SwimmingState.isVisuallySwimming(player) || player.height <= 0.65F) {
                return box;
            }
        }
        return box.grow(x, y, z);
    }

    /**
     * True when the player is both in water and has their eyes submerged in water.
     * Matches 1.14+ Entity.updateEyesInWater() which checks eyeY - 0.11111111F against fluid height.
     */
    public static boolean isUnderWater(EntityPlayer player) {
        if (!player.isInWater()) {
            return false;
        }
        if (player.isInsideOfMaterial(Material.WATER)) {
            return true;
        }
        double eyeY = player.posY + (double) player.getEyeHeight() - 0.1111111119389534D;
        BlockPos pos = new BlockPos(player.posX, eyeY, player.posZ);
        IBlockState state = player.world.getBlockState(pos);
        if (state.getMaterial() == Material.WATER) {
            float liquidHeight = 1.0F;
            if (state.getBlock() instanceof BlockLiquid) {
                liquidHeight = 1.0F - BlockLiquid.getLiquidHeightPercent(state.getValue(BlockLiquid.LEVEL));
            }
            return eyeY < (double) pos.getY() + (double) liquidHeight;
        }
        return false;
    }

    /**
     * Exact 1.14+ PlayerEntity.updatePose() logic.
     * Automatically transitions into CROUCHING (1.5 tall) under slabs/1.5-block gaps,
     * and into SWIMMING/crawling (0.6 tall) under trapdoors, pistons, or 1-block tunnels.
     */
    public static void updatePose(EntityPlayer player) {
        if (!canEnterPose(player, PlayerPose.SWIMMING)) {
            return;
        }

        PlayerPose desiredPose;
        if (player.isElytraFlying()) {
            desiredPose = PlayerPose.FALL_FLYING;
        } else if (player.isPlayerSleeping()) {
            desiredPose = PlayerPose.SLEEPING;
        } else if (SwimmingState.isSwimming(player)) {
            desiredPose = PlayerPose.SWIMMING;
        } else if (player.isSneaking() && !player.capabilities.isFlying) {
            desiredPose = PlayerPose.CROUCHING;
        } else {
            desiredPose = PlayerPose.STANDING;
        }

        PlayerPose actualPose;
        if (!player.isSpectator() && !player.isRiding() && !canEnterPose(player, desiredPose)) {
            if (canEnterPose(player, PlayerPose.CROUCHING)) {
                actualPose = PlayerPose.CROUCHING;
            } else {
                actualPose = PlayerPose.SWIMMING;
            }
        } else {
            actualPose = desiredPose;
        }

        SwimmingState.setPose(player, actualPose);
    }

    /**
     * Checks whether the player's bounding box for the given pose has no block collisions.
     * Matches 1.14+ Entity.isPoseClear() (shrunk by 1.0E-7D to avoid edge-touch false positives).
     */
    public static boolean canEnterPose(EntityPlayer player, PlayerPose pose) {
        AxisAlignedBB box = getBoundingBoxForPose(player, pose).shrink(1.0E-7D);
        return player.world.getCollisionBoxes(player, box).isEmpty();
    }

    public static AxisAlignedBB getBoundingBoxForPose(EntityPlayer player, PlayerPose pose) {
        double halfWidth = pose.width * 0.5D;
        double minY = player.getEntityBoundingBox().minY;
        return new AxisAlignedBB(
                player.posX - halfWidth,
                minY,
                player.posZ - halfWidth,
                player.posX + halfWidth,
                minY + pose.height,
                player.posZ + halfWidth
        );
    }

    private static void applyPoseDimensions(EntityPlayer player, PlayerPose pose) {
        float targetWidth = pose.width;
        float targetHeight = pose.height;

        if (player.width != targetWidth || player.height != targetHeight) {
            player.width = targetWidth;
            player.height = targetHeight;
            player.setEntityBoundingBox(getBoundingBoxForPose(player, pose));
        }
    }

    /**
     * Replaces EntityPlayer.getEyeHeight().
     * Matches exact 1.14+ eye heights for every pose, including when sneaking while crawling.
     */
    public static float getPlayerEyeHeight(EntityPlayer player) {
        if (player.isPlayerSleeping()) {
            return PlayerPose.SLEEPING.eyeHeight;
        }

        PlayerPose pose = SwimmingState.getPose(player);
        switch (pose) {
            case SWIMMING:
            case FALL_FLYING:
                return PlayerPose.SWIMMING.eyeHeight; // 0.4F
            case CROUCHING:
                return PlayerPose.CROUCHING.eyeHeight; // 1.27F
            case SLEEPING:
                return PlayerPose.SLEEPING.eyeHeight; // 0.2F
            case STANDING:
            default:
                if (player.isElytraFlying()) {
                    return PlayerPose.FALL_FLYING.eyeHeight;
                }
                if (player.isSneaking()) {
                    return PlayerPose.CROUCHING.eyeHeight;
                }
                return player.eyeHeight; // 1.62F default (preserves mods customizing default eyeHeight)
        }
    }

    /**
     * Hooked at the start of EntityLivingBase.travel(float strafe, float vertical, float forward).
     * Returns true if we handled modern 1.13+ swimming physics for a swimming player,
     * false to let vanilla travel() run normally.
     */
    public static boolean handleSwimTravel(EntityLivingBase entity, float strafe, float vertical, float forward) {
        if (!(entity instanceof EntityPlayer)) {
            return false;
        }
        EntityPlayer player = (EntityPlayer) entity;

        if (!player.isInWater() || player.capabilities.isFlying) {
            return false;
        }

        if (!SwimmingState.isSwimming(player)) {
            return false;
        }

        if (player.isServerWorld() || player.canPassengerSteer()) {
            double startY = player.posY;
            float waterDrag = player.isSprinting() ? 0.9F : 0.8F;
            float waterAccel = 0.02F;
            float depthStrider = (float) EnchantmentHelper.getDepthStriderModifier(player);

            if (depthStrider > 3.0F) {
                depthStrider = 3.0F;
            }
            if (!player.onGround) {
                depthStrider *= 0.5F;
            }
            if (depthStrider > 0.0F) {
                waterDrag += (0.54600006F - waterDrag) * depthStrider / 3.0F;
                waterAccel += (player.getAIMoveSpeed() - waterAccel) * depthStrider / 3.0F;
            }

            // 1.13+ pitch-based vertical swimming propulsion (PlayerEntity.travel)
            Vec3d look = player.getLookVec();
            double lookY = look.y;
            double vertFactor = lookY < -0.2D ? 0.085D : 0.06D;
            BlockPos abovePos = new BlockPos(player.posX, player.posY + 1.0D - 0.1D, player.posZ);
            boolean blockAboveIsFluid = player.world.getBlockState(abovePos).getMaterial().isLiquid();

            if (lookY <= 0.0D || isEntityJumping(player) || blockAboveIsFluid) {
                player.motionY += (lookY - player.motionY) * vertFactor;
            }

            player.moveRelative(strafe, vertical, forward, waterAccel);
            player.move(MoverType.SELF, player.motionX, player.motionY, player.motionZ);

            if (player.collidedHorizontally && player.isOnLadder()) {
                player.motionY = 0.2D;
            }

            player.motionX *= (double) waterDrag;
            player.motionY *= 0.800000011920929D;
            player.motionZ *= (double) waterDrag;

            // In 1.13+/1.14+, sprinting/swimming cancels passive downward gravity in water
            if (!player.hasNoGravity() && !player.isSprinting()) {
                if (player.motionY <= 0.0D && Math.abs(player.motionY - 0.005D) < 0.003D) {
                    player.motionY = -0.003D;
                } else {
                    player.motionY -= 0.005D;
                }
            }

            if (player.collidedHorizontally && player.isOffsetPositionInLiquid(
                    player.motionX,
                    player.motionY + 0.6000000238418579D - player.posY + startY,
                    player.motionZ)) {
                player.motionY = 0.30000001192092896D;
            }
        }

        // Update limbSwing using 3D distance (including vertical Y) so vertical diving/surfacing animates smoothly
        player.prevLimbSwingAmount = player.limbSwingAmount;
        double dx = player.posX - player.prevPosX;
        double dy = player.posY - player.prevPosY;
        double dz = player.posZ - player.prevPosZ;
        float dist = MathHelper.sqrt(dx * dx + dy * dy + dz * dz) * 4.0F;
        if (dist > 1.0F) {
            dist = 1.0F;
        }
        player.limbSwingAmount += (dist - player.limbSwingAmount) * 0.4F;
        player.limbSwing += player.limbSwingAmount;

        return true;
    }

    private static boolean isEntityJumping(EntityLivingBase entity) {
        if (IS_JUMPING_FIELD == null) {
            return false;
        }
        try {
            return IS_JUMPING_FIELD.getBoolean(entity);
        } catch (IllegalAccessException e) {
            return false;
        }
    }
}
