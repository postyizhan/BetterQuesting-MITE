package com.github.postyizhan.betterquesting.client.gui;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Owns pointer state for a screen's buttons and one row of mutually exclusive tabs. */
public final class BqControls {
    private final List<BqButton> controls;
    private BqButton hovered;
    private BqButton held;

    /** Takes fresh controls in their drawing order. IDs are unique within the screen. */
    public BqControls(List<? extends BqButton> controls) {
        this.controls = List.copyOf(controls);
        Set<String> ids = new HashSet<>();
        for (BqButton control : this.controls) {
            if (!ids.add(control.id())) {
                throw new IllegalArgumentException("duplicate control ID: " + control.id());
            }
        }
    }

    public List<BqButton> inPaintOrder() {
        return controls;
    }

    /** Returns the frontmost enabled control ID at this scaled GUI point. */
    public Optional<String> hitTest(int x, int y) {
        return Optional.ofNullable(find(x, y)).map(BqButton::id);
    }

    public void move(int x, int y) {
        updateHover(find(x, y));
    }

    /** Captures a primary-button press, returning whether it hit an enabled control. */
    public boolean press(int x, int y) {
        held = find(x, y);
        updateHover(held);
        return held != null;
    }

    /** Releases the capture and returns an action only if the original control is still hit. */
    public Optional<String> release(int x, int y) {
        BqButton hit = find(x, y);
        BqButton action = hit == held ? held : null;
        held = null;
        updateHover(hit);
        if (action instanceof BqTab) {
            for (BqButton control : controls) {
                if (control instanceof BqTab tab) {
                    tab.setSelected(tab == action);
                }
            }
        }
        return Optional.ofNullable(action).map(BqButton::id);
    }

    public void resetPointer() {
        held = null;
        updateHover(null);
    }

    private BqButton find(int x, int y) {
        for (int index = controls.size() - 1; index >= 0; index--) {
            BqButton control = controls.get(index);
            if (control.enabled() && control.bounds().contains(x, y)) {
                return control;
            }
        }
        return null;
    }

    private void updateHover(BqButton next) {
        if (hovered != null && hovered != next) {
            hovered.updatePointer(false, false);
        }
        hovered = next;
        if (hovered != null) {
            hovered.updatePointer(true, hovered == held);
        }
    }
}
