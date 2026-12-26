package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.core.BetterQuestingConstants;
import huix.glacier.api.extension.creativetab.GlacierCreativeTabs;
import net.minecraft.CreativeTabs;
import net.minecraft.Item;

/**
 * Custom creative tab matching upstream {@code betterquesting.client.CreativeTabQuesting}.
 *
 * <p>Initializes lazily via {@link #tab()} so headless JVM unit tests (which run without RIC's
 * {@code CreativeTabsMixin} expanding {@code creativeTabArray} from 12 to 1024) gracefully fall
 * back to {@link CreativeTabs#tabMisc} instead of throwing {@code ArrayIndexOutOfBoundsException}.</p>
 */
public final class CreativeTabQuesting extends GlacierCreativeTabs {
    private static CreativeTabs instance;

    private CreativeTabQuesting() {
        super(BetterQuestingConstants.RESOURCE_DOMAIN);
    }

    public static synchronized CreativeTabs tab() {
        if (instance == null) {
            if (CreativeTabs.creativeTabArray.length > 12) {
                instance = new CreativeTabQuesting();
            } else {
                instance = CreativeTabs.tabMisc;
            }
        }
        return instance;
    }

    @Override
    public Item getTabIconItem() {
        Item heart = MiteExtraLifeItem.registeredItem();
        return heart != null ? heart : Item.book;
    }

    @Override
    public int getTabIconItemIndex() {
        return getTabIconItem().itemID;
    }
}
