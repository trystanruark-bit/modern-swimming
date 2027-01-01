package com.modernswimming;

/**
 * Exact Minecraft 1.14+ player poses, hitbox dimensions, and eye heights.
 */
public enum PlayerPose {
    STANDING(0, 0.6F, 1.8F, 1.62F),
    CROUCHING(1, 0.6F, 1.5F, 1.27F),
    SWIMMING(2, 0.6F, 0.6F, 0.4F),
    FALL_FLYING(3, 0.6F, 0.6F, 0.4F),
    SLEEPING(4, 0.2F, 0.2F, 0.2F);

    public final int id;
    public final float width;
    public final float height;
    public final float eyeHeight;

    private static final PlayerPose[] BY_ID = values();

    PlayerPose(int id, float width, float height, float eyeHeight) {
        this.id = id;
        this.width = width;
        this.height = height;
        this.eyeHeight = eyeHeight;
    }

    public static PlayerPose byId(int id) {
        if (id < 0 || id >= BY_ID.length) {
            return STANDING;
        }
        return BY_ID[id];
    }
}
