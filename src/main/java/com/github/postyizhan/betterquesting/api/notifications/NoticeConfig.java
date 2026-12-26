package com.github.postyizhan.betterquesting.api.notifications;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtNumbers;
import net.minecraft.NBTTagCompound;

/**
 * Per-notice override bundle carried server -> packet -> client.
 * Mirrors upstream {@code betterquesting.network.handlers.NoticeConfig} without client-only imports.
 * Sentinels ({@code "default"} / {@code -1} / {@link Integer#MIN_VALUE}) mean "fall back to player setting".
 */
public class NoticeConfig {
    public String style = "default";
    public String showIcon = "default";
    public String subtitleText = "";
    public float duration = -1F;
    public float fadeIn = -1F;
    public float fadeOut = -1F;
    public float titleScale = -1F;
    public float subtitleScale = -1F;
    public float iconScale = -1F;
    public int iconOffsetY = Integer.MIN_VALUE;
    public int posX = Integer.MIN_VALUE;
    public int posY = Integer.MIN_VALUE;
    public String particle = "default";
    public String animation = "default";
    public int particleCount = -1;
    public int effectTier = -1;

    public static NoticeConfig fromQuest(IQuest quest) {
        NoticeConfig c = new NoticeConfig();
        if (quest == null) return c;
        String style = quest.getProperty(NativeProps.NOTIFICATION_STYLE);
        if (style != null && !style.isEmpty()) c.style = style;
        String showIcon = quest.getProperty(NativeProps.NOTIFICATION_SHOW_ICON);
        if (showIcon != null && !showIcon.isEmpty()) c.showIcon = showIcon;
        String sub = quest.getProperty(NativeProps.NOTIFICATION_SUBTITLE);
        if (sub != null) c.subtitleText = sub;
        Float dur = quest.getProperty(NativeProps.NOTIFICATION_DURATION);
        if (dur != null) c.duration = dur;
        Float fi = quest.getProperty(NativeProps.NOTIFICATION_FADE_IN);
        if (fi != null) c.fadeIn = fi;
        Float fo = quest.getProperty(NativeProps.NOTIFICATION_FADE_OUT);
        if (fo != null) c.fadeOut = fo;
        Float ts = quest.getProperty(NativeProps.NOTIFICATION_TITLE_SCALE);
        if (ts != null) c.titleScale = ts;
        Float ss = quest.getProperty(NativeProps.NOTIFICATION_SUBTITLE_SCALE);
        if (ss != null) c.subtitleScale = ss;
        Float is = quest.getProperty(NativeProps.NOTIFICATION_ICON_SCALE);
        if (is != null) c.iconScale = is;
        Integer ioy = quest.getProperty(NativeProps.NOTIFICATION_ICON_OFFSET_Y);
        if (ioy != null) c.iconOffsetY = ioy;
        Integer px = quest.getProperty(NativeProps.NOTIFICATION_POS_X);
        if (px != null) c.posX = px;
        Integer py = quest.getProperty(NativeProps.NOTIFICATION_POS_Y);
        if (py != null) c.posY = py;
        String particle = quest.getProperty(NativeProps.COMPLETION_PARTICLE);
        if (particle != null && !particle.isEmpty()) c.particle = particle;
        String animation = quest.getProperty(NativeProps.COMPLETION_ANIMATION);
        if (animation != null && !animation.isEmpty()) c.animation = animation;
        Integer pc = quest.getProperty(NativeProps.PARTICLE_COUNT);
        if (pc != null) c.particleCount = pc;
        Integer tier = quest.getProperty(NativeProps.NOTIFICATION_EFFECT);
        if (tier != null) c.effectTier = tier;
        return c;
    }

    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        tag.setString("style", style == null ? "default" : style);
        tag.setString("showIcon", showIcon == null ? "default" : showIcon);
        tag.setString("subtitleText", subtitleText == null ? "" : subtitleText);
        tag.setFloat("duration", duration);
        tag.setFloat("fadeIn", fadeIn);
        tag.setFloat("fadeOut", fadeOut);
        tag.setFloat("titleScale", titleScale);
        tag.setFloat("subtitleScale", subtitleScale);
        tag.setFloat("iconScale", iconScale);
        tag.setInteger("iconOffsetY", iconOffsetY);
        tag.setInteger("posX", posX);
        tag.setInteger("posY", posY);
        tag.setString("particle", particle == null ? "default" : particle);
        tag.setString("animation", animation == null ? "default" : animation);
        tag.setInteger("particleCount", particleCount);
        tag.setInteger("effectTier", effectTier);
        return tag;
    }

    public static NoticeConfig readFromNBT(NBTTagCompound tag) {
        NoticeConfig c = new NoticeConfig();
        if (tag == null) return c;
        if (NbtCompat.getTagId(tag, "style") == 8) c.style = tag.getString("style");
        if (NbtCompat.getTagId(tag, "showIcon") == 8) c.showIcon = tag.getString("showIcon");
        if (NbtCompat.getTagId(tag, "subtitleText") == 8) c.subtitleText = tag.getString("subtitleText");
        if (NbtCompat.isNumeric(tag, "duration")) c.duration = NbtNumbers.readAsFloat(tag.getTag("duration"));
        if (NbtCompat.isNumeric(tag, "fadeIn")) c.fadeIn = NbtNumbers.readAsFloat(tag.getTag("fadeIn"));
        if (NbtCompat.isNumeric(tag, "fadeOut")) c.fadeOut = NbtNumbers.readAsFloat(tag.getTag("fadeOut"));
        if (NbtCompat.isNumeric(tag, "titleScale")) c.titleScale = NbtNumbers.readAsFloat(tag.getTag("titleScale"));
        if (NbtCompat.isNumeric(tag, "subtitleScale")) c.subtitleScale = NbtNumbers.readAsFloat(tag.getTag("subtitleScale"));
        if (NbtCompat.isNumeric(tag, "iconScale")) c.iconScale = NbtNumbers.readAsFloat(tag.getTag("iconScale"));
        if (NbtCompat.isNumeric(tag, "iconOffsetY")) c.iconOffsetY = NbtNumbers.readAsInt(tag.getTag("iconOffsetY"));
        if (NbtCompat.isNumeric(tag, "posX")) c.posX = NbtNumbers.readAsInt(tag.getTag("posX"));
        if (NbtCompat.isNumeric(tag, "posY")) c.posY = NbtNumbers.readAsInt(tag.getTag("posY"));
        if (NbtCompat.getTagId(tag, "particle") == 8) c.particle = tag.getString("particle");
        if (NbtCompat.getTagId(tag, "animation") == 8) c.animation = tag.getString("animation");
        if (NbtCompat.isNumeric(tag, "particleCount")) c.particleCount = NbtNumbers.readAsInt(tag.getTag("particleCount"));
        if (NbtCompat.isNumeric(tag, "effectTier")) c.effectTier = NbtNumbers.readAsInt(tag.getTag("effectTier"));
        return c;
    }
}
