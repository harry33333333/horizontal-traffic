package com.trafficcraft.horizontaltraffic.mixin;

import com.trafficcraft.horizontaltraffic.util.GreenFlashHelper;
import com.trafficcraft.horizontaltraffic.util.IGreenFlashConfigurable;
import de.mrjulsen.trafficcraft.block.data.TrafficLightColor;
import de.mrjulsen.trafficcraft.block.data.TrafficLightControlType;
import de.mrjulsen.trafficcraft.block.entity.TrafficLightBlockEntity;
import de.mrjulsen.trafficcraft.data.TrafficLightSchedule;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Collection;

@Mixin(TrafficLightBlockEntity.class)
public abstract class TrafficLightBlockEntityMixin implements IGreenFlashConfigurable {

    @Shadow(remap = false)
    private boolean running;

    @Shadow(remap = false)
    private int ticker;

    @Shadow(remap = false)
    private int phaseId;

    @Shadow(remap = false)
    private TrafficLightSchedule schedule;

    @Shadow(remap = false)
    public abstract TrafficLightControlType getControlType();

    private boolean horizontal_traffic$greenFlashEnabled = true;
    private boolean horizontal_traffic$yellowFlashingEnabled = false;
    private boolean horizontal_traffic$countdownEnabled = true;
    private int horizontal_traffic$countdownNumber = 0;
    private boolean horizontal_traffic$countdownIsGreen = false;

    private int horizontal_traffic$fullRemainingTicks = -1;
    private int horizontal_traffic$ticksUntilNextGreen = -1;
    private int horizontal_traffic$cycleDurationTicks = 0;
    private int horizontal_traffic$greenDurationTicks = 0;
    private BlockPos horizontal_traffic$boundControllerPos = null;
    private long horizontal_traffic$lastSignalUpdateGameTime = 0L;

    @Override
    public boolean isGreenFlashEnabled() {
        return this.horizontal_traffic$greenFlashEnabled;
    }

    @Override
    public void setGreenFlashEnabled(boolean enabled) {
        this.horizontal_traffic$greenFlashEnabled = enabled;
    }

    @Override
    public boolean isYellowFlashingEnabled() {
        return this.horizontal_traffic$yellowFlashingEnabled;
    }

    @Override
    public void setYellowFlashingEnabled(boolean enabled) {
        boolean changed = (this.horizontal_traffic$yellowFlashingEnabled != enabled);
        this.horizontal_traffic$yellowFlashingEnabled = enabled;
        if (changed && !enabled) {
            try {
                GreenFlashHelper.isApplyingYellowFlash = true;
                ((TrafficLightBlockEntity) (Object) this).enableOnlyColors(java.util.List.of());
                syncBlock();
            } finally {
                GreenFlashHelper.isApplyingYellowFlash = false;
            }
        }
    }

    @Override
    public boolean isCountdownEnabled() {
        return this.horizontal_traffic$countdownEnabled;
    }

    @Override
    public void setCountdownEnabled(boolean enabled) {
        this.horizontal_traffic$countdownEnabled = enabled;
    }

    @Override
    public int getCountdownNumber() {
        return this.horizontal_traffic$countdownNumber;
    }

    @Override
    public void setCountdownNumber(int number) {
        this.horizontal_traffic$countdownNumber = number;
    }

    @Override
    public boolean isCountdownGreen() {
        return this.horizontal_traffic$countdownIsGreen;
    }

    @Override
    public void setCountdownGreen(boolean isGreen) {
        this.horizontal_traffic$countdownIsGreen = isGreen;
    }

    @Override
    public int getFullRemainingTicks() {
        return this.horizontal_traffic$fullRemainingTicks;
    }

    @Override
    public void setFullRemainingTicks(int ticks) {
        this.horizontal_traffic$fullRemainingTicks = ticks;
    }

    @Override
    public int getTicksUntilNextGreen() {
        return this.horizontal_traffic$ticksUntilNextGreen;
    }

    @Override
    public void setTicksUntilNextGreen(int ticks) {
        this.horizontal_traffic$ticksUntilNextGreen = ticks;
    }

    @Override
    public int getCycleDurationTicks() {
        return this.horizontal_traffic$cycleDurationTicks;
    }

    @Override
    public void setCycleDurationTicks(int ticks) {
        this.horizontal_traffic$cycleDurationTicks = ticks;
    }

    @Override
    public int getGreenDurationTicks() {
        return this.horizontal_traffic$greenDurationTicks;
    }

    @Override
    public void setGreenDurationTicks(int ticks) {
        this.horizontal_traffic$greenDurationTicks = ticks;
    }

    @Override
    public BlockPos getBoundControllerPos() {
        return this.horizontal_traffic$boundControllerPos;
    }

    @Override
    public void setBoundControllerPos(BlockPos pos) {
        this.horizontal_traffic$boundControllerPos = pos;
    }

    @Override
    public long getLastSignalUpdateGameTime() {
        return this.horizontal_traffic$lastSignalUpdateGameTime;
    }

    @Override
    public void setLastSignalUpdateGameTime(long gameTime) {
        this.horizontal_traffic$lastSignalUpdateGameTime = gameTime;
    }

    @Inject(method = "load", at = @At("TAIL"))
    private void onLoad(CompoundTag tag, CallbackInfo ci) {
        if (tag.contains("HT_GreenFlash")) {
            this.horizontal_traffic$greenFlashEnabled = tag.getBoolean("HT_GreenFlash");
        } else {
            this.horizontal_traffic$greenFlashEnabled = true;
        }
        if (tag.contains("HT_YellowFlash")) {
            this.horizontal_traffic$yellowFlashingEnabled = tag.getBoolean("HT_YellowFlash");
        } else {
            this.horizontal_traffic$yellowFlashingEnabled = false;
        }
        if (tag.contains("HT_Countdown")) {
            this.horizontal_traffic$countdownEnabled = tag.getBoolean("HT_Countdown");
        } else {
            this.horizontal_traffic$countdownEnabled = true;
        }
        if (tag.contains("HT_CountdownNum")) {
            this.horizontal_traffic$countdownNumber = tag.getInt("HT_CountdownNum");
        } else {
            this.horizontal_traffic$countdownNumber = 0;
        }
        if (tag.contains("HT_CountdownIsGreen")) {
            this.horizontal_traffic$countdownIsGreen = tag.getBoolean("HT_CountdownIsGreen");
        } else {
            this.horizontal_traffic$countdownIsGreen = false;
        }
    }

    @Inject(method = "saveAdditional", at = @At("TAIL"))
    private void onSaveAdditional(CompoundTag tag, CallbackInfo ci) {
        tag.putBoolean("HT_GreenFlash", this.horizontal_traffic$greenFlashEnabled);
        tag.putBoolean("HT_YellowFlash", this.horizontal_traffic$yellowFlashingEnabled);
        tag.putBoolean("HT_Countdown", this.horizontal_traffic$countdownEnabled);
        tag.putInt("HT_CountdownNum", this.horizontal_traffic$countdownNumber);
        tag.putBoolean("HT_CountdownIsGreen", this.horizontal_traffic$countdownIsGreen);
    }

    @Inject(method = "tick(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)V", at = @At("TAIL"))
    private void onTick(Level level, BlockPos pos, BlockState state, CallbackInfo ci) {
        if (level.isClientSide()) return;
        TrafficLightBlockEntity self = (TrafficLightBlockEntity) (Object) this;
        long gameTime = level.getGameTime();
        if (this.horizontal_traffic$yellowFlashingEnabled) {
            GreenFlashHelper.clearScheduleRuntimeState(this, gameTime);
            GreenFlashHelper.handleYellowFlashing(self, level);
            GreenFlashHelper.resetCountdown(self);
            return;
        }
        TrafficLightControlType controlType = this.getControlType();
        if (controlType != TrafficLightControlType.REMOTE) {
            this.horizontal_traffic$boundControllerPos = null;
        }
        if (this.running && controlType == TrafficLightControlType.OWN_SCHEDULE) {
            if (this.schedule != null) {
                int currentTick = GreenFlashHelper.toCycleTick(this.schedule, this.ticker);
                GreenFlashHelper.updateLightState(self, this.schedule, currentTick, this.phaseId, false);
            } else {
                GreenFlashHelper.clearScheduleRuntimeState(this, gameTime);
                GreenFlashHelper.resetCountdown(self);
            }
        } else if (controlType == TrafficLightControlType.STATIC) {
            GreenFlashHelper.updateStaticLightState(self, gameTime);
            GreenFlashHelper.resetCountdown(self);
        } else if (controlType != TrafficLightControlType.REMOTE) {
            GreenFlashHelper.clearScheduleRuntimeState(this, gameTime);
            GreenFlashHelper.resetCountdown(self);
        }
    }

    @Inject(method = "enableOnlyColors", at = @At("HEAD"), cancellable = true, remap = false)
    private void onEnableOnlyColorsHead(Collection<TrafficLightColor> colors, CallbackInfo ci) {
        if (this.horizontal_traffic$yellowFlashingEnabled && !GreenFlashHelper.isApplyingYellowFlash) {
            ci.cancel();
        }
    }

    @Inject(method = "enableColors", at = @At("HEAD"), cancellable = true, remap = false)
    private void onEnableColorsHead(Collection<TrafficLightColor> colors, CallbackInfo ci) {
        if (this.horizontal_traffic$yellowFlashingEnabled && !GreenFlashHelper.isApplyingYellowFlash) {
            ci.cancel();
        }
    }

    @Inject(method = "disableColors", at = @At("HEAD"), cancellable = true, remap = false)
    private void onDisableColorsHead(Collection<TrafficLightColor> colors, CallbackInfo ci) {
        if (this.horizontal_traffic$yellowFlashingEnabled && !GreenFlashHelper.isApplyingYellowFlash) {
            ci.cancel();
        }
    }

    @Inject(method = "enableOnlyColors", at = @At("TAIL"), remap = false)
    private void onEnableOnlyColors(Collection<TrafficLightColor> colors, CallbackInfo ci) {
        syncBlock();
    }

    @Inject(method = "enableColors", at = @At("TAIL"), remap = false)
    private void onEnableColors(Collection<TrafficLightColor> colors, CallbackInfo ci) {
        syncBlock();
    }

    @Inject(method = "disableColors", at = @At("TAIL"), remap = false)
    private void onDisableColors(Collection<TrafficLightColor> colors, CallbackInfo ci) {
        syncBlock();
    }

    private void syncBlock() {
        Level level = ((BlockEntity) (Object) this).getLevel();
        if (level != null && !level.isClientSide()) {
            BlockPos pos = ((BlockEntity) (Object) this).getBlockPos();
            BlockState state = ((BlockEntity) (Object) this).getBlockState();
            level.sendBlockUpdated(pos, state, state, Block.UPDATE_ALL);
        }
    }
}
