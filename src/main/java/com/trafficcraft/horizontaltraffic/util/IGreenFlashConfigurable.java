package com.trafficcraft.horizontaltraffic.util;

import net.minecraft.core.BlockPos;

public interface IGreenFlashConfigurable {
    boolean isGreenFlashEnabled();
    void setGreenFlashEnabled(boolean enabled);

    boolean isYellowFlashingEnabled();
    void setYellowFlashingEnabled(boolean enabled);

    boolean isCountdownEnabled();
    void setCountdownEnabled(boolean enabled);

    int getCountdownNumber();
    void setCountdownNumber(int number);

    boolean isCountdownGreen();
    void setCountdownGreen(boolean isGreen);

    default int getFullRemainingTicks() {
        return -1;
    }

    default void setFullRemainingTicks(int ticks) {
    }

    default int getTicksUntilNextGreen() {
        return -1;
    }

    default void setTicksUntilNextGreen(int ticks) {
    }

    default int getCycleDurationTicks() {
        return 0;
    }

    default void setCycleDurationTicks(int ticks) {
    }

    default int getGreenDurationTicks() {
        return 0;
    }

    default void setGreenDurationTicks(int ticks) {
    }

    default BlockPos getBoundControllerPos() {
        return null;
    }

    default void setBoundControllerPos(BlockPos pos) {
    }

    default long getLastSignalUpdateGameTime() {
        return 0L;
    }

    default void setLastSignalUpdateGameTime(long gameTime) {
    }
}
