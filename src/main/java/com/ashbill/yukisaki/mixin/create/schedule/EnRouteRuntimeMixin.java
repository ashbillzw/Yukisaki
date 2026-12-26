package com.ashbill.yukisaki.mixin.create.schedule;

import com.ashbill.yukisaki.schedule.EnRoute;
import com.ashbill.yukisaki.schedule.TrainDoors;
import com.ashbill.yukisaki.schedule.DoorInstruction;
import com.ashbill.yukisaki.schedule.PlayDiscInstruction;
import com.ashbill.yukisaki.schedule.music.TrainDiscPacket;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.graph.DiscoveredPath;
import com.simibubi.create.content.trains.schedule.Schedule;
import com.simibubi.create.content.trains.schedule.ScheduleRuntime;
import com.simibubi.create.content.trains.schedule.ScheduleRuntime.State;
import com.simibubi.create.content.trains.schedule.destination.ScheduleInstruction;
import net.minecraft.nbt.CompoundTag;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ScheduleRuntime.class, remap = false)
public abstract class EnRouteRuntimeMixin implements TrainDoors.Access {
    @Shadow Train train;
    @Shadow Schedule schedule;
    @Shadow String currentTitle;
    @Shadow public State state;
    @Shadow public int currentEntry;
    @Shadow public boolean paused;
    @Shadow public boolean displayLinkUpdateRequested;

    @Unique private TrainDoors yukisaki$doors;
    @Unique private int yukisaki$leg = -1;
    @Unique private int yukisaki$atStop = -1;
    @Unique private double yukisaki$metres;
    @Unique private double yukisaki$remaining;
    @Unique private int yukisaki$elapsed;
    @Unique private int yukisaki$fired;
    @Unique private String yukisaki$routeTitle;

    @Override public TrainDoors yukisaki$doors() { return yukisaki$doors; }

    @Override
    public void yukisaki$setTitle(String title) {
        currentTitle = yukisaki$routeTitle = title;
        displayLinkUpdateRequested = true;
    }

    @Override
    public void yukisaki$travel(double distance) {
        if (state != State.IN_TRANSIT || paused || distance == 0 || train.navigation.destination == null
                || train.currentStation != null || currentEntry >= schedule.entries.size()
                || EnRoute.groups(schedule.entries.get(currentEntry)).isEmpty()) return;
        if (yukisaki$leg != currentEntry) {
            yukisaki$beginLeg();
            yukisaki$trigger(0, train.navigation.distanceToDestination, false);
        }
        yukisaki$metres += distance;
    }

    @Unique
    private void yukisaki$beginLeg() {
        yukisaki$leg = currentEntry;
        yukisaki$elapsed = yukisaki$fired = 0;
        yukisaki$metres = yukisaki$remaining = 0;
    }

    @Inject(method = "startCurrentInstruction", at = @At("HEAD"), cancellable = true)
    private void yukisaki$standalone(CallbackInfoReturnable<DiscoveredPath> cir) {
        if (state != State.PRE_TRANSIT || currentEntry >= schedule.entries.size()) return;
        var action = schedule.entries.get(currentEntry).instruction;
        if (action instanceof PlayDiscInstruction disc) disc.play(train);
        else if (action instanceof DoorInstruction door) door.execute(train, yukisaki$doors);
        else return;
        currentEntry++;
        cir.setReturnValue(null);
    }

    // Create only increments this counter for an active navigation, after its pause and derail checks.
    @Inject(method = "tick", at = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
            target = "Lcom/simibubi/create/content/trains/schedule/ScheduleRuntime;ticksInTransit:I"))
    private void yukisaki$onJourney(CallbackInfo ci) {
        if (state != State.IN_TRANSIT || currentEntry >= schedule.entries.size()) return;
        var entry = schedule.entries.get(currentEntry);
        if (EnRoute.groups(entry).isEmpty() || !EnRoute.supports(entry.instruction)) return;
        if (yukisaki$leg != currentEntry) {
            // A signal can hold the train at the origin after navigation has already started.
            if (train.getCurrentStation() != null || train.speed == 0) return;
            yukisaki$beginLeg();
        }
        yukisaki$elapsed++;
        yukisaki$remaining = Math.max(0, train.navigation.distanceToDestination);
        yukisaki$trigger(yukisaki$elapsed, yukisaki$remaining, false);
    }

    @Unique
    private void yukisaki$trigger(int ticks, double remaining, boolean atStop) {
        var groups = EnRoute.groups(schedule.entries.get(currentEntry));
        for (int i = 0; i < groups.size(); i++) {
            int bit = 1 << i;
            EnRoute.Group group = groups.get(i);
            if ((yukisaki$fired & bit) != 0 || !group.due(ticks, yukisaki$metres, remaining, atStop)) continue;
            yukisaki$fired |= bit;
            for (ScheduleInstruction action : group.actions)
                EnRoute.execute(action, train);
        }
    }

    @Inject(method = "destinationReached", at = @At("HEAD"))
    private void yukisaki$finishLeg(CallbackInfo ci) {
        if (state != State.IN_TRANSIT) return;
        yukisaki$atStop = -1;
        if (!paused && schedule != null && currentEntry >= 0 && currentEntry < schedule.entries.size()) {
            var entry = schedule.entries.get(currentEntry);
            var groups = EnRoute.groups(entry);
            if (yukisaki$leg == currentEntry) {
                // The arrival callback precedes Train.updateNavigationTarget on the final tick.
                yukisaki$metres += yukisaki$remaining;
                yukisaki$trigger(yukisaki$elapsed, 0, false);
            } else if (train.navigation.destination != null && train.navigation.distanceToDestination == 0) {
                yukisaki$fired = 0;
                yukisaki$metres = train.navigation.distanceStartedAt;
                yukisaki$trigger(0, 0, false);
            }
            if (entry.instruction.supportsConditions() && train.currentStation != null) {
                for (var group : groups) {
                    if (group.trigger != EnRoute.Trigger.ARRIVE) continue;
                    yukisaki$fired = 0;
                    yukisaki$atStop = 0;
                    yukisaki$trigger(0, 0, true);
                    break;
                }
            }
        }
        yukisaki$leg = -1;
    }

    @Inject(method = "tickConditions", at = @At("HEAD"))
    private void yukisaki$duringStop(CallbackInfo ci) {
        if (yukisaki$atStop < 0) return;
        if (train.currentStation == null) yukisaki$atStop = -1;
        else yukisaki$trigger(++yukisaki$atStop, 0, true);
    }

    @Inject(method = {"discardSchedule", "setSchedule"}, at = @At("HEAD"))
    private void yukisaki$stopOldDisc(CallbackInfo ci) {
        if (schedule != null) TrainDiscPacket.stop(train);
    }

    // Navigation can be interrupted and replanned without starting a new leg. Only clear on arrival
    // or schedule replacement. Keep the same fired bits across a world save during replanning.
    @Inject(method = "reset", at = @At("RETURN"))
    private void yukisaki$resetJourney(CallbackInfo ci) {
        yukisaki$leg = -1;
        yukisaki$remaining = 0;
        yukisaki$routeTitle = null;
        yukisaki$atStop = -1;
        yukisaki$doors = new TrainDoors();
    }

    @Inject(method = "write", at = @At("RETURN"))
    private void yukisaki$saveProgress(CallbackInfoReturnable<CompoundTag> cir) {
        CompoundTag tag = cir.getReturnValue();
        yukisaki$doors.write(tag);
        if (state == State.POST_TRANSIT && yukisaki$atStop >= 0) {
            tag.putInt("YukisakiStopTicks", yukisaki$atStop);
            tag.putInt("YukisakiStopFired", yukisaki$fired);
        }
        if (yukisaki$leg == currentEntry) {
            CompoundTag leg = new CompoundTag();
            leg.putInt("Entry", currentEntry);
            leg.putInt("Ticks", yukisaki$elapsed);
            if (yukisaki$metres > 0) leg.putDouble("Metres", yukisaki$metres);
            leg.putInt("Fired", yukisaki$fired);
            tag.put("YukisakiJourney", leg);
        }
        if (yukisaki$routeTitle != null && yukisaki$routeTitle.equals(currentTitle))
            tag.putString("YukisakiRouteTitle", currentTitle);
    }

    @Inject(method = "read", at = @At("RETURN"))
    private void yukisaki$loadProgress(CompoundTag tag, CallbackInfo ci) {
        if (schedule == null) return;
        yukisaki$doors.read(tag);
        if (state == State.POST_TRANSIT && tag.contains("YukisakiStopTicks")) {
            yukisaki$atStop = tag.getInt("YukisakiStopTicks");
            yukisaki$fired = tag.getInt("YukisakiStopFired");
        }
        if (tag.contains("YukisakiRouteTitle"))
            currentTitle = yukisaki$routeTitle = tag.getString("YukisakiRouteTitle");
        if (!tag.contains("YukisakiJourney") || currentEntry < 0 || currentEntry >= schedule.entries.size()) return;
        CompoundTag leg = tag.getCompound("YukisakiJourney");
        if (leg.getInt("Entry") != currentEntry) return;
        yukisaki$leg = currentEntry;
        yukisaki$elapsed = leg.getInt("Ticks");
        yukisaki$metres = leg.getDouble("Metres");
        yukisaki$fired = leg.getInt("Fired");
    }
}
