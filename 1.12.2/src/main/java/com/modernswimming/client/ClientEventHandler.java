package com.modernswimming.client;

import com.modernswimming.ModernSwimmingHooks;
import com.modernswimming.SwimmingState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.MobEffects;
import net.minecraft.util.MovementInput;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.client.event.InputUpdateEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Client-side event handler for:
 *  - Smooth swimAmount interpolation per player (0.09F per tick, exact 1.14+ behavior)
 *  - Smooth camera eye height interpolation (0.5F exponential smoothing per tick, exact 1.14+ behavior)
 *  - Crawling & forced-crouch 0.3x movement speed slowdown
 *  - Double-tap W to initiate swimming while underwater
 */
@SideOnly(Side.CLIENT)
public class ClientEventHandler {

    private static final Map<UUID, SwimAnimData> SWIM_ANIM_MAP = new WeakHashMap<>();

    // Camera eye height smoothing state for the render view entity
    private static int lastViewEntityId = -1;
    private static float prevCameraEyeHeight = 1.62F;
    private static float cameraEyeHeight = 1.62F;

    // Double-tap W underwater sprint toggle state
    private static int waterSprintToggleTimer = 0;
    private static boolean wasForwardPressed = false;

    public static final class SwimAnimData {
        public float prevSwimAmount;
        public float swimAmount;
        public long lastTick;
    }

    public static float getSwimAmount(EntityPlayer player, float partialTicks) {
        SwimAnimData data = SWIM_ANIM_MAP.get(player.getUniqueID());
        if (data == null) {
            return SwimmingState.isVisuallySwimming(player) ? 1.0F : 0.0F;
        }
        return data.prevSwimAmount + (data.swimAmount - data.prevSwimAmount) * partialTicks;
    }

    public static float getSmoothedEyeHeight(Entity entity, float partialTicks) {
        Minecraft mc = Minecraft.getMinecraft();
        if (entity == null) {
            return 1.62F;
        }
        if (entity != mc.getRenderViewEntity()) {
            return entity.getEyeHeight();
        }
        if (entity.getEntityId() != lastViewEntityId) {
            float eh = entity.getEyeHeight();
            lastViewEntityId = entity.getEntityId();
            prevCameraEyeHeight = eh;
            cameraEyeHeight = eh;
            return eh;
        }
        return prevCameraEyeHeight + (cameraEyeHeight - prevCameraEyeHeight) * partialTicks;
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }

        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null || mc.isGamePaused()) {
            if (mc.world == null) {
                SWIM_ANIM_MAP.clear();
                lastViewEntityId = -1;
                waterSprintToggleTimer = 0;
                wasForwardPressed = false;
            }
            return;
        }

        long worldTime = mc.world.getTotalWorldTime();

        // Update swimAmount for all loaded players (0.09F/tick matches vanilla 1.14+ LivingEntity.updateSwimAmount)
        for (EntityPlayer player : mc.world.playerEntities) {
            UUID id = player.getUniqueID();
            SwimAnimData data = SWIM_ANIM_MAP.get(id);
            if (data == null) {
                data = new SwimAnimData();
                float init = SwimmingState.isVisuallySwimming(player) ? 1.0F : 0.0F;
                data.prevSwimAmount = init;
                data.swimAmount = init;
                SWIM_ANIM_MAP.put(id, data);
            }
            data.lastTick = worldTime;
            data.prevSwimAmount = data.swimAmount;
            if (SwimmingState.isVisuallySwimming(player)) {
                data.swimAmount = Math.min(1.0F, data.swimAmount + 0.09F);
            } else {
                data.swimAmount = Math.max(0.0F, data.swimAmount - 0.09F);
            }
        }

        // Prune stale entries occasionally
        if ((worldTime & 63L) == 0L && SWIM_ANIM_MAP.size() > mc.world.playerEntities.size() + 8) {
            Iterator<Map.Entry<UUID, SwimAnimData>> it = SWIM_ANIM_MAP.entrySet().iterator();
            while (it.hasNext()) {
                if (worldTime - it.next().getValue().lastTick > 100L) {
                    it.remove();
                }
            }
        }

        // Smooth camera eye height (matches 1.14+ ActiveRenderInfo / Camera.tick)
        Entity viewEntity = mc.getRenderViewEntity();
        if (viewEntity != null) {
            float targetEye = viewEntity.getEyeHeight();
            if (viewEntity.getEntityId() != lastViewEntityId) {
                lastViewEntityId = viewEntity.getEntityId();
                prevCameraEyeHeight = targetEye;
                cameraEyeHeight = targetEye;
            } else {
                prevCameraEyeHeight = cameraEyeHeight;
                cameraEyeHeight += (targetEye - cameraEyeHeight) * 0.5F;
            }
        }
    }

    @SubscribeEvent
    public void onInputUpdate(InputUpdateEvent event) {
        EntityPlayer player = event.getEntityPlayer();
        if (!(player instanceof EntityPlayerSP)) {
            return;
        }
        EntityPlayerSP sp = (EntityPlayerSP) player;
        MovementInput input = event.getMovementInput();

        // 1.14+ crawling & forced-crouching slowdown:
        // Vanilla MovementInputFromOptions already multiplied by 0.3F if input.sneak is true.
        // If crawling on land OR forced into crouching under a 1.5-block gap without holding Shift, apply 0.3F.
        boolean crawlingOnLand = SwimmingState.isVisuallyCrawling(sp);
        boolean forcedCrouch = SwimmingState.isCrouchingPose(sp) && !sp.capabilities.isFlying;

        if ((crawlingOnLand || forcedCrouch) && !input.sneak) {
            input.moveStrafe *= 0.3F;
            input.moveForward *= 0.3F;
        }

        if (crawlingOnLand && sp.isSprinting()) {
            sp.setSprinting(false);
        }

        // 1.13+ double-tap W underwater to initiate swimming
        if (waterSprintToggleTimer > 0) {
            --waterSprintToggleTimer;
        }

        boolean forwardNow = input.moveForward >= 0.8F;
        boolean canSprint = ((float) sp.getFoodStats().getFoodLevel() > 6.0F || sp.capabilities.allowFlying)
                && !sp.isHandActive()
                && !sp.isPotionActive(MobEffects.BLINDNESS)
                && !crawlingOnLand;

        if (!sp.onGround && ModernSwimmingHooks.isUnderWater(sp) && !sp.isSprinting() && canSprint) {
            if (!wasForwardPressed && forwardNow) {
                if (waterSprintToggleTimer <= 0) {
                    waterSprintToggleTimer = 7;
                } else {
                    sp.setSprinting(true);
                    waterSprintToggleTimer = 0;
                }
            }
        }

        wasForwardPressed = forwardNow;
    }
}
