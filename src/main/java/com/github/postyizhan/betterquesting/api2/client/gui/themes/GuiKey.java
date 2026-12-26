package com.github.postyizhan.betterquesting.api2.client.gui.themes;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import java.util.Objects;

/** Type-safe logical identifier for theme-overridable GUI screens. */
public class GuiKey<T> {
    private final ResourceKey id;

    public GuiKey(ResourceKey id) {
        this.id = Objects.requireNonNull(id, "id");
    }

    public ResourceKey getID() {
        return this.id;
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof GuiKey<?> other && other.id.equals(id);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }

    @Override
    public String toString() {
        return "GuiKey[" + id + "]";
    }
}
