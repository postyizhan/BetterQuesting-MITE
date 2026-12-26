package com.github.postyizhan.betterquesting.api2.client.gui.panels.lists;

import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButtonStorage;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.platform.fml.mixin.EntityListAccessor;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import net.minecraft.EntityList;
import net.minecraft.EntityListEntry;

/**
 * Searchable entity registry list ported for MITE 1.6.4 using {@link EntityListAccessor}.
 */
public class CanvasEntityDatabase extends CanvasSearch<String, String> {
    private final int btnId;

    public CanvasEntityDatabase(IGuiRect rect, int buttonId) {
        super(rect);
        this.btnId = buttonId;
    }

    @Override
    protected Iterator<String> getIterator() {
        List<String> list = new ArrayList<>();
        try {
            list.addAll(EntityListAccessor.bq$getStringToClassMapping().keySet());
        } catch (AssertionError ignored) {
            // Mixin accessor stub is untransformed inside headless unit tests.
            if (EntityList.entries != null) {
                for (Object raw : EntityList.entries) {
                    if (raw instanceof EntityListEntry entry && entry.name != null) {
                        list.add(entry.name);
                    }
                }
            }
        }
        Collections.sort(list);
        return list.iterator();
    }

    @Override
    protected void queryMatches(String ee, String query, final ArrayDeque<String> results) {
        if (ee == null || ee.isEmpty()) return;
        if (ee.toLowerCase(Locale.ROOT).contains(query)) {
            results.add(ee);
        }
    }

    @Override
    protected boolean addResult(String ee, int index, int cachedWidth) {
        if (ee == null) return false;
        this.addBatchPanel(new PanelButtonStorage<>(
            new GuiRectangle(0, index * 16, cachedWidth, 16, 0), btnId, ee, ee));
        return true;
    }
}
