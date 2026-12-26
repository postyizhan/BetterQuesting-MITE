package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import huix.glacier.api.registry.RegistryIds;
import huix.glacier.api.registry.sync.remappers.RegistryRemapper;
import huix.glacier.util.Identifier;
import java.io.IOException;
import java.util.UUID;
import moddedmite.rustedironcore.api.event.Handlers;
import net.minecraft.CreativeTabs;
import net.minecraft.EntityPlayer;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.Material;
import net.minecraft.NBTTagCompound;
import net.minecraft.ServerPlayer;
import net.xiaoyu233.fml.reload.utils.IdUtil;

/** Registers the full heart after MITE has initialized its item and block tables. */
public final class MiteExtraLifeItem {
    static final Identifier ITEM_ID = new Identifier("betterquesting", "extra_life");
    private static final String SERIAL = "betterquesting:heartSerial";
    private static Heart registeredHeart;

    private MiteExtraLifeItem() {}

    public static Item registeredItem() {
        return registeredHeart;
    }

    static void register() {
        Handlers.Crafting.register(event -> {
            var registry = RegistryRemapper.<Item>getRegistryRemapper(RegistryIds.ITEMS).getRegistry();
            Item existing = registry.getValue(registry.toKeyType(ITEM_ID));
            if (existing instanceof Heart heart) {
                registeredHeart = heart;
                return;
            }
            int id = IdUtil.getNextItemID();
            // MITE adds 256 to the constructor ID before inserting it into the raw table.
            int raw = id + 256;
            if (raw >= Item.itemsList.length || Item.itemsList[raw] != null || existing != null) {
                throw new IllegalStateException("Extra life item ID is unavailable: " + raw);
            }
            var heart = new Heart(id);
            registry.register(heart.itemID, ITEM_ID, heart);
            registeredHeart = heart;
        });
    }

    private static final class Heart extends Item {
        private Heart(int id) {
            super(id, new Material[] {Material.leather}, ITEM_ID.toString());
            setUnlocalizedName("betterquesting.extra_life");
            setMaxStackSize(1);
            setCreativeTab(CreativeTabs.tabMisc);
        }

        @Override
        public boolean onItemRightClick(EntityPlayer player, float partialTicks, boolean ctrlIsDown) {
            ItemStack held = player.getHeldItemStack();
            if (held == null || held.getItem() != this || held.stackSize != 1 || held.getItemDamage() != 0) return false;
            if (player.onClient()) return true;
            if (!(player instanceof ServerPlayer server) || MiteHardcoreLives.isObserver(server)) return false;
            if (!MiteHardcoreLives.enabled()) {
                MiteHardcoreLives.send(server, "betterquesting.msg.heart_disabled");
                return true;
            }

            try {
                UUID serial = serial(held);
                var outcome = MiteHardcoreLives.useHeart(server, serial);
                if (outcome.consumeItem()) player.setHeldItemStack(null);
                switch (outcome.action()) {
                    case ADDED -> MiteHardcoreLives.send(server, "betterquesting.gui.remaining_lives", outcome.livesAfter());
                    case FULL_LIVES -> MiteHardcoreLives.send(server, "betterquesting.gui.full_lives");
                    case ALREADY_USED -> MiteHardcoreLives.send(server, "betterquesting.lives.heart_used");
                    default -> throw new IllegalStateException("Unexpected extra life outcome: " + outcome.action());
                }
            } catch (IOException | RuntimeException failure) {
                BetterQuestingMod.LOGGER.error("Could not use an extra life for {}", player.getEntityName(), failure);
                MiteHardcoreLives.send(server, "betterquesting.lives.save_failed");
            }
            return true;
        }
    }

    /** Ensures any saved copy in a chest, on the ground or in a player file has the same identity. */
    public static void beforeStackSave(ItemStack stack) {
        Heart heart = registeredHeart;
        if (heart != null && stack.itemID == heart.itemID && stack.stackSize > 0 && stack.getItemDamage() == 0) {
            NBTTagCompound tag = stack.getTagCompound();
            if (tag == null || !tag.hasKey(SERIAL)) serial(stack);
        }
    }

    private static UUID serial(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        if (tag == null) {
            tag = new NBTTagCompound();
            stack.setTagCompound(tag);
        }
        if (tag.hasKey(SERIAL)) return UUID.fromString(tag.getString(SERIAL));
        UUID serial = UUID.randomUUID();
        tag.setString(SERIAL, serial.toString());
        return serial;
    }
}
