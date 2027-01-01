package com.modernswimming.client;

import com.modernswimming.ModernSwimmingHooks;
import com.modernswimming.SwimmingState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.EnumHandSide;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Client-side rendering & animation hooks invoked by ASM from:
 *  - RenderPlayer.applyRotations
 *  - ModelBiped.setRotationAngles
 *  - EntityRenderer.orientCamera
 */
@SideOnly(Side.CLIENT)
public final class ModernSwimmingClientHooks {

    private static final float PI = (float) Math.PI;
    private static final float HALF_PI = (float) (Math.PI / 2.0D);
    private static final float QUARTER_PI = (float) (Math.PI / 4.0D);

    private ModernSwimmingClientHooks() {}

    /**
     * Hooked at the end of RenderPlayer.applyRotations.
     * Applies exact 1.13+/1.14+ PlayerRenderer horizontal pitch rotation and vertical offset.
     */
    public static void applySwimRotations(AbstractClientPlayer player, float partialTicks) {
        if ((player.isEntityAlive() && player.isPlayerSleeping()) || player.isElytraFlying()) {
            return;
        }

        float swimAmount = ClientEventHandler.getSwimAmount(player, partialTicks);
        if (swimAmount > 0.0F) {
            float targetPitch = player.isInWater() ? -90.0F - player.rotationPitch : -90.0F;
            float rotX = lerp(swimAmount, 0.0F, targetPitch);
            GlStateManager.rotate(rotX, 1.0F, 0.0F, 0.0F);

            if (SwimmingState.isVisuallySwimming(player)) {
                GlStateManager.translate(0.0F, -1.0F, 0.3F);
            }
        }
    }

    /**
     * Hooked at the end of ModelBiped.setRotationAngles.
     * Applies exact 1.13+/1.14+ HumanoidModel swimming and crawling limb & head animations.
     * Because ModelPlayer extends ModelBiped and armor uses ModelBiped, this animates
     * the player skin, 2nd-layer overlays, and all armor pieces seamlessly.
     */
    public static void applySwimAnimation(
            ModelBiped model,
            float limbSwing,
            float limbSwingAmount,
            float ageInTicks,
            float netHeadYaw,
            float headPitch,
            float scaleFactor,
            Entity entityIn
    ) {
        if (!(entityIn instanceof EntityPlayer)) {
            return;
        }
        EntityPlayer player = (EntityPlayer) entityIn;
        if (player.isElytraFlying() || player.isPlayerSleeping()) {
            return;
        }

        float partialTicks = Minecraft.getMinecraft().getRenderPartialTicks();
        float swimAmount = ClientEventHandler.getSwimAmount(player, partialTicks);
        if (swimAmount <= 0.0F) {
            return;
        }

        // Blend head upward (-45 degrees) so the player looks forward while prone/swimming
        model.bipedHead.rotateAngleX = rotLerpRad(swimAmount, model.bipedHead.rotateAngleX, -QUARTER_PI);

        // Undo crouch body/leg offsets when transitioning from sneak into prone
        if (model.isSneak) {
            model.bipedBody.rotateAngleX = lerp(swimAmount, model.bipedBody.rotateAngleX, 0.0F);
            model.bipedRightLeg.rotationPointZ = lerp(swimAmount, model.bipedRightLeg.rotationPointZ, 0.1F);
            model.bipedLeftLeg.rotationPointZ = lerp(swimAmount, model.bipedLeftLeg.rotationPointZ, 0.1F);
            model.bipedRightLeg.rotationPointY = lerp(swimAmount, model.bipedRightLeg.rotationPointY, 12.0F);
            model.bipedLeftLeg.rotationPointY = lerp(swimAmount, model.bipedLeftLeg.rotationPointY, 12.0F);
            model.bipedHead.rotationPointY = lerp(swimAmount, model.bipedHead.rotationPointY, 0.0F);
        }

        // Exact 1.14+ 26-unit freestyle swim/crawl stroke cycle
        float cycle = limbSwing % 26.0F;
        EnumHandSide mainHand = player.getPrimaryHand();
        float rightArmWeight = (model.swingProgress > 0.0F && mainHand == EnumHandSide.RIGHT) ? 0.0F : swimAmount;
        float leftArmWeight = (model.swingProgress > 0.0F && mainHand == EnumHandSide.LEFT) ? 0.0F : swimAmount;

        if (cycle < 14.0F) {
            model.bipedLeftArm.rotateAngleX = rotLerpRad(leftArmWeight, model.bipedLeftArm.rotateAngleX, 0.0F);
            model.bipedRightArm.rotateAngleX = lerp(rightArmWeight, model.bipedRightArm.rotateAngleX, 0.0F);
            model.bipedLeftArm.rotateAngleY = rotLerpRad(leftArmWeight, model.bipedLeftArm.rotateAngleY, PI);
            model.bipedRightArm.rotateAngleY = lerp(rightArmWeight, model.bipedRightArm.rotateAngleY, PI);
            model.bipedLeftArm.rotateAngleZ = rotLerpRad(leftArmWeight, model.bipedLeftArm.rotateAngleZ, PI + 1.8707964F * quadraticArmUpdate(cycle) / quadraticArmUpdate(14.0F));
            model.bipedRightArm.rotateAngleZ = lerp(rightArmWeight, model.bipedRightArm.rotateAngleZ, PI - 1.8707964F * quadraticArmUpdate(cycle) / quadraticArmUpdate(14.0F));
        } else if (cycle >= 14.0F && cycle < 22.0F) {
            float progress = (cycle - 14.0F) / 8.0F;
            model.bipedLeftArm.rotateAngleX = rotLerpRad(leftArmWeight, model.bipedLeftArm.rotateAngleX, HALF_PI * progress);
            model.bipedRightArm.rotateAngleX = lerp(rightArmWeight, model.bipedRightArm.rotateAngleX, HALF_PI * progress);
            model.bipedLeftArm.rotateAngleY = rotLerpRad(leftArmWeight, model.bipedLeftArm.rotateAngleY, PI);
            model.bipedRightArm.rotateAngleY = lerp(rightArmWeight, model.bipedRightArm.rotateAngleY, PI);
            model.bipedLeftArm.rotateAngleZ = rotLerpRad(leftArmWeight, model.bipedLeftArm.rotateAngleZ, 5.012389F - 1.8707964F * progress);
            model.bipedRightArm.rotateAngleZ = lerp(rightArmWeight, model.bipedRightArm.rotateAngleZ, 1.2707963F + 1.8707964F * progress);
        } else if (cycle >= 22.0F && cycle < 26.0F) {
            float progress = (cycle - 22.0F) / 4.0F;
            model.bipedLeftArm.rotateAngleX = rotLerpRad(leftArmWeight, model.bipedLeftArm.rotateAngleX, HALF_PI - HALF_PI * progress);
            model.bipedRightArm.rotateAngleX = lerp(rightArmWeight, model.bipedRightArm.rotateAngleX, HALF_PI - HALF_PI * progress);
            model.bipedLeftArm.rotateAngleY = rotLerpRad(leftArmWeight, model.bipedLeftArm.rotateAngleY, PI);
            model.bipedRightArm.rotateAngleY = lerp(rightArmWeight, model.bipedRightArm.rotateAngleY, PI);
            model.bipedLeftArm.rotateAngleZ = rotLerpRad(leftArmWeight, model.bipedLeftArm.rotateAngleZ, PI);
            model.bipedRightArm.rotateAngleZ = lerp(rightArmWeight, model.bipedRightArm.rotateAngleZ, PI);
        }

        // Exact 1.14+ flutter kick on legs
        model.bipedLeftLeg.rotateAngleX = lerp(swimAmount, model.bipedLeftLeg.rotateAngleX, 0.3F * MathHelper.cos(limbSwing * 0.33333334F + PI));
        model.bipedRightLeg.rotateAngleX = lerp(swimAmount, model.bipedRightLeg.rotateAngleX, 0.3F * MathHelper.cos(limbSwing * 0.33333334F));

        ModelBase.copyModelAngles(model.bipedHead, model.bipedHeadwear);
    }

    /**
     * Hooked into EntityPlayerSP.onLivingUpdate() at the sprint-cancellation call.
     * Matches exact 1.14+ LocalPlayer.aiStep() rules:
     *  - Touching walls/ceilings (collidedHorizontally) NEVER cancels swimming or blocks
     *    starting to swim underwater.
     *  - Holding Shift (to descend) or touching the floor while swimming in water does not
     *    cancel swimming.
     */
    public static void handleStopSprinting(EntityPlayerSP player, boolean sprinting) {
        if (!sprinting) {
            boolean hasEnoughFood = (float) player.getFoodStats().getFoodLevel() > 6.0F || player.capabilities.allowFlying;
            boolean stopForward = player.movementInput.moveForward < 0.8F || !hasEnoughFood;

            if (SwimmingState.isSwimming(player)) {
                boolean stopSwimming = (!player.onGround && !player.movementInput.sneak && stopForward) || !player.isInWater();
                if (!stopSwimming) {
                    return;
                }
            } else if (ModernSwimmingHooks.isUnderWater(player)) {
                if (!stopForward) {
                    return;
                }
            }
        }
        player.setSprinting(sprinting);
    }

    /**
     * Hooked in EntityRenderer.orientCamera to smoothly interpolate camera eye height.
     */
    public static float getSmoothedEyeHeight(Entity entity, float partialTicks) {
        return ClientEventHandler.getSmoothedEyeHeight(entity, partialTicks);
    }

    private static float quadraticArmUpdate(float limbSwing) {
        return -65.0F * limbSwing + limbSwing * limbSwing;
    }

    private static float lerp(float delta, float start, float end) {
        return start + delta * (end - start);
    }

    private static float rotLerpRad(float delta, float start, float end) {
        float diff = (end - start) % (PI * 2.0F);
        if (diff < -PI) {
            diff += PI * 2.0F;
        }
        if (diff >= PI) {
            diff -= PI * 2.0F;
        }
        return start + delta * diff;
    }
}
