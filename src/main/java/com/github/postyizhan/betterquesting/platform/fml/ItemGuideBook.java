package com.github.postyizhan.betterquesting.platform.fml;

import huix.glacier.api.registry.RegistryIds;
import huix.glacier.api.registry.sync.remappers.RegistryRemapper;
import huix.glacier.util.Identifier;
import moddedmite.rustedironcore.api.event.Handlers;
import net.minecraft.EntityPlayer;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.Material;
import net.xiaoyu233.fml.reload.utils.IdUtil;

/**
 * Starter guide book item ported from upstream {@code betterquesting.items.ItemGuideBook}.
 */
public final class ItemGuideBook extends Item {
    static final Identifier ITEM_ID = new Identifier("betterquesting", "guide_book");
    private static ItemGuideBook registeredBook;
    private static Runnable openGuideAction;

    private ItemGuideBook(int id) {
        super(id, new Material[] {Material.paper, Material.leather}, "book_written");
        setUnlocalizedName("betterquesting.guide");
        setMaxStackSize(1);
        setCreativeTab(CreativeTabQuesting.tab());
    }

    public static Item registeredItem() {
        return registeredBook;
    }

    public static void registerClient(Runnable openGuide) {
        openGuideAction = openGuide;
    }

    static void register() {
        Handlers.Crafting.register(event -> {
            var registry = RegistryRemapper.<Item>getRegistryRemapper(RegistryIds.ITEMS).getRegistry();
            Item existing = registry.getValue(registry.toKeyType(ITEM_ID));
            if (existing instanceof ItemGuideBook book) {
                registeredBook = book;
                return;
            }
            int id = IdUtil.getNextItemID();
            int raw = id + 256;
            if (raw >= Item.itemsList.length || Item.itemsList[raw] != null || existing != null) {
                throw new IllegalStateException("Guide book item ID is unavailable: " + raw);
            }
            var book = new ItemGuideBook(id);
            registry.register(book.itemID, ITEM_ID, book);
            registeredBook = book;
        });
    }

    @Override
    public boolean hasEffect(ItemStack stack) {
        return true;
    }

    @Override
    public boolean onItemRightClick(EntityPlayer player, float partialTicks, boolean ctrlIsDown) {
        if (player.onClient() && openGuideAction != null) {
            openGuideAction.run();
        }
        return true;
    }
}
