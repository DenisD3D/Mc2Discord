package fr.denisd3d.mc2discord.fabric.mixin;

//? if fabric {
import fr.denisd3d.mc2discord.fabric.events.PlayerCompletedAdvancementCallback;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayDeque;
import java.util.Deque;

@Mixin(PlayerAdvancements.class)
public class PlayerAdvancementsMixin {

    @Shadow
    private ServerPlayer player;

    // award() can be re-entered (e.g. advancement rewards running functions), so keep a stack
    @Unique
    private final Deque<Boolean> mc2discord$wasDone = new ArrayDeque<>();

    @SuppressWarnings("SameReturnValue")
    @Shadow
    public AdvancementProgress getOrStartProgress(AdvancementHolder advancementHolder) {
        return null;
    }

    @Inject(method = "award", at = @At("HEAD"))
    private void beforeGrantCriterion(AdvancementHolder advancementHolder, String string, CallbackInfoReturnable<Boolean> cir) {
        mc2discord$wasDone.push(this.getOrStartProgress(advancementHolder).isDone());
    }

    @Inject(method = "award", at = @At("RETURN"))
    private void grantCriterion(AdvancementHolder advancementHolder, String string, CallbackInfoReturnable<Boolean> cir) {
        boolean wasDone = mc2discord$wasDone.pop();
        // Only fire when this call actually completed the advancement (matches vanilla's announce condition)
        if (wasDone || !cir.getReturnValueZ() || !this.getOrStartProgress(advancementHolder).isDone())
            return;
        PlayerCompletedAdvancementCallback.EVENT.invoker().onPlayerAdvancement(player, advancementHolder);
    }
}
//?}
