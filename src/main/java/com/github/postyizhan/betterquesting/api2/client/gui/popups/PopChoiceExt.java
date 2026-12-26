package com.github.postyizhan.betterquesting.api2.client.gui.popups;

import com.github.postyizhan.betterquesting.api2.client.gui.SceneController;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButton;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.IGuiTexture;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

public class PopChoiceExt extends PopChoice {
    private final List<ChoiceData> choices = new ArrayList<>();

    public PopChoiceExt(@Nonnull String message, @Nullable IGuiTexture icon) {
        super(message, icon, ignored -> { });
    }

    public PopChoiceExt addOption(String option, Consumer<PanelButton> callback, boolean closesPanel,
        String... tooltips) {
        List<String> tooltipList = (tooltips != null && tooltips.length != 0) ? Arrays.asList(tooltips) : null;
        this.choices.add(new ChoiceData(option, callback, closesPanel, tooltipList));
        return this;
    }

    @Override
    protected int getChoicesCount() {
        return choices.size();
    }

    @Override
    protected String getOptionString(int index) {
        return choices.get(index).option;
    }

    @Override
    protected List<String> getButtonTooltip(int index) {
        return choices.get(index).tooltips;
    }

    @Override
    protected void setButtonAction(PanelButton btn, int index) {
        ChoiceData data = choices.get(index);
        btn.setClickAction(b -> {
            if (data.closesPanel && SceneController.getActiveScene() != null) {
                SceneController.getActiveScene().closePopup();
            }
            if (data.callback != null) data.callback.accept(b);
        });
    }

    private record ChoiceData(String option, Consumer<PanelButton> callback, boolean closesPanel,
        List<String> tooltips) {
    }
}
