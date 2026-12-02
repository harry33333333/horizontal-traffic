package com.trafficcraft.horizontaltraffic.util;

import com.trafficcraft.horizontaltraffic.HorizontalTrafficMod;
import de.mrjulsen.trafficcraft.block.data.TrafficLightColor;
import de.mrjulsen.trafficcraft.block.entity.TrafficLightBlockEntity;
import de.mrjulsen.trafficcraft.data.TrafficLightSchedule;
import de.mrjulsen.trafficcraft.data.TrafficLightScheduleEntryData;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

public class GreenFlashHelper {

    public static final int GREEN_ARRIVAL_BUFFER_TICKS = 20;

    public static boolean lastConfigGreenFlash = true;
    public static boolean lastConfigYellowFlash = false;
    public static boolean lastConfigCountdown = true;
    public static boolean isApplyingYellowFlash = false;

    public enum SignalState {
        GREEN,
        YELLOW,
        RED,
        OFF
    }

    public static class SignalPhaseInfo {
        public final SignalState currentState;
        public final int remainingTicks;
        public final int ticksUntilNextGreen;
        public final int cycleTicks;
        public final int totalGreenTicks;
        public final int totalRedTicks;

        public SignalPhaseInfo(SignalState currentState, int remainingTicks, int ticksUntilNextGreen,
                               int cycleTicks, int totalGreenTicks, int totalRedTicks) {
            this.currentState = currentState;
            this.remainingTicks = remainingTicks;
            this.ticksUntilNextGreen = ticksUntilNextGreen;
            this.cycleTicks = cycleTicks;
            this.totalGreenTicks = totalGreenTicks;
            this.totalRedTicks = totalRedTicks;
        }
    }

    public static class ScheduleTimelineResult {
        public final int remainingTicks;
        public final int totalPhaseDuration;
        public final boolean isGreen;

        public ScheduleTimelineResult(int remainingTicks, int totalPhaseDuration, boolean isGreen) {
            this.remainingTicks = remainingTicks;
            this.totalPhaseDuration = totalPhaseDuration;
            this.isGreen = isGreen;
        }
    }

    private static final class ChangeEvent {
        final int tick;
        final boolean hasGreen;
        final boolean hasRed;
        final boolean hasYellow;
        final SignalState state;

        ChangeEvent(int tick, boolean hasGreen, boolean hasRed, boolean hasYellow) {
            this.tick = tick;
            this.hasGreen = hasGreen;
            this.hasRed = hasRed;
            this.hasYellow = hasYellow;
            if (hasYellow) {
                this.state = SignalState.YELLOW;
            } else if (hasGreen) {
                this.state = SignalState.GREEN;
            } else if (hasRed) {
                this.state = SignalState.RED;
            } else {
                this.state = SignalState.OFF;
            }
        }
    }

    private static final class ParsedTimeline {
        final int totalDuration;
        final int cycleTicks;
        final List<ChangeEvent> events;

        ParsedTimeline(int totalDuration, int cycleTicks, List<ChangeEvent> events) {
            this.totalDuration = totalDuration;
            this.cycleTicks = cycleTicks;
            this.events = events;
        }
    }

    public static int toCycleTick(TrafficLightSchedule schedule, int rawTicks) {
        if (schedule == null) {
            return Math.max(0, rawTicks - 1);
        }
        int totalDuration = schedule.getTotalDurationTicks();
        if (totalDuration <= 0) {
            return Math.max(0, rawTicks - 1);
        }
        boolean loop = schedule.isLoop();
        int cycleTicks = loop ? (totalDuration + 2) : totalDuration;
        if (rawTicks <= 0) {
            return loop ? (cycleTicks - 1) : 0;
        }
        int adjusted = rawTicks - 1;
        return loop ? Math.floorMod(adjusted, cycleTicks) : Math.min(cycleTicks - 1, adjusted);
    }

    private static ParsedTimeline parseTimeline(TrafficLightSchedule schedule, int targetPhase, boolean isRemote) {
        if (schedule == null || schedule.getEntries() == null || schedule.getEntries().isEmpty()) {
            return null;
        }

        List<TrafficLightScheduleEntryData> entries = schedule.getEntries();
        int totalDuration = 0;
        for (TrafficLightScheduleEntryData e : entries) {
            totalDuration += e.getDurationTicks();
        }
        if (totalDuration <= 0) {
            return null;
        }
        boolean loop = schedule.isLoop();
        // Looping TrafficCraft schedules execute ticks 0..totalDuration and reset on tick totalDuration+1.
        int cycleTicks = loop ? (totalDuration + 2) : totalDuration;

        List<ChangeEvent> events = new ArrayList<>();
        int cum = 0;
        for (TrafficLightScheduleEntryData e : entries) {
            cum += e.getDurationTicks();
            if (!isRemote || e.getPhaseId() == targetPhase) {
                boolean hasGreen = false;
                boolean hasRed = false;
                boolean hasYellow = false;
                List<TrafficLightColor> colors = e.getEnabledColors();
                if (colors != null) {
                    for (TrafficLightColor c : colors) {
                        if (c == TrafficLightColor.GREEN || (c != null && c.isSimilar(TrafficLightColor.GREEN))) {
                            hasGreen = true;
                        } else if (c == TrafficLightColor.RED || (c != null && c.isSimilar(TrafficLightColor.RED))) {
                            hasRed = true;
                        } else if (c == TrafficLightColor.YELLOW || (c != null && c.isSimilar(TrafficLightColor.YELLOW))) {
                            hasYellow = true;
                        }
                    }
                }
                int clampedTick = Math.max(0, Math.min(cycleTicks - 1, cum));
                events.add(new ChangeEvent(clampedTick, hasGreen, hasRed, hasYellow));
            }
        }

        if (events.isEmpty()) {
            return null;
        }

        // Stable sort by trigger tick
        events.sort((a, b) -> Integer.compare(a.tick, b.tick));

        // Deduplicate events occurring at the exact same tick: later entry in schedule order wins
        List<ChangeEvent> dedup = new ArrayList<>();
        for (ChangeEvent ev : events) {
            if (!dedup.isEmpty() && dedup.get(dedup.size() - 1).tick == ev.tick) {
                dedup.set(dedup.size() - 1, ev);
            } else {
                dedup.add(ev);
            }
        }
        return new ParsedTimeline(totalDuration, cycleTicks, dedup);
    }

    private static int findActiveIndex(List<ChangeEvent> events, int normT) {
        for (int i = events.size() - 1; i >= 0; i--) {
            if (events.get(i).tick <= normT) {
                return i;
            }
        }
        return events.size() - 1;
    }

    public static SignalPhaseInfo analyzeSchedule(TrafficLightSchedule schedule, int currentTick, int targetPhase, boolean isRemote) {
        return analyzeScheduleInternal(schedule, currentTick, targetPhase, isRemote);
    }

    private static SignalPhaseInfo analyzeScheduleInternal(TrafficLightSchedule schedule, long currentTick, int targetPhase, boolean isRemote) {
        ParsedTimeline timeline = parseTimeline(schedule, targetPhase, isRemote);
        if (timeline == null) {
            return new SignalPhaseInfo(SignalState.OFF, -1, -1, 0, 0, 0);
        }

        int totalDuration = timeline.cycleTicks;
        List<ChangeEvent> events = timeline.events;
        int n = events.size();
        boolean loop = schedule.isLoop();

        int totalGreenTicks = 0;
        if (n == 1) {
            if (events.get(0).state == SignalState.GREEN) {
                totalGreenTicks = totalDuration;
            }
        } else {
            for (int i = 0; i < n; i++) {
                ChangeEvent ev = events.get(i);
                if (ev.state == SignalState.GREEN) {
                    int nextTick = events.get((i + 1) % n).tick;
                    int segDur = nextTick - ev.tick;
                    if (segDur <= 0) {
                        segDur += totalDuration;
                    }
                    totalGreenTicks += segDur;
                }
            }
        }
        int totalRedTicks = totalDuration - totalGreenTicks;
        int reportedCycleTicks = loop ? totalDuration : 0;

        if (!loop && (currentTick < 0 || currentTick >= totalDuration)) {
            return new SignalPhaseInfo(SignalState.OFF, -1, -1, 0, totalGreenTicks, totalRedTicks);
        }

        int normT = loop ? Math.floorMod(currentTick, totalDuration) : (int) currentTick;
        int activeIdx = findActiveIndex(events, normT);
        SignalState currentState = events.get(activeIdx).state;

        int endT = -1;
        for (int step = 1; step <= n; step++) {
            int nextIdx = (activeIdx + step) % n;
            ChangeEvent nextEv = events.get(nextIdx);
            if (nextEv.state != currentState) {
                endT = nextEv.tick;
                break;
            }
        }

        int remainingTicks = -1;
        if (endT != -1) {
            if (endT > normT) {
                remainingTicks = endT - normT;
            } else if (loop) {
                remainingTicks = (totalDuration - normT) + endT;
            }
        }

        int ticksUntilNextGreen = -1;
        if (currentState == SignalState.GREEN) {
            ticksUntilNextGreen = 0;
        } else {
            for (int step = 1; step <= n; step++) {
                int nextIdx = (activeIdx + step) % n;
                ChangeEvent nextEv = events.get(nextIdx);
                if (nextEv.state == SignalState.GREEN) {
                    if (nextEv.tick > normT) {
                        ticksUntilNextGreen = nextEv.tick - normT;
                    } else if (loop) {
                        ticksUntilNextGreen = (totalDuration - normT) + nextEv.tick;
                    }
                    break;
                }
            }
        }

        return new SignalPhaseInfo(currentState, remainingTicks, ticksUntilNextGreen, reportedCycleTicks, totalGreenTicks, totalRedTicks);
    }

    public static int predictWaitTicksAtOffset(TrafficLightSchedule schedule, int currentTick, int offsetTicks, int targetPhase, boolean isRemote) {
        long safeOffset = Math.max(0L, offsetTicks);
        long arrivalTick = (long) currentTick + safeOffset;
        SignalPhaseInfo info = analyzeScheduleInternal(schedule, arrivalTick, targetPhase, isRemote);
        if (info.totalGreenTicks <= 0) {
            return -1;
        }
        if (info.currentState == SignalState.GREEN) {
            if (info.remainingTicks < 0 || info.remainingTicks >= GREEN_ARRIVAL_BUFFER_TICKS) {
                return 0;
            }
            if (info.cycleTicks <= 0) {
                return -1;
            }
            SignalPhaseInfo afterGreen = analyzeScheduleInternal(schedule, arrivalTick + info.remainingTicks, targetPhase, isRemote);
            if (afterGreen.ticksUntilNextGreen < 0) {
                return -1;
            }
            return info.remainingTicks + afterGreen.ticksUntilNextGreen;
        }
        return info.ticksUntilNextGreen;
    }

    public static ScheduleTimelineResult calculateRemainingTicks(TrafficLightSchedule schedule, int currentTick, int targetPhase, boolean isRemote) {
        ParsedTimeline timeline = parseTimeline(schedule, targetPhase, isRemote);
        if (timeline == null) {
            return new ScheduleTimelineResult(-1, 0, false);
        }

        int totalDuration = timeline.cycleTicks;
        List<ChangeEvent> events = timeline.events;
        int normT = Math.floorMod(currentTick, totalDuration);
        int activeIdx = findActiveIndex(events, normT);

        ChangeEvent active = events.get(activeIdx);
        // Yellow phase does not count down!
        if (active.hasYellow) {
            return new ScheduleTimelineResult(-1, 0, false);
        }

        boolean isGreen = active.hasGreen;
        if (!isGreen && !active.hasRed) {
            return new ScheduleTimelineResult(-1, 0, false);
        }

        // Find the next event that changes this color
        int n = events.size();
        int endT = -1;
        for (int step = 1; step <= n; step++) {
            int nextIdx = (activeIdx + step) % n;
            ChangeEvent nextEv = events.get(nextIdx);
            boolean hasSameColor = isGreen ? nextEv.hasGreen : nextEv.hasRed;
            if (!hasSameColor || nextEv.hasYellow) {
                endT = nextEv.tick;
                break;
            }
        }

        if (endT == -1) {
            return new ScheduleTimelineResult(-1, 0, false);
        }

        // Find the start event of this continuous color phase
        int startT = active.tick;
        for (int step = 1; step <= n; step++) {
            int prevIdx = (activeIdx - step + n) % n;
            ChangeEvent prevEv = events.get(prevIdx);
            boolean hasSameColor = isGreen ? prevEv.hasGreen : prevEv.hasRed;
            if (!hasSameColor || prevEv.hasYellow) {
                startT = events.get((prevIdx + 1) % n).tick;
                break;
            }
        }

        int rem;
        if (endT > normT) {
            rem = endT - normT;
        } else {
            if (!schedule.isLoop()) {
                return new ScheduleTimelineResult(-1, 0, false);
            }
            rem = (totalDuration - normT) + endT;
        }

        int totalPhaseDur;
        if (endT > startT) {
            totalPhaseDur = endT - startT;
        } else {
            totalPhaseDur = (totalDuration - startT) + endT;
        }

        return new ScheduleTimelineResult(rem, totalPhaseDur, isGreen);
    }

    public static int getRemainingGreenTicks(TrafficLightSchedule schedule, int currentTick, int targetPhase, boolean isRemote) {
        ScheduleTimelineResult res = calculateRemainingTicks(schedule, currentTick, targetPhase, isRemote);
        return res.isGreen ? res.remainingTicks : -1;
    }

    public static boolean hasYellowSlot(TrafficLightBlockEntity light) {
        if (light == null) return false;
        for (int i = 0; i < light.getColorSlotCount(); i++) {
            TrafficLightColor c = light.getColorOfSlot(i);
            if (c == TrafficLightColor.YELLOW || (c != null && c.isSimilar(TrafficLightColor.YELLOW))) {
                return true;
            }
        }
        return false;
    }

    public static void applyPhaseInfo(IGreenFlashConfigurable config, SignalPhaseInfo phaseInfo, long gameTime) {
        if (config == null || phaseInfo == null) return;
        config.setFullRemainingTicks(phaseInfo.remainingTicks);
        config.setTicksUntilNextGreen(phaseInfo.ticksUntilNextGreen);
        config.setCycleDurationTicks(phaseInfo.cycleTicks);
        config.setGreenDurationTicks(phaseInfo.totalGreenTicks);
        config.setLastSignalUpdateGameTime(gameTime);
    }

    public static void clearScheduleRuntimeState(IGreenFlashConfigurable config, long gameTime) {
        if (config == null) return;
        config.setFullRemainingTicks(-1);
        config.setTicksUntilNextGreen(-1);
        config.setCycleDurationTicks(0);
        config.setGreenDurationTicks(0);
        config.setLastSignalUpdateGameTime(gameTime);
    }

    public static void updateStaticLightState(TrafficLightBlockEntity light, long gameTime) {
        if (light == null) return;
        IGreenFlashConfigurable config = (IGreenFlashConfigurable) light;
        boolean isGreen = light.isColorEnabled(TrafficLightColor.GREEN, true)
                && !light.isColorEnabled(TrafficLightColor.YELLOW, true)
                && !light.isColorEnabled(TrafficLightColor.RED, true);
        config.setFullRemainingTicks(-1);
        config.setTicksUntilNextGreen(isGreen ? 0 : -1);
        config.setCycleDurationTicks(0);
        config.setGreenDurationTicks(0);
        config.setLastSignalUpdateGameTime(gameTime);
    }

    public static void updateLightState(TrafficLightBlockEntity light, TrafficLightSchedule schedule, int currentTick, int phaseId, boolean isRemote) {
        if (light == null) return;
        IGreenFlashConfigurable config = (IGreenFlashConfigurable) light;
        Level level = light.getLevel();
        long gameTime = level != null ? level.getGameTime() : 0L;

        if (config.isYellowFlashingEnabled()) {
            clearScheduleRuntimeState(config, gameTime);
            handleYellowFlashing(light, level);
            resetCountdown(light);
            return;
        }

        SignalPhaseInfo phaseInfo = analyzeSchedule(schedule, currentTick, phaseId, isRemote);
        applyPhaseInfo(config, phaseInfo, gameTime);

        // User requirement: When yellow light is lit, countdown does NOT display!
        if (light.isColorEnabled(TrafficLightColor.YELLOW, true)) {
            resetCountdown(light);
            return;
        }

        if (schedule == null || schedule.getEntries() == null || schedule.getEntries().isEmpty()) {
            resetCountdown(light);
            return;
        }

        ScheduleTimelineResult res = calculateRemainingTicks(schedule, currentTick, phaseId, isRemote);

        TrafficLightColor currentColor = res.isGreen ? TrafficLightColor.GREEN : TrafficLightColor.RED;

        // User requirement: 在红灯或者绿灯倒计时前第11s时候，对应的红灯或者绿灯，会很快地闪一下（0.2s完成，即 4 ticks：220~217 ticks remaining）
        // 当然如果不足12s（< 240 ticks），那就不用闪了。
        if (config.isCountdownEnabled() && hasYellowSlot(light) && res.totalPhaseDuration >= 240) {
            if (res.remainingTicks >= 217 && res.remainingTicks <= 220) {
                if (light.isColorEnabled(currentColor, true)) {
                    light.enableOnlyColors(List.of());
                    syncBlockEntity(light);
                }
            } else if (res.remainingTicks < 217 && (!res.isGreen || !config.isGreenFlashEnabled() || res.remainingTicks > 60)) {
                if (!light.isColorEnabled(currentColor, true)) {
                    light.enableOnlyColors(List.of(currentColor));
                    syncBlockEntity(light);
                }
            }
        }

        // Handle green flashing in final 3 seconds (60 ticks)
        if (res.isGreen) {
            if (config.isGreenFlashEnabled() && res.remainingTicks > 0 && res.remainingTicks <= 60) {
                handleFlashing(light, res.remainingTicks);
            }
        }

        // Countdown: only on lights with a yellow slot
        if (!config.isCountdownEnabled() || !hasYellowSlot(light)) {
            resetCountdown(light);
            return;
        }

        int number = 0;
        if (res.remainingTicks >= 1 && res.remainingTicks <= 180) {
            number = (res.remainingTicks + 19) / 20;
        }

        setCountdownState(light, number, res.isGreen);
    }

    public static void resetCountdown(TrafficLightBlockEntity light) {
        if (light == null) return;
        IGreenFlashConfigurable config = (IGreenFlashConfigurable) light;
        if (config.getCountdownNumber() != 0) {
            setCountdownState(light, 0, false);
        }
    }

    public static void setCountdownState(TrafficLightBlockEntity light, int number, boolean isGreen) {
        IGreenFlashConfigurable config = (IGreenFlashConfigurable) light;
        if (config.getCountdownNumber() != number || config.isCountdownGreen() != isGreen) {
            config.setCountdownNumber(number);
            config.setCountdownGreen(isGreen);
            syncBlockEntity(light);
        }
    }

    public static void handleFlashing(TrafficLightBlockEntity light, int remainingTicks) {
        if (light == null || remainingTicks <= 0 || remainingTicks > 60) {
            return;
        }

        int halfSecIndex = (remainingTicks - 1) / 10;
        boolean shouldBeOn = (halfSecIndex % 2 == 0);

        boolean isCurrentlyOn = light.isColorEnabled(TrafficLightColor.GREEN, true);
        if (shouldBeOn && !isCurrentlyOn) {
            light.enableOnlyColors(List.of(TrafficLightColor.GREEN));
            syncBlockEntity(light);
            HorizontalTrafficMod.LOGGER.debug("[GreenFlash] Light at {} FLASH ON (rem={})", light.getBlockPos(), remainingTicks);
        } else if (!shouldBeOn && isCurrentlyOn) {
            light.enableOnlyColors(List.of());
            syncBlockEntity(light);
            HorizontalTrafficMod.LOGGER.debug("[GreenFlash] Light at {} FLASH OFF (rem={})", light.getBlockPos(), remainingTicks);
        }
    }

    public static void handleYellowFlashing(TrafficLightBlockEntity light, Level level) {
        if (light == null || level == null || level.isClientSide()) {
            return;
        }

        // 1s flash cycle (20 ticks): 0..9 (10 ticks / 0.5s) ON, 10..19 (10 ticks / 0.5s) OFF
        long gameTime = level.getGameTime();
        boolean shouldBeOn = (gameTime % 20) < 10;

        boolean isYellowOn = light.isColorEnabled(TrafficLightColor.YELLOW, true);
        boolean hasNonYellow = false;
        for (TrafficLightColor c : light.getEnabledColors()) {
            if (c != TrafficLightColor.YELLOW && !c.isSimilar(TrafficLightColor.YELLOW)) {
                hasNonYellow = true;
                break;
            }
        }

        try {
            isApplyingYellowFlash = true;
            if (shouldBeOn) {
                if (!isYellowOn || hasNonYellow) {
                    light.enableOnlyColors(List.of(TrafficLightColor.YELLOW));
                    syncBlockEntity(light);
                }
            } else {
                if (isYellowOn || hasNonYellow) {
                    light.enableOnlyColors(List.of());
                    syncBlockEntity(light);
                }
            }
        } finally {
            isApplyingYellowFlash = false;
        }
    }

    public static void syncBlockEntity(TrafficLightBlockEntity light) {
        Level level = light.getLevel();
        if (level != null && !level.isClientSide()) {
            BlockPos pos = light.getBlockPos();
            BlockState state = light.getBlockState();
            level.sendBlockUpdated(pos, state, state, Block.UPDATE_ALL);
        }
    }
}
