package com.github.postyizhan.betterquesting.api2.client.gui.context;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import javax.annotation.Nullable;

/** Tracks and publishes the quest target currently hovered in the quest UI. */
public class QuestHoverRegistry {
    private static final CopyOnWriteArrayList<IQuestHoverListener> listeners = new CopyOnWriteArrayList<>();
    private static volatile Object currentTarget;
    private static boolean frameActive;
    private static boolean frameHasTarget;

    private QuestHoverRegistry() {
    }

    public static void register(IQuestHoverListener listener) {
        listeners.addIfAbsent(Objects.requireNonNull(listener, "listener"));
    }

    public static boolean unregister(IQuestHoverListener listener) {
        return listeners.remove(Objects.requireNonNull(listener, "listener"));
    }

    public static void beginFrame() {
        frameActive = true;
        frameHasTarget = false;
    }

    public static void endFrame() {
        if (frameActive && !frameHasTarget) clearCurrentTarget();
        frameActive = false;
    }

    public static void offerCurrentTarget(Object target) {
        Objects.requireNonNull(target, "target");
        if (frameActive) {
            if (frameHasTarget) return;
            frameHasTarget = true;
        }

        Object previousTarget = currentTarget;
        if (target == previousTarget) return;
        if (target.equals(previousTarget)) {
            currentTarget = target;
            return;
        }

        currentTarget = target;
        notifyListeners(target);
    }

    public static void setCurrentTarget(Object target) {
        offerCurrentTarget(target);
    }

    public static void clearCurrentTarget(Object target) {
        Objects.requireNonNull(target, "target");
        Object previousTarget = currentTarget;
        if (target != previousTarget) return;
        currentTarget = null;
        notifyListeners(null);
    }

    public static void clearCurrentTarget() {
        if (currentTarget == null) return;
        currentTarget = null;
        notifyListeners(null);
    }

    private static void notifyListeners(@Nullable Object target) {
        for (IQuestHoverListener listener : listeners) {
            try {
                listener.onQuestHoverChanged(target);
            } catch (Throwable throwable) {
                BetterQuestingMod.LOGGER.error("Quest hover listener failed", throwable);
            }
        }
    }
}
