package com.github.postyizhan.betterquesting.compat.questbook;

import com.github.postyizhan.betterquesting.platform.fml.CreativeTabQuesting;
import net.minecraft.EntityPlayer;
import net.minecraft.Item;
import net.minecraft.Material;

final class QuestBookItem extends Item {
    QuestBookItem(int constructorId) {
        super(constructorId, new Material[] {Material.paper, Material.leather}, QuestBookCompat.ITEM_ID.toString());
        setUnlocalizedName(QuestBookCompat.ITEM_ID.getNamespace() + "." + QuestBookCompat.ITEM_ID.getPath());
        setCreativeTab(CreativeTabQuesting.tab());
    }

    @Override
    public boolean onItemRightClick(EntityPlayer player, float partialTicks, boolean ctrlIsDown) {
        return QuestBookCompat.onRightClick(player.onClient());
    }
}
