package com.github.postyizhan.betterquesting.api.nbt_doc;

/** Used to self-document the NBT editors with localized tooltips and variable naming. */
public interface INbtDoc {
    String getUnlocalisedTitle();

    String getUnlocalisedName(String key);

    String getUnlocalisedDesc(String key);

    INbtDoc getParent();

    INbtDoc getChild(String key);
}
