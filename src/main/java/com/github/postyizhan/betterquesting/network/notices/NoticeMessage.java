package com.github.postyizhan.betterquesting.network.notices;

import com.github.postyizhan.betterquesting.api.notifications.NoticeConfig;
import java.util.Objects;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.NBTTagCompound;

/**
 * Decoded S2C quest notification payload.
 */
public record NoticeMessage(
    String mainText,
    String subText,
    @Nullable UUID questId,
    @Nullable NBTTagCompound iconNbt,
    String sound,
    NoticeConfig config
) {
    public NoticeMessage {
        Objects.requireNonNull(mainText, "mainText");
        Objects.requireNonNull(subText, "subText");
        Objects.requireNonNull(sound, "sound");
        config = config == null ? new NoticeConfig() : config;
        iconNbt = iconNbt == null ? null : (NBTTagCompound) iconNbt.copy();
    }
}
