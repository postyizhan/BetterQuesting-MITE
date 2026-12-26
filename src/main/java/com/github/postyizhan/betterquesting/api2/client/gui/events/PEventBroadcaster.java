package com.github.postyizhan.betterquesting.api2.client.gui.events;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map.Entry;
import java.util.function.Consumer;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import net.minecraft.GuiScreen;

/**
 * Broadcasts panel events within the currently open GUI. Screen transitions call
 * {@link #onGuiOpen(GuiScreen)} via {@code GuiScreenTransitionMixin} (replacing Forge's
 * {@code GuiOpenEvent}).
 */
public class PEventBroadcaster {
    public static final PEventBroadcaster INSTANCE = new PEventBroadcaster();

    private final HashMap<Class<? extends PanelEvent>, PEventEntry<? extends PanelEvent>> entryList = new HashMap<>();
    private final IdentityHashMap<IPEventListener, Consumer<PanelEvent>> listenerAdapters = new IdentityHashMap<>();

    public void register(@Nonnull IPEventListener l, @Nonnull Class<? extends PanelEvent> type) {
        Consumer<PanelEvent> adapter = listenerAdapters.computeIfAbsent(l, listener -> listener::onPanelEvent);
        register(adapter, type);
    }

    public void register(@Nonnull Consumer<PanelEvent> consumer, @Nonnull Class<? extends PanelEvent> type) {
        PEventEntry<?> pe = entryList.computeIfAbsent(type, PEventEntry::new);
        pe.registerListener(consumer);
    }

    public void register(@Nonnull Consumer<PanelEvent> consumer, @Nonnull Iterable<Class<? extends PanelEvent>> types) {
        types.forEach(c -> {
            PEventEntry<?> pe = entryList.computeIfAbsent(c, PEventEntry::new);
            pe.registerListener(consumer);
        });
    }

    public void unregister(IPEventListener l) {
        if (l == null) return;
        Consumer<PanelEvent> adapter = listenerAdapters.remove(l);
        if (adapter != null) {
            unregister(adapter);
        }
    }

    public void unregister(@Nonnull Consumer<PanelEvent> consumer) {
        entryList.values().forEach(value -> value.unregisterListener(consumer));
    }

    public boolean postEvent(@Nonnull PanelEvent event) {
        for (Entry<Class<? extends PanelEvent>, PEventEntry<? extends PanelEvent>> e
            : new ArrayList<>(entryList.entrySet())) {
            if (!e.getKey().isAssignableFrom(event.getClass())) continue;
            e.getValue().fire(event);
        }
        return event.canCancel() && event.isCancelled();
    }

    /**
     * Clears event listeners whenever a GUI opens or closes (matching upstream
     * {@code PEventBroadcaster.onGuiOpened}).
     */
    public void onGuiOpen(@Nullable GuiScreen newScreen) {
        entryList.clear();
        listenerAdapters.clear();
    }
}
