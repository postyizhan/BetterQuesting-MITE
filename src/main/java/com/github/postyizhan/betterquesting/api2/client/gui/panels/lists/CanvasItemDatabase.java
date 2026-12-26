package com.github.postyizhan.betterquesting.api2.client.gui.panels.lists;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.util.BigItemStack;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelItemSlot;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import huix.glacier.api.registry.RegistryIds;
import huix.glacier.api.registry.sync.remappers.RegistryRemapper;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import net.minecraft.CreativeTabs;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.NBTTagCompound;

/**
 * Searchable item catalog ported for MITE 1.6.4 ({@code Item.itemsList}, Glacier
 * {@link RegistryRemapper}, 3-arg {@code Item.getSubItems(itemID, ...)}, sequential matching
 * replacing upstream's unsafe {@code parallelStream()} into {@link ArrayDeque}, no OreDictionary).
 */
public class CanvasItemDatabase extends CanvasSearch<ItemStack, Item> {
    private final int btnId;

    public CanvasItemDatabase(IGuiRect rect, int buttonId) {
        super(rect);
        this.btnId = buttonId;
    }

    @Override
    protected Iterator<Item> getIterator() {
        List<Item> items = new ArrayList<>();
        if (Item.itemsList != null) {
            for (Item item : Item.itemsList) {
                if (item != null) items.add(item);
            }
        }
        return items.iterator();
    }

    @Override
    @SuppressWarnings("unchecked")
    protected void queryMatches(Item item, String query, final ArrayDeque<ItemStack> results) {
        if (item == null) return;

        var registry = RegistryRemapper.<Item>getRegistryRemapper(RegistryIds.ITEMS);
        var key = registry == null ? null : registry.getRegistry().getKey(item);
        String regName = key == null ? "mite:" + item.itemID : key.toString();

        try {
            List<ItemStack> subList = new ArrayList<>();
            item.getSubItems(item.itemID, CreativeTabs.tabAllSearch, subList);
            if (subList.isEmpty()) subList.add(new ItemStack(item));

            String unlocalized = item.getUnlocalizedName();
            if (regName.toLowerCase(Locale.ROOT).contains(query)
                || (unlocalized != null && (unlocalized.toLowerCase(Locale.ROOT).contains(query)
                    || QuestTranslation.translate(unlocalized).toLowerCase(Locale.ROOT).contains(query)))) {
                results.addAll(subList);
                return;
            }

            for (ItemStack subItem : subList) {
                if (subItem == null) continue;
                try {
                    String subUnloc = subItem.getUnlocalizedName();
                    String display = subItem.getDisplayName();
                    if ((subUnloc != null && subUnloc.toLowerCase(Locale.ROOT).contains(query))
                        || (display != null && display.toLowerCase(Locale.ROOT).contains(query))) {
                        results.add(subItem);
                    }
                } catch (Exception e) {
                    BetterQuestingMod.LOGGER.error(
                        "An error occurred while searching itemstack {} from item \"{}\" ({}). NBT: {}",
                        subItem, regName, item.getClass().getName(),
                        subItem.writeToNBT(new NBTTagCompound("")), e);
                }
            }
        } catch (Exception e) {
            BetterQuestingMod.LOGGER.error(
                "An error occurred while searching item \"{}\" ({})", regName, item.getClass().getName(), e);
        }
    }

    @Override
    public boolean addResult(ItemStack stack, int index, int cachedWidth) {
        if (stack == null || stack.getItem() == null) return false;
        int cols = Math.max(1, cachedWidth / 18);
        int x = (index % cols) * 18;
        int y = (index / cols) * 18;
        this.addBatchPanel(new PanelItemSlot(new GuiRectangle(x, y, 18, 18, 0), btnId, new BigItemStack(stack)));
        return true;
    }
}
