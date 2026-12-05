package com.github.postyizhan.betterquesting.client.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Immutable ordered composition of canvas commands.
 *
 * <p>This value only selects commands for publication to a renderer. It does not render, resolve
 * resources, or consult any live client state. Rectangle commands use positive-area intersection;
 * text commands use their anchor point because text metrics require a renderer. All rectangle
 * checks are half-open on the right and bottom edges.</p>
 */
public final class CanvasCommandComposition {
    /** Aggregate command bound shared with the underlying canvas model. */
    public static final int MAX_COMMANDS = CanvasModel.MAX_COMMANDS;

    private static final CanvasCommandComposition EMPTY = new CanvasCommandComposition(List.of());

    private final List<CanvasCommand> commands;
    private final CanvasModel model;

    public CanvasCommandComposition(CanvasModel model) {
        this(requireModelCommands(model));
    }

    private CanvasCommandComposition(List<? extends CanvasCommand> commands) {
        this.commands = List.copyOf(commands);
        this.model = CanvasModel.of(this.commands);
    }

    private static List<CanvasCommand> requireModelCommands(CanvasModel model) {
        return Objects.requireNonNull(model, "model").commands();
    }

    /** Returns an empty immutable composition. */
    public static CanvasCommandComposition empty() {
        return EMPTY;
    }

    /** Creates a composition from one immutable model without retaining mutable caller state. */
    public static CanvasCommandComposition of(CanvasModel model) {
        Objects.requireNonNull(model, "model");
        return model.commands().isEmpty() ? EMPTY : new CanvasCommandComposition(model.commands());
    }

    public static CanvasCommandComposition from(CanvasModel model) {
        return of(model);
    }

    public static CanvasCommandComposition from(PanelLayoutSnapshot layout) {
        return composeLayout(layout);
    }

    /** Flattens models in their supplied order. */
    public static CanvasCommandComposition of(List<?> models) {
        return compose(models);
    }

    /** Flattens models in their supplied order. */
    public static CanvasCommandComposition compose(CanvasModel... models) {
        Objects.requireNonNull(models, "models");
        List<CanvasModel> ordered = new ArrayList<>(models.length);
        for (CanvasModel model : models) {
            ordered.add(Objects.requireNonNull(model, "model"));
        }
        return compose(ordered);
    }

    /** Flattens models in their supplied order. */
    public static CanvasCommandComposition compose(List<?> models) {
        Objects.requireNonNull(models, "models");
        if (models.isEmpty()) {
            return EMPTY;
        }
        Object first = Objects.requireNonNull(models.get(0), "model");
        if (first instanceof CanvasCommand) {
            return fromCommands(models);
        }
        if (!(first instanceof CanvasModel)) {
            throw new IllegalArgumentException("composition values must be canvas models or commands");
        }
        List<CanvasCommand> flattened = new ArrayList<>();
        for (Object value : models) {
            value = Objects.requireNonNull(value, "model");
            if (!(value instanceof CanvasModel)) {
                throw new IllegalArgumentException("composition values must all be canvas models");
            }
            CanvasModel model = (CanvasModel) value;
            int nextSize = flattened.size() + model.commands().size();
            if (nextSize < flattened.size() || nextSize > MAX_COMMANDS) {
                throw new IllegalArgumentException("too many composed canvas commands: " + nextSize);
            }
            flattened.addAll(model.commands());
        }
        return flattened.isEmpty() ? EMPTY : new CanvasCommandComposition(flattened);
    }

    /** Creates a composition directly from an ordered command list. */
    public static CanvasCommandComposition ofCommands(List<? extends CanvasCommand> commands) {
        Objects.requireNonNull(commands, "commands");
        return commands.isEmpty() ? EMPTY : fromCommands(commands);
    }

    private static CanvasCommandComposition fromCommands(List<?> values) {
        if (values.size() > MAX_COMMANDS) {
            throw new IllegalArgumentException("too many composed canvas commands: " + values.size());
        }
        List<CanvasCommand> commands = new ArrayList<>(values.size());
        for (Object value : values) {
            value = Objects.requireNonNull(value, "command");
            if (!(value instanceof CanvasCommand)) {
                throw new IllegalArgumentException("composition values must all be canvas commands");
            }
            CanvasCommand command = (CanvasCommand) value;
            commands.add(command);
        }
        return commands.isEmpty() ? EMPTY : new CanvasCommandComposition(commands);
    }

    /** Flattens the panel canvas followed by each direct child canvas in paint order. */
    public static CanvasCommandComposition composeLayout(PanelLayoutSnapshot layout) {
        Objects.requireNonNull(layout, "layout");
        List<CanvasModel> models = new ArrayList<>(layout.children().size() + 1);
        models.add(layout.canvas());
        for (PanelLayoutSnapshot.Node child : layout.children()) {
            models.add(child.canvas());
        }
        return compose(models);
    }

    public static CanvasCommandComposition compose(PanelLayoutSnapshot layout) {
        return composeLayout(layout);
    }

    /** Returns this composition's detached, insertion-ordered command list. */
    public List<CanvasCommand> commands() {
        return commands;
    }

    /** Returns the immutable {@link CanvasModel} represented by this composition. */
    public CanvasModel model() {
        return model;
    }

    public CanvasModel toModel() {
        return model;
    }

    /** Alias for callers that use canvas terminology for the result model. */
    public CanvasModel canvas() {
        return model;
    }

    public int size() {
        return commands.size();
    }

    public boolean isEmpty() {
        return commands.isEmpty();
    }

    /** Returns a new composition with {@code model}'s commands appended in order. */
    public CanvasCommandComposition append(CanvasModel model) {
        Objects.requireNonNull(model, "model");
        if (model.commands().isEmpty()) {
            return this;
        }
        int nextSize = commands.size() + model.commands().size();
        if (nextSize < commands.size() || nextSize > MAX_COMMANDS) {
            throw new IllegalArgumentException("too many composed canvas commands: " + nextSize);
        }
        List<CanvasCommand> appended = new ArrayList<>(nextSize);
        appended.addAll(commands);
        appended.addAll(model.commands());
        return new CanvasCommandComposition(appended);
    }

    public CanvasCommandComposition add(CanvasModel model) {
        return append(model);
    }

    public CanvasCommandComposition plus(CanvasModel model) {
        return append(model);
    }

    public CanvasCommandComposition compose(CanvasModel model) {
        return append(model);
    }

    /** Keeps only commands whose geometry intersects a positive-area clip rectangle. */
    public CanvasCommandComposition clippedTo(CanvasRect clip) {
        validateClip(clip);
        return filter(clip, null);
    }

    public CanvasCommandComposition clip(CanvasRect clip) {
        return clippedTo(clip);
    }

    public CanvasCommandComposition filter(CanvasRect clip) {
        return clippedTo(clip);
    }

    public CanvasCommandComposition filteredTo(CanvasRect clip) {
        return clippedTo(clip);
    }

    /** Returns the immutable ordered list after applying {@code clip}. */
    public List<CanvasCommand> visibleCommands(CanvasRect clip) {
        return clippedTo(clip).commands();
    }

    public List<CanvasCommand> visible(CanvasRect clip) {
        return visibleCommands(clip);
    }

    /**
     * Keeps commands whose content geometry reaches a screen-space clip after the supplied
     * finite transform. Invalid transform arithmetic excludes the command rather than escaping.
     */
    public CanvasCommandComposition clippedTo(CanvasRect clip, CanvasScrollTransform transform) {
        validateClip(clip);
        Objects.requireNonNull(transform, "transform");
        return filter(clip, transform);
    }

    public CanvasCommandComposition clip(CanvasScrollTransform transform, CanvasRect clip) {
        return clippedTo(clip, transform);
    }

    public CanvasCommandComposition clippedTo(CanvasScrollTransform transform, CanvasRect clip) {
        return clippedTo(clip, transform);
    }

    /** Static convenience for filtering one model. */
    public static CanvasCommandComposition filter(CanvasModel model, CanvasRect clip) {
        return of(model).clippedTo(clip);
    }

    public static CanvasCommandComposition filter(
        List<? extends CanvasCommand> commands, CanvasRect clip
    ) {
        return ofCommands(commands).clippedTo(clip);
    }

    public static CanvasCommandComposition clip(CanvasModel model, CanvasRect clip) {
        return filter(model, clip);
    }

    /** Static convenience for filtering one model after a content-to-screen transform. */
    public static CanvasCommandComposition filter(
        CanvasModel model, CanvasScrollTransform transform, CanvasRect clip
    ) {
        return of(model).clippedTo(clip, transform);
    }

    public static List<CanvasCommand> visibleCommands(CanvasModel model, CanvasRect clip) {
        return filter(model, clip).commands();
    }

    public static CanvasCommandComposition composeAndClip(CanvasRect clip, CanvasModel... models) {
        return compose(models).clippedTo(clip);
    }

    public static CanvasCommandComposition compose(CanvasModel model, CanvasRect clip) {
        return of(model).clippedTo(clip);
    }

    public static CanvasCommandComposition compose(CanvasRect clip, CanvasModel... models) {
        return composeAndClip(clip, models);
    }

    /** Composes a layout while applying each panel's own content-to-screen transform. */
    public static CanvasCommandComposition composeAndClip(
        PanelLayoutSnapshot layout, CanvasRect clip
    ) {
        Objects.requireNonNull(layout, "layout");
        validateClip(clip);
        CanvasCommandComposition result = of(layout.canvas()).clippedTo(clip, layout.transform());
        for (PanelLayoutSnapshot.Node child : layout.children()) {
            result = result.append(of(child.canvas()).clippedTo(clip, child.transform()).model());
        }
        return result;
    }

    public static CanvasCommandComposition compose(
        PanelLayoutSnapshot layout, CanvasRect clip
    ) {
        return composeAndClip(layout, clip);
    }

    public static CanvasCommandComposition clip(
        PanelLayoutSnapshot layout, CanvasRect clip
    ) {
        return composeAndClip(layout, clip);
    }

    public static CanvasCommandComposition composeAndClip(
        CanvasRect clip, CanvasScrollTransform transform, CanvasModel... models
    ) {
        return compose(models).clippedTo(clip, transform);
    }

    private CanvasCommandComposition filter(CanvasRect clip, CanvasScrollTransform transform) {
        if (commands.isEmpty()) {
            return EMPTY;
        }
        List<CanvasCommand> visible = new ArrayList<>(commands.size());
        for (CanvasCommand command : commands) {
            if (isVisible(command, clip, transform)) {
                visible.add(command);
            }
        }
        if (visible.isEmpty()) {
            return EMPTY;
        }
        if (visible.size() == commands.size()) {
            return this;
        }
        return new CanvasCommandComposition(visible);
    }

    private static boolean isVisible(
        CanvasCommand command, CanvasRect clip, CanvasScrollTransform transform
    ) {
        if (command == null) {
            return false;
        }
        try {
            if (command instanceof CanvasRectCommand rectangleCommand) {
                return rectangleVisible(rectangleCommand.rectangle(), clip, transform);
            }
            if (command instanceof CanvasNineSliceCommand image) {
                return rectangleVisible(image.rectangle(), clip, transform);
            }
            if (command instanceof CanvasTextCommand textCommand) {
                return transform == null
                    ? contains(clip, textCommand.x(), textCommand.y())
                    : transformedPointContained(textCommand.x(), textCommand.y(), clip, transform);
            }
        } catch (RuntimeException invalidGeometry) {
            // A malformed/nonfinite geometry must never make composition escape into a renderer.
            return false;
        }
        return false;
    }

    private static boolean rectangleVisible(
        CanvasRect rectangle, CanvasRect clip, CanvasScrollTransform transform
    ) {
        return transform == null
            ? overlaps(rectangle, clip)
            : transformedRectangleOverlaps(rectangle, clip, transform);
    }

    private static boolean transformedRectangleOverlaps(
        CanvasRect rectangle, CanvasRect clip, CanvasScrollTransform transform
    ) {
        double left = transform.contentToScreen(rectangle.x(), rectangle.y()).x();
        double top = transform.contentToScreen(rectangle.x(), rectangle.y()).y();
        double right = transform.contentToScreen(
            (double) rectangle.x() + rectangle.width(),
            (double) rectangle.y() + rectangle.height()).x();
        double bottom = transform.contentToScreen(
            (double) rectangle.x() + rectangle.width(),
            (double) rectangle.y() + rectangle.height()).y();
        if (!finiteGeometry(left, top, right, bottom) || right <= left || bottom <= top) {
            return false;
        }
        return right > clip.x() && (double) clip.x() + clip.width() > left
            && bottom > clip.y() && (double) clip.y() + clip.height() > top;
    }

    private static boolean transformedPointContained(
        int x, int y, CanvasRect clip, CanvasScrollTransform transform
    ) {
        CanvasPoint point = transform.contentToScreen(x, y);
        if (!finiteGeometry(point.x(), point.y())) {
            return false;
        }
        return contains(clip, point.x(), point.y());
    }

    private static boolean finiteGeometry(double... values) {
        for (double value : values) {
            if (!Double.isFinite(value) || Math.abs(value) > CanvasScrollTransform.MAX_COORDINATE) {
                return false;
            }
        }
        return true;
    }

    private static boolean contains(CanvasRect rectangle, double x, double y) {
        return finiteGeometry(x, y)
            && x >= rectangle.x() && x < (double) rectangle.x() + rectangle.width()
            && y >= rectangle.y() && y < (double) rectangle.y() + rectangle.height();
    }

    private static boolean overlaps(CanvasRect left, CanvasRect right) {
        if (left == null || right == null || left.width() <= 0 || left.height() <= 0
            || right.width() <= 0 || right.height() <= 0) {
            return false;
        }
        long leftRight = (long) left.x() + left.width();
        long rightRight = (long) right.x() + right.width();
        long leftBottom = (long) left.y() + left.height();
        long rightBottom = (long) right.y() + right.height();
        return leftRight > right.x() && rightRight > left.x()
            && leftBottom > right.y() && rightBottom > left.y();
    }

    private static void validateClip(CanvasRect clip) {
        Objects.requireNonNull(clip, "clip");
        if (clip.width() <= 0 || clip.height() <= 0) {
            throw new IllegalArgumentException("clip dimensions must be positive");
        }
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof CanvasCommandComposition that)) {
            return false;
        }
        return commands.equals(that.commands);
    }

    @Override
    public int hashCode() {
        return commands.hashCode();
    }

    @Override
    public String toString() {
        return "CanvasCommandComposition[commands=" + commands + "]";
    }
}
