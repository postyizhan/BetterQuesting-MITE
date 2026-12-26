package com.github.postyizhan.betterquesting.platform.fml;

import huix.glacier.util.Identifier;
import net.minecraft.EntityPlayer;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.Material;

/**
 * Starter guide book item ported from upstream {@code betterquesting.items.ItemGuideBook}.
 * Registration lives in {@link MiteStandardItems} to avoid triggering {@code Item.<clinit>}
 * during mod entrypoint initialization.
 */
public final class ItemGuideBook extends Item {
    static final Identifier ITEM_ID = new Identifier("betterquesting", "guide_book");

    ItemGuideBook(int id) {
        super(id, new Material[] {Material.paper, Material.leather}, "book_written");
        setUnlocalizedName("betterquesting.guide");
        setMaxStackSize(1);
        setCreativeTab(CreativeTabQuesting.tab());
    }

    public static Item registeredItem() {
        return MiteStandardItems.registeredGuideBook();
    }

    @Override
    public boolean hasEffect(ItemStack stack) {
        return true;
    }

    @Override
    public boolean onItemRightClick(EntityPlayer player, float partialTicks, boolean ctrlIsDown) {
        if (player.onClient()) {
            MiteStandardItems.openGuideBook();
        }
        return true;
    }
}
