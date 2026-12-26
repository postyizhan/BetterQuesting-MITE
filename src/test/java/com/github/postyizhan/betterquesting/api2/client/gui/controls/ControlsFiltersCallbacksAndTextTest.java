package com.github.postyizhan.betterquesting.api2.client.gui.controls;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.postyizhan.betterquesting.api.storage.BQ_Settings;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.callbacks.CallbackMulti;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.callbacks.CallbackNBTPrimitive;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.callbacks.CallbackNBTTagString;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.filters.FieldFilterNumber;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.filters.FieldFilterString;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.io.FloatSimpleIO;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.io.ValueFuncIO;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.FormattingTag;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.ResourceNameTextProcessor;
import com.github.postyizhan.betterquesting.client.util.GuiTextToggles;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagInt;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagString;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class ControlsFiltersCallbacksAndTextTest {
    @AfterEach
    void tearDown() {
        BQ_Settings.forceMonochromeText = false;
        BQ_Settings.curTheme = "betterquesting:light";
    }

    @Test
    void fieldFiltersValidateAndFilterInput() {
        assertTrue(FieldFilterNumber.INT.isValid("123"));
        assertTrue(FieldFilterNumber.INT.isValid("-42"));
        assertFalse(FieldFilterNumber.INT.isValid("12a"));
        assertEquals("123", FieldFilterNumber.INT.filterText("1a2b3"));
        assertEquals(42, FieldFilterNumber.INT.parseValue("42"));
        assertEquals(0, FieldFilterNumber.INT.parseValue("bad"));

        assertTrue(FieldFilterNumber.DOUBLE.isValid("3.14"));
        assertEquals(3.14D, FieldFilterNumber.DOUBLE.parseValue("3.14"));

        assertTrue(FieldFilterString.INSTANCE.isValid("anything!"));
        assertEquals("anything!", FieldFilterString.INSTANCE.filterText("anything!"));

        FieldFilterString digitsOnly = new FieldFilterString("[^0-9]");
        assertEquals("123", digitsOnly.filterText("a1b2c3"));
        assertTrue(digitsOnly.isValid("123"));
        assertFalse(digitsOnly.isValid("x"));
    }

    @Test
    void valueIoAndFloatSimpleIoClampAndRead() {
        ValueFuncIO<String> func = new ValueFuncIO<>(() -> "hello");
        assertEquals("hello", func.readValue());
        func.writeValue("ignored");
        assertEquals("hello", func.readValueRaw());

        FloatSimpleIO io = new FloatSimpleIO(0.5F, 0F, 1F);
        io.writeValue(2.5F);
        assertEquals(1F, io.readValue());
        io.writeValue(-1F);
        assertEquals(0F, io.readValueRaw());
    }

    @Test
    void nbtCallbacksUpdateCompoundsAndListsViaNbtCompat() {
        NBTTagCompound compound = new NBTTagCompound("");
        new CallbackNBTPrimitive<>(compound, "count", Integer.class).setValue(7);
        new CallbackNBTTagString(compound, "label").setValue("ok");
        assertEquals(7, compound.getInteger("count"));
        assertEquals("ok", compound.getString("label"));

        NBTTagList intList = new NBTTagList("");
        intList.appendTag(new NBTTagInt("", 1));
        intList.appendTag(new NBTTagInt("", 2));
        new CallbackNBTPrimitive<>(intList, 1, Integer.class).setValue(99);
        assertEquals(2, intList.tagCount());
        assertEquals(1, ((NBTTagInt) intList.tagAt(0)).data);
        assertEquals(99, ((NBTTagInt) intList.tagAt(1)).data);

        NBTTagList strList = new NBTTagList("");
        strList.appendTag(new NBTTagString("", "a"));
        strList.appendTag(new NBTTagString("", "b"));
        new CallbackNBTTagString(strList, 0).setValue("updated");
        assertEquals("updated", ((NBTTagString) strList.tagAt(0)).data);
        assertEquals("b", ((NBTTagString) strList.tagAt(1)).data);

        NbtCompat.setTagAt(strList, 5, new NBTTagString("", "ignored"));
        assertEquals(2, strList.tagCount());

        NbtCompat.setTagAt(intList, 0, new NBTTagString("", "wrong-type"));
        assertEquals(3, intList.tagAt(0).getId());
        assertEquals(1, ((NBTTagInt) intList.tagAt(0)).data);

        List<Integer> log = new ArrayList<>();
        new CallbackMulti<Integer>(log::add, v -> log.add(v * 2)).setValue(3);
        assertEquals(List.of(3, 6), log);
    }

    @Test
    void textTogglesFormattingTagAndResourceProcessorWorkHeadlessly() {
        String styled = "[warn]§cAlert§r §lBold[/warn]";
        BQ_Settings.forceMonochromeText = false;
        assertEquals(styled, GuiTextToggles.applyMonochromeIfEnabled(styled));
        assertEquals("§1", FormattingTag.URL.getColourFormattingString());

        BQ_Settings.forceMonochromeText = true;
        assertEquals("Alert§r §lBold", GuiTextToggles.applyMonochromeIfEnabled(styled));
        assertEquals("", FormattingTag.URL.getColourFormattingString());
        assertEquals("", FormattingTag.QUESTLINK.getColourFormattingString());

        assertEquals("Use water now", ResourceNameTextProcessor.process("Use [fluid]water[/fluid] now"));

        ResourceKey key = new ResourceKey("betterquesting", "test_batch2_interaction");
        PanelTextBox.registerTextInteraction(key, new PanelTextBox.TextInteraction() {
            @Override
            public boolean onClick(String target) {
                return "payload".equals(target);
            }

            @Override
            public List<String> getTooltip(String target) {
                return List.of("tip:" + target);
            }
        });
        String interactive = PanelTextBox.createInteractiveText(key, "payload", "Click");
        String linkPart = interactive.substring("[url link=".length(), interactive.indexOf(']'));
        var invocation = PanelTextBox.getTextInteraction(URI.create(linkPart));
        assertEquals("payload", invocation.target);
        assertTrue(invocation.textInteraction.onClick(invocation.target));
        assertEquals(List.of("tip:payload"), invocation.textInteraction.getTooltip(invocation.target));
    }
}
