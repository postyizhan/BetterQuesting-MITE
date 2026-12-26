package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.network.loot.LootClaimFrame;
import com.github.postyizhan.betterquesting.network.loot.LootClaimTransportPackets;
import com.github.postyizhan.betterquesting.standard.loot.LootChestRules;
import com.github.postyizhan.betterquesting.standard.loot.LootGroup;
import com.github.postyizhan.betterquesting.standard.loot.LootRegistry;
import com.github.postyizhan.betterquesting.standard.loot.MiteVanillaLootTables;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import com.github.postyizhan.betterquesting.storage.QuestSettings;
import huix.glacier.api.registry.RegistryIds;
import huix.glacier.api.registry.sync.remappers.RegistryRemapper;
import huix.glacier.util.Identifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import moddedmite.rustedironcore.api.event.Handlers;
import moddedmite.rustedironcore.network.Network;
import net.minecraft.ChatMessageComponent;
import net.minecraft.CreativeTabs;
import net.minecraft.EntityPlayer;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.Material;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import net.minecraft.ServerPlayer;
import net.minecraft.Slot;
import net.xiaoyu233.fml.reload.utils.IdUtil;

/**
 * Right-click Loot Chest item ported from upstream {@code bq_standard.items.ItemLootChest}
 * (lines 32-257), replacing the non-upstream block chest.
 */
public final class ItemLootChest extends Item {
    static final Identifier ITEM_ID = new Identifier("bq_standard", "loot_chest");
    private static final int NUM_SUBTYPES = 105;
    private static ItemLootChest registeredChest;

    private ItemLootChest(int id) {
        super(id, "bq_standard:loot_chest", NUM_SUBTYPES);
        setMaterial(Material.wood);
        setUnlocalizedName("bq_standard.loot_chest");
        setMaxStackSize(1);
        setCreativeTab(CreativeTabQuesting.tab());
    }

    public static Item registeredItem() {
        return registeredChest;
    }

    static void register() {
        Handlers.Crafting.register(event -> {
            var registry = RegistryRemapper.<Item>getRegistryRemapper(RegistryIds.ITEMS).getRegistry();
            Item existing = registry.getValue(registry.toKeyType(ITEM_ID));
            if (existing instanceof ItemLootChest chest) {
                registeredChest = chest;
                return;
            }
            int id = IdUtil.getNextItemID();
            int raw = id + 256;
            if (raw >= Item.itemsList.length || Item.itemsList[raw] != null || existing != null) {
                throw new IllegalStateException("Loot chest item ID is unavailable: " + raw);
            }
            var chest = new ItemLootChest(id);
            registry.register(chest.itemID, ITEM_ID, chest);
            registeredChest = chest;
        });
    }

    @Override
    public boolean hasEffect(ItemStack stack) {
        return stack != null && stack.getItemSubtype() == 102;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void getSubItems(int itemID, CreativeTabs tab, List list) {
        int[] rarities = { 0, 25, 50, 75, 100, 101 };
        for (int meta : rarities) {
            ItemStack stack = new ItemStack(itemID, 1, meta);
            NBTTagCompound tag = new NBTTagCompound();
            tag.setBoolean("hideLootInfo", true);
            stack.setTagCompound(tag);
            list.add(stack);
        }

        // 102: editor chest (no hideLootInfo tag, has glint)
        list.add(new ItemStack(itemID, 1, 102));

        // 103: vanilla loot table chest
        ItemStack tableChest = new ItemStack(itemID, 1, 103);
        NBTTagCompound tableTag = new NBTTagCompound();
        tableTag.setBoolean("hideLootInfo", true);
        tableTag.setString("loottable", "dungeonChest");
        tableChest.setTagCompound(tableTag);
        list.add(tableChest);

        // 104: fixed item set chest
        ItemStack fixedChest = new ItemStack(itemID, 1, 104);
        NBTTagCompound fixedTag = new NBTTagCompound();
        fixedTag.setBoolean("hideLootInfo", true);
        fixedTag.setString("fixedLootName", "Item Set");
        NBTTagList fixedList = new NBTTagList();
        ItemTypeSpec sample = new ItemTypeSpec();
        sample.itemId = "minecraft:stone";
        sample.meta = 0;
        sample.amount = 1;
        fixedList.appendTag(sample.writeToNBT(new NBTTagCompound()));
        fixedTag.setTag("fixedLootList", fixedList);
        fixedChest.setTagCompound(fixedTag);
        list.add(fixedChest);
    }

    @Override
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, EntityPlayer player, List info, boolean extendedInfo, Slot slot) {
        super.addInformation(stack, player, info, extendedInfo, slot);
        if (stack == null) return;
        NBTTagCompound tag = stack.getTagCompound();
        boolean hideTooltip = tag == null || NbtCompat.getTagId(tag, "hideLootInfo") != 1
            || !tag.getBoolean("hideLootInfo");
        if (hideTooltip && !Boolean.TRUE.equals(QuestSettings.INSTANCE.getProperty(NativeProps.EDIT_MODE))) {
            return;
        }
        int meta = stack.getItemSubtype();
        if (meta == 104) {
            String name = tag != null && NbtCompat.getTagId(tag, "fixedLootName") == 8
                ? tag.getString("fixedLootName") : "Item Set";
            int size = tag != null ? NbtCompat.getListOrEmpty(tag, "fixedLootList").tagCount() : 0;
            info.add(QuestTranslation.translate("bq_standard.tooltip.fixed_loot", name));
            info.add(QuestTranslation.translate("bq_standard.tooltip.fixed_loot_size", size));
        } else if (meta == 103) {
            String table = tag != null && NbtCompat.getTagId(tag, "loottable") == 8
                ? tag.getString("loottable") : "dungeonChest";
            info.add(QuestTranslation.translate("bq_standard.tooltip.loot_table", table));
        } else if (meta >= 102) {
            info.add(QuestTranslation.translate("betterquesting.btn.edit"));
        } else if (meta == 101) {
            info.add(QuestTranslation.translate("bq_standard.tooltip.loot_chest", "???"));
        } else {
            info.add(QuestTranslation.translate("bq_standard.tooltip.loot_chest",
                Math.max(0, Math.min(100, meta)) + "%"));
        }
    }

    @Override
    public boolean onItemRightClick(EntityPlayer player, float partialTicks, boolean ctrlIsDown) {
        ItemStack held = player.getHeldItemStack();
        if (held == null || held.getItem() != this) return false;
        if (player.onClient()) return true;
        if (!(player instanceof ServerPlayer serverPlayer)) return false;

        int meta = held.getItemSubtype();
        boolean creative = player.capabilities != null && player.capabilities.isCreativeMode;
        var database = CommonBootstrap.writableQuestDatabase(serverPlayer.mcServer);
        var identities = ServerIdentityContext.current(serverPlayer.mcServer).orElse(null);
        var identity = identities == null ? null
            : new MitePlayerIdentityAdapter(identities).resolve(serverPlayer).identity().orElse(null);
        boolean canEdit = QuestEditServerWiring.isEditor(serverPlayer, database, identity == null ? null : identity.id());

        Random rng = serverPlayer.worldObj != null ? serverPlayer.worldObj.rand : itemRand;
        LootChestRules.UsePlan plan = LootChestRules.plan(meta, creative, canEdit, rng.nextFloat());
        NBTTagCompound tag = held.getTagCompound();

        switch (plan.mode()) {
            case FIXED_LIST -> {
                String title = tag != null && NbtCompat.getTagId(tag, "fixedLootName") == 8
                    ? tag.getString("fixedLootName") : "Item Set";
                List<ItemTypeSpec> specs = readFixedList(tag);
                grantAndNotify(serverPlayer, title, specs);
            }
            case LOOT_TABLE -> {
                String table = tag != null && NbtCompat.getTagId(tag, "loottable") == 8
                    ? tag.getString("loottable") : "dungeonChest";
                int rolls = LootChestRules.tableRolls(rng.nextInt(7));
                List<ItemTypeSpec> specs = MiteVanillaLootTables.roll(table, rolls, rng);
                grantAndNotify(serverPlayer, "Loot", specs);
            }
            case EDITOR -> {
                if (plan.openEditor()) {
                    serverPlayer.sendChatToPlayer(ChatMessageComponent.createFromText(
                        "[BetterQuesting] Loot group editor GUI is planned for Milestone 5."));
                }
                return true;
            }
            case RANDOM -> {
                LootRegistry registry = CommonBootstrap.questLootGroups(serverPlayer.mcServer);
                LootGroup group = registry == null ? null : registry.getWeightedGroup(plan.rarity(), rng.nextFloat());
                if (group == null) {
                    grantAndNotify(serverPlayer, "No Loot Setup", List.of());
                } else {
                    List<ItemTypeSpec> specs = group.getRandomReward(rng.nextFloat());
                    String title = group.name == null || group.name.isBlank() ? "Loot" : group.name;
                    grantAndNotify(serverPlayer, title, specs);
                }
            }
        }

        if (plan.consumeItem()) {
            held.stackSize--;
            if (held.stackSize <= 0) {
                player.setHeldItemStack(null);
            }
        }
        if (serverPlayer.inventoryContainer != null) {
            serverPlayer.inventoryContainer.detectAndSendChanges();
        }
        return true;
    }

    private static List<ItemTypeSpec> readFixedList(NBTTagCompound tag) {
        if (tag == null) return List.of();
        NBTTagList list = NbtCompat.getListOrEmpty(tag, "fixedLootList");
        int count = list.tagCount();
        List<ItemTypeSpec> specs = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            NBTTagCompound entry = NbtCompat.getCompoundAt(list, i);
            if (entry == null) continue;
            ItemTypeSpec spec = new ItemTypeSpec();
            spec.readFromNBT(entry);
            if (spec.itemId != null && !spec.itemId.isBlank() && spec.amount > 0) {
                specs.add(spec);
            }
        }
        return specs;
    }

    private static void grantAndNotify(ServerPlayer player, String title, List<ItemTypeSpec> specs) {
        for (ItemTypeSpec spec : specs) {
            Item item = MiteItemLookup.findTaskItem(spec.itemId);
            if (item == null) {
                BetterQuestingMod.LOGGER.warn("Loot chest could not resolve item ID '{}'", spec.itemId);
                continue;
            }
            int remaining = Math.max(1, spec.amount);
            int subtype = (spec.meta < 0 || spec.meta == ItemTypeSpec.WILDCARD_META) ? 0 : spec.meta;
            int maxStack = Math.max(1, item.getItemStackLimit(subtype, 0));
            while (remaining > 0) {
                int batch = Math.min(remaining, maxStack);
                ItemStack stack = new ItemStack(item, batch, subtype);
                if (spec.tags != null && !spec.tags.hasNoTags()) {
                    stack.setTagCompound((NBTTagCompound) spec.tags.copy());
                }
                player.inventory.addItemStackToInventoryOrDropIt(stack);
                remaining -= batch;
            }
        }

        List<ItemTypeSpec> displaySpecs = specs.size() > LootClaimFrame.MAX_REWARDS
            ? specs.subList(0, LootClaimFrame.MAX_REWARDS) : specs;
        String safeTitle = title == null ? "Loot"
            : (title.length() > LootClaimFrame.MAX_TITLE_CHARS
                ? title.substring(0, LootClaimFrame.MAX_TITLE_CHARS) : title);
        try {
            Network.sendToClient(player, LootClaimTransportPackets.s2c(LootClaimFrame.of(safeTitle, displaySpecs)));
        } catch (RuntimeException failure) {
            BetterQuestingMod.LOGGER.warn("Could not send loot_claim display packet to {}",
                player.getEntityName(), failure);
        }
    }
}
