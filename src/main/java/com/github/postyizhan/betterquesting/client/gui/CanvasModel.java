package com.github.postyizhan.betterquesting.client.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class CanvasModel {
    public static final int MAX_COMMANDS = 256;

    private static final CanvasModel EMPTY = new CanvasModel(List.of());
    private final List<CanvasCommand> commands;

    private CanvasModel(List<CanvasCommand> commands) {
        this.commands = List.copyOf(commands);
    }

    public static CanvasModel empty() {
        return EMPTY;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static CanvasModel of(List<? extends CanvasCommand> commands) {
        Objects.requireNonNull(commands, "commands");
        if (commands.size() > MAX_COMMANDS) {
            throw new IllegalArgumentException("too many canvas commands: " + commands.size());
        }
        List<CanvasCommand> detached = new ArrayList<>(commands.size());
        for (CanvasCommand command : commands) {
            detached.add(Objects.requireNonNull(command, "command"));
        }
        return detached.isEmpty() ? EMPTY : new CanvasModel(detached);
    }

    /** Composes immutable models in their supplied order. */
    public static CanvasModel compose(CanvasModel... models) {
        return CanvasCommandComposition.compose(models).model();
    }

    /** Composes immutable models in their supplied order. */
    public static CanvasModel compose(List<? extends CanvasModel> models) {
        return CanvasCommandComposition.compose(models).model();
    }

    public static CanvasModel composeAndClip(CanvasRect clip, CanvasModel... models) {
        return CanvasCommandComposition.composeAndClip(clip, models).model();
    }

    public List<CanvasCommand> commands() {
        return commands;
    }

    /** Returns a new model containing only commands visible in a positive-area clip. */
    public CanvasModel clippedTo(CanvasRect clip) {
        return CanvasCommandComposition.of(this).clippedTo(clip).model();
    }

    public CanvasModel clip(CanvasRect clip) {
        return clippedTo(clip);
    }

    public CanvasModel filter(CanvasRect clip) {
        return clippedTo(clip);
    }

    /** Returns a new model filtered after applying a content-to-screen transform. */
    public CanvasModel clippedTo(CanvasRect clip, CanvasScrollTransform transform) {
        return CanvasCommandComposition.of(this).clippedTo(clip, transform).model();
    }

    public CanvasModel clippedTo(CanvasScrollTransform transform, CanvasRect clip) {
        return clippedTo(clip, transform);
    }

    public Builder toBuilder() {
        return new Builder(commands);
    }

    public static final class Builder {
        private final List<CanvasCommand> commands;

        public Builder() {
            this.commands = new ArrayList<>();
        }

        private Builder(List<? extends CanvasCommand> commands) {
            this.commands = new ArrayList<>(commands);
        }

        public Builder add(CanvasCommand command) {
            Objects.requireNonNull(command, "command");
            if (commands.size() == MAX_COMMANDS) {
                throw new IllegalArgumentException("too many canvas commands: " + (MAX_COMMANDS + 1));
            }
            commands.add(command);
            return this;
        }

        public Builder addRectangle(CanvasRect rectangle, int color) {
            return add(new CanvasRectCommand(rectangle, color));
        }

        public Builder addText(int x, int y, String text, int color) {
            return add(new CanvasTextCommand(x, y, text, color));
        }

        public CanvasModel build() {
            return CanvasModel.of(commands);
        }
    }
}
