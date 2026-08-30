package com.github.postyizhan.betterquesting.network.operation;

import com.github.postyizhan.betterquesting.network.NbtFieldAllowlist;
import com.github.postyizhan.betterquesting.network.NbtLimits;
import com.github.postyizhan.betterquesting.platform.api.PlayerIdentity;
import java.util.Objects;
import net.minecraft.NBTTagCompound;

/**
 * Adapts a semantic NBT admission schema to the opaque mutation-handler seam.
 *
 * <p>This is deliberately an adapter, not a registered business mutation. A future server-authored
 * handler supplies its own explicit {@link NbtFieldAllowlist}, and the adapter refuses the opaque
 * bytes before invoking business code. Rejected input throws from the handler, which the existing
 * dispatcher maps to {@link MutationRejectionReason#HANDLER_FAILED}; the deduplicator therefore
 * publishes neither a result nor a partial business state.</p>
 */
public final class NbtMutationPayloadHandler implements ServerMutationHandler {
    private final NbtLimits limits;
    private final NbtFieldAllowlist allowlist;
    private final NbtMutationHandler delegate;

    public NbtMutationPayloadHandler(
        NbtLimits limits,
        NbtFieldAllowlist allowlist,
        NbtMutationHandler delegate
    ) {
        this.limits = Objects.requireNonNull(limits, "limits");
        this.allowlist = Objects.requireNonNull(allowlist, "allowlist");
        this.delegate = Objects.requireNonNull(delegate, "delegate");
    }

    @Override
    public byte[] apply(PlayerIdentity identity, byte[] payload) throws Exception {
        NbtFieldAllowlist.AdmissionResult admission =
            NbtFieldAllowlist.admit(payload, limits, allowlist);
        if (!admission.accepted()) {
            throw new RejectedPayloadException(admission);
        }
        NBTTagCompound detached = admission.root().orElseThrow();
        return delegate.apply(identity, detached);
    }

    @FunctionalInterface
    public interface NbtMutationHandler {
        byte[] apply(PlayerIdentity identity, NBTTagCompound payload) throws Exception;
    }

    public static final class RejectedPayloadException extends IllegalArgumentException {
        private static final long serialVersionUID = 1L;

        private final NbtFieldAllowlist.RejectionReason reason;
        private final String fieldPath;

        private RejectedPayloadException(NbtFieldAllowlist.AdmissionResult admission) {
            super("NBT mutation payload rejected: " + admission.rejectionReason()
                + (admission.fieldPath().isEmpty() ? "" : " at " + admission.fieldPath()));
            this.reason = admission.rejectionReason();
            this.fieldPath = admission.fieldPath();
        }

        public NbtFieldAllowlist.RejectionReason reason() {
            return reason;
        }

        public String fieldPath() {
            return fieldPath;
        }
    }
}
