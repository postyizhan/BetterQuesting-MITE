package com.github.postyizhan.betterquesting.evidence.mixin;

import com.github.postyizhan.betterquesting.evidence.QuestClickEvidence;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimRequest;
import com.github.postyizhan.betterquesting.network.claim.RewardClaimResult;
import com.github.postyizhan.betterquesting.platform.fml.client.RewardClaimClientWiring;
import java.util.function.Consumer;
import moddedmite.rustedironcore.network.Packet;
import net.minecraft.EntityPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = RewardClaimClientWiring.class, remap = false)
abstract class ClaimClientMixin {
    @Inject(method = "sendRequest(Lcom/github/postyizhan/betterquesting/network/claim/RewardClaimRequest;"
        + "Ljava/util/function/Consumer;)Z", at = @At("RETURN"))
    private static void bqEvidence$sent(RewardClaimRequest request, Consumer<Packet> sender,
                                        CallbackInfoReturnable<Boolean> ci) {
        if (ci.getReturnValueZ()) QuestClickEvidence.sent(request);
    }

    @Inject(method = "receiveClaim", at = @At("RETURN"))
    private static void bqEvidence$received(EntityPlayer player, RewardClaimResult result, CallbackInfo ci) {
        QuestClickEvidence.received(result);
    }
}
