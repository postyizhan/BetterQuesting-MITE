package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import huix.glacier.api.registry.RegistryIds;
import huix.glacier.api.registry.sync.remappers.RegistryRemapper;
import huix.glacier.util.Identifier;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import moddedmite.rustedironcore.api.event.Handlers;
import moddedmite.rustedironcore.api.event.events.CraftingRecipeRegisterEvent;
import net.minecraft.CreativeTabs;
import net.minecraft.EntityPlayer;
import net.minecraft.Icon;
import net.minecraft.IconRegister;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.Material;
import net.minecraft.NBTTagCompound;
import net.minecraft.ServerPlayer;
import net.xiaoyu233.fml.reload.utils.IdUtil;

/**
 * Registers the Extra Life heart item with all three upstream subtypes ({@code 0 = full},
 * {@code 1 = half}, {@code 2 = quarter}) and their six conversion recipes
 * (upstream {@code BetterQuesting.java:129-151}).
 */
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
            Heart heart;
            if (existing instanceof Heart found) {
                heart = found;
            } else {
                int id = IdUtil.getNextItemID();
                // MITE adds 256 to the constructor ID before inserting it into the raw table.
                int raw = id + 256;
                if (raw >= Item.itemsList.length || Item.itemsList[raw] != null || existing != null) {
                    throw new IllegalStateException("Extra life item ID is unavailable: " + raw);
                }
                heart = new Heart(id);
                registry.register(heart.itemID, ITEM_ID, heart);
            }
            registeredHeart = heart;
            registerConversionRecipes(event, heart);
        });
    }

    private static void registerConversionRecipes(CraftingRecipeRegisterEvent event, Item heart) {
        ItemStack full = new ItemStack(heart, 1, 0);
        ItemStack half = new ItemStack(heart, 1, 1);
        ItemStack quarter = new ItemStack(heart, 1, 2);
        // Upstream BetterQuesting.java:129-151
        event.registerShapelessRecipe(full.copy(), false, quarter.copy(), quarter.copy(), quarter.copy(), quarter.copy());
        event.registerShapelessRecipe(full.copy(), false, quarter.copy(), quarter.copy(), half.copy());
        event.registerShapelessRecipe(full.copy(), false, half.copy(), half.copy());
        event.registerShapelessRecipe(new ItemStack(heart, 2, 1), false, full.copy());
        event.registerShapelessRecipe(half.copy(), false, quarter.copy(), quarter.copy());
        event.registerShapelessRecipe(new ItemStack(heart, 2, 2), false, half.copy());
    }

    private static final class Heart extends Item {
        private Icon iconFull;
        private Icon iconHalf;
        private Icon iconQuarter;

        private Heart(int id) {
            super(id, "betterquesting:heart_full", 3);
            setMaterial(Material.leather);
            setUnlocalizedName("betterquesting.extra_life");
            setMaxStackSize(1);
            setCraftingDifficultyAsComponent(25.0F);
            setLowestCraftingDifficultyToProduce(25.0F);
            setCreativeTab(CreativeTabQuesting.tab());
        }

        @Override
        public void registerIcons(IconRegister icons) {
            iconFull = icons.registerIcon("betterquesting:heart_full");
            iconHalf = icons.registerIcon("betterquesting:heart_half");
            iconQuarter = icons.registerIcon("betterquesting:heart_quarter");
            itemIcon = iconFull;
        }

        @Override
        public Icon getIconFromSubtype(int subtype) {
            return switch (Math.floorMod(subtype, 3)) {
                case 1 -> iconHalf != null ? iconHalf : itemIcon;
                case 2 -> iconQuarter != null ? iconQuarter : itemIcon;
                default -> iconFull != null ? iconFull : itemIcon;
            };
        }

        @Override
        public String getUnlocalizedName(ItemStack stack) {
            int sub = stack == null ? 0 : Math.floorMod(stack.getItemSubtype(), 3);
            return switch (sub) {
                case 1 -> super.getUnlocalizedName() + ".half";
                case 2 -> super.getUnlocalizedName() + ".quarter";
                default -> super.getUnlocalizedName() + ".full";
            };
        }

        @Override
        public boolean hasEffect(ItemStack stack) {
            return stack != null && stack.getItemSubtype() == 0;
        }

        @Override
        @SuppressWarnings("unchecked")
        public void getSubItems(int itemID, CreativeTabs tab, List list) {
            list.add(new ItemStack(itemID, 1, 0));
            list.add(new ItemStack(itemID, 1, 1));
            list.add(new ItemStack(itemID, 1, 2));
        }

        @Override
        public boolean onItemRightClick(EntityPlayer player, float partialTicks, boolean ctrlIsDown) {
            ItemStack held = player.getHeldItemStack();
            if (held == null || held.getItem() != this || held.stackSize != 1 || held.getItemSubtype() != 0) {
                return false;
            }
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
        if (heart != null && stack.itemID == heart.itemID && stack.stackSize > 0 && stack.getItemSubtype() == 0) {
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
        return readOrAssignSerial(tag);
    }

    static UUID readOrAssignSerial(NBTTagCompound tag) {
        if (NbtCompat.getTagId(tag, SERIAL) == 8) {
            try {
                return UUID.fromString(tag.getString(SERIAL));
            } catch (IllegalArgumentException ignored) {
                // Malformed serial string; fall through and replace with a fresh UUID.
            }
        }
        UUID serial = UUID.randomUUID();
        tag.setString(SERIAL, serial.toString());
        return serial;
    }
}
