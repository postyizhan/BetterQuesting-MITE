package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.api.questing.IQuest.RequirementType;
import com.github.postyizhan.betterquesting.api.util.UuidConverter;
import com.github.postyizhan.betterquesting.network.quest.QuestEditPayload;
import com.github.postyizhan.betterquesting.network.quest.QuestEditPayload.Action;
import com.github.postyizhan.betterquesting.network.quest.QuestEditPayload.Entry;
import com.github.postyizhan.betterquesting.network.quest.QuestLineCatalog;
import com.github.postyizhan.betterquesting.network.quest.QuestLineCatalog.Chapter;
import com.github.postyizhan.betterquesting.network.quest.QuestTreeSnapshot;
import com.github.postyizhan.betterquesting.network.quest.QuestTreeSnapshot.Node;
import com.github.postyizhan.betterquesting.network.sync.LoginChapterSnapshot;
import com.github.postyizhan.betterquesting.questing.edit.QuestMoveRequirements;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/** Detached line draft with a checkpoint for the last acknowledged payload. */
final class QuestTreeDraft {
    static final String UNTITLED = "betterquesting.gui.quest_tree.untitled";
    private final UUID lineId;
    private final State confirmed;
    private State draft;
    private State stagedState;
    private List<Step> staged = List.of();
    private QuestLineCatalog catalog;
    private Map<UUID, List<UUID>> confirmedMembership;
    private long revision;

    QuestTreeDraft(QuestTreeSnapshot tree) {
        lineId = tree.lineId();
        revision = tree.revision();
        confirmed = new State(tree.order(), tree.rankedCount(), tree.quests());
        restoreConfirmed();
    }

    long revision() {
        return revision;
    }

    boolean canSort() {
        return lineId != null;
    }

    boolean changed() {
        return draft.rankedCount != confirmed.rankedCount || !draft.order.equals(confirmed.order)
            || !draft.quests.equals(confirmed.quests);
    }

    // Mutations copy the draft before writing, so history can share the states and their immutable nodes.
    Checkpoint checkpoint() {
        return new Checkpoint(draft, stagedState, staged);
    }

    void restore(Checkpoint checkpoint) {
        draft = checkpoint.draft();
        stagedState = checkpoint.stagedState();
        staged = checkpoint.staged();
    }

    Map<UUID, Set<UUID>> requirements() {
        Map<UUID, Set<UUID>> requirements = new LinkedHashMap<>();
        for (UUID id : draft.order) requirements.put(id, node(id).parents().keySet());
        return requirements;
    }

    List<UUID> order() {
        return List.copyOf(draft.order);
    }

    String title(UUID id) {
        Node node = node(id);
        return node == null ? id.toString() : node.title();
    }

    Node node(UUID id) {
        return draft.quests.get(id);
    }

    UUID create(UUID source) {
        UUID id;
        do {
            id = UUID.randomUUID();
        } while (draft.quests.containsKey(id) || confirmed.quests.containsKey(id));
        Node node = source == null ? new Node(UNTITLED, Map.of()) : new Node(title(source), Map.of());
        Entry original = draft.creates.get(source);
        UUID template = original == null ? source : original.templateId();
        draft = new State(draft);
        draft.creates.put(id, template == null ? QuestEditPayload.newQuest(id, node.title()) : Entry.copy(id, template));
        draft.add(id, node);
        return id;
    }

    List<UUID> affectedByDelete(UUID id) {
        return draft.quests.entrySet().stream()
            .filter(entry -> !entry.getKey().equals(id) && entry.getValue().parents().containsKey(id))
            .map(Map.Entry::getKey).sorted().toList();
    }

    void delete(UUID id) {
        draft = new State(draft);
        draft.remove(Set.of(id));
    }

    DeleteImpact deleteImpact(Set<UUID> ids) {
        Set<UUID> members = Set.copyOf(draft.order);
        int insideQuests = 0;
        int insideLinks = 0;
        int outsideQuests = 0;
        int outsideLinks = 0;
        for (var quest : draft.quests.entrySet()) {
            if (ids.contains(quest.getKey())) continue;
            int links = (int) quest.getValue().parents().keySet().stream().filter(ids::contains).count();
            if (links == 0) continue;
            if (members.contains(quest.getKey())) {
                insideQuests++;
                insideLinks += links;
            } else {
                outsideQuests++;
                outsideLinks += links;
            }
        }
        return new DeleteImpact(insideQuests, insideLinks, outsideQuests, outsideLinks);
    }

    Step batchDelete(Set<UUID> ids) {
        List<UUID> ordered = draft.order.stream().filter(ids::contains).toList();
        Set<UUID> removed = Set.copyOf(ordered);
        return new Step(new QuestEditPayload(Action.DELETE, List.of(), ordered, false), state -> state.remove(removed));
    }

    enum LinkResult { ADDED, ALREADY_PRESENT, SELF, CYCLE }

    LinkResult link(UUID parent, UUID child) {
        if (parent.equals(child)) return LinkResult.SELF;
        Node target = draft.quests.get(child);
        if (target.parents().containsKey(parent)) return LinkResult.ALREADY_PRESENT;
        if (reaches(parent, Set.of(child))) return LinkResult.CYCLE;
        Map<UUID, RequirementType> next = new HashMap<>(target.parents());
        next.put(parent, RequirementType.NORMAL);
        draft = new State(draft);
        draft.quests.put(child, new Node(target.title(), next));
        return LinkResult.ADDED;
    }

    LinkResult checkBatchLink(UUID parent, Set<UUID> children) {
        if (children.contains(parent)) return LinkResult.SELF;
        if (reaches(parent, children)) return LinkResult.CYCLE;
        return LinkResult.ADDED;
    }

    private boolean reaches(UUID start, Set<UUID> targets) {
        var remaining = new ArrayDeque<UUID>();
        var visited = new HashSet<UUID>();
        remaining.push(start);
        while (!remaining.isEmpty()) {
            UUID id = remaining.pop();
            if (targets.contains(id)) return true;
            Node node = draft.quests.get(id);
            if (node != null && visited.add(id)) remaining.addAll(node.parents().keySet());
        }
        return false;
    }

    List<UUID> existingParents(Set<UUID> children) {
        return children.stream().flatMap(id -> draft.quests.get(id).parents().keySet().stream())
            .distinct().sorted(Comparator.comparing(this::title).thenComparing(Comparator.naturalOrder())).toList();
    }

    Step batchPrerequisite(UUID parent, Set<UUID> children, boolean add) {
        Map<UUID, Node> changed = new LinkedHashMap<>();
        List<Entry> entries = new ArrayList<>();
        for (UUID id : draft.order) {
            if (!children.contains(id)) continue;
            Node node = draft.quests.get(id);
            if (node.parents().containsKey(parent) == add) continue;
            Map<UUID, RequirementType> parents = new HashMap<>(node.parents());
            if (add) parents.put(parent, RequirementType.NORMAL);
            else parents.remove(parent);
            changed.put(id, new Node(node.title(), parents));
            entries.add(QuestEditPayload.prerequisites(id, parents));
        }
        return new Step(new QuestEditPayload(Action.EDIT, entries, List.of(), false),
            state -> state.quests.putAll(changed));
    }

    Move batchMove(UUID destination, Set<UUID> selected, Map<UUID, List<UUID>> membership) {
        List<UUID> ordered = draft.order.stream().filter(selected::contains).toList();
        Set<UUID> moving = Set.copyOf(ordered);
        QuestEditPayload payload = QuestEditPayload.move(lineId, destination, ordered);
        Map<UUID, List<UUID>> chapters = new HashMap<>(membership);
        applyMembership(chapters, payload);
        Map<UUID, Set<UUID>> requirements = new HashMap<>();
        draft.quests.forEach((id, node) -> requirements.put(id, node.parents().keySet()));
        Map<UUID, Set<UUID>> cuts = QuestMoveRequirements.disconnected(moving, chapters, requirements);
        Step step = new Step(payload, state -> {
            state.removeFromLine(moving);
            cuts.forEach((id, parents) -> state.quests.put(id, withoutParents(state.quests.get(id), parents)));
        });
        int cutCount = cuts.values().stream().mapToInt(Set::size).sum();
        return new Move(step, cutCount);
    }

    void stageBatch(Step step) {
        // Freeze the preceding edits before this batch, whose payload was built against that draft.
        List<Step> next = new ArrayList<>(plan());
        next.add(step);
        staged = List.copyOf(next);
        draft = new State(draft);
        step.apply().accept(draft);
        draft.creates.clear();
        stagedState = draft;
    }

    void reorder(UUID source, UUID target) {
        int index = draft.order.indexOf(target);
        draft = new State(draft);
        draft.order.remove(source);
        draft.order.add(index, source);
        draft.rankedCount = draft.order.size();
    }

    List<Step> plan() {
        State base = planBase();
        if (draft == base) return staged;
        List<Step> steps = new ArrayList<>(staged);
        State next = new State(base);
        List<UUID> additions = draft.order.stream().filter(draft.creates::containsKey).toList();
        // Keep source definitions available for copies and remove deleted prerequisites before editing lists.
        for (int i = 0; i < additions.size(); i += 64) {
            Map<UUID, Node> nodes = new LinkedHashMap<>();
            List<Entry> entries = new ArrayList<>();
            for (UUID id : additions.subList(i, Math.min(i + 64, additions.size()))) {
                nodes.put(id, new Node(draft.quests.get(id).title(), Map.of()));
                entries.add(draft.creates.get(id));
            }
            stage(steps, next, new QuestEditPayload(Action.CREATE, entries, List.of(), false, lineId),
                state -> nodes.forEach(state::add));
        }
        List<UUID> deletions = deletionsSince(base);
        for (int i = 0; i < deletions.size(); i += 256) {
            List<UUID> ids = deletions.subList(i, Math.min(i + 256, deletions.size()));
            Set<UUID> removed = Set.copyOf(ids);
            stage(steps, next, new QuestEditPayload(Action.DELETE, List.of(), ids, false), state -> state.remove(removed));
        }
        for (UUID id : draft.order) {
            Node node = draft.quests.get(id);
            if (!node.parents().equals(next.quests.get(id).parents())) {
                Entry patch = QuestEditPayload.prerequisites(id, node.parents());
                stage(steps, next, new QuestEditPayload(Action.EDIT, List.of(patch), List.of(), false),
                    state -> state.quests.put(id, node));
            }
        }
        if (canSort() && (draft.rankedCount != next.rankedCount || !draft.order.equals(next.order))) {
            List<UUID> finalOrder = order();
            stage(steps, next, new QuestEditPayload(Action.SORT, List.of(), finalOrder, false, lineId),
                state -> state.sort(finalOrder));
        }
        return steps;
    }

    private State planBase() {
        return stagedState == null ? confirmed : stagedState;
    }

    private List<UUID> deletionsSince(State base) {
        return base.order.stream().filter(id -> !draft.quests.containsKey(id)).toList();
    }

    void useCatalog(QuestLineCatalog next) {
        catalog = next;
        confirmedMembership = new LinkedHashMap<>();
        next.chapters().forEach(chapter -> confirmedMembership.put(chapter.id(), chapter.members()));
    }

    Map<UUID, List<UUID>> membership() {
        Map<UUID, List<UUID>> members = new HashMap<>(confirmedMembership);
        staged.forEach(step -> applyMembership(members, step.payload()));
        removeMembers(members, Set.copyOf(deletionsSince(planBase())));
        orderMembers(members, draft);
        return members;
    }

    Map<UUID, Integer> chapterPreview() {
        if (catalog == null || staged.stream().noneMatch(step -> step.payload().action() == Action.MOVE)) {
            return Map.of();
        }
        Map<UUID, Integer> counts = new HashMap<>();
        membership().forEach((id, members) -> counts.put(id, members.size()));
        return counts;
    }

    private static void applyMembership(Map<UUID, List<UUID>> members, QuestEditPayload payload) {
        switch (payload.action()) {
            case CREATE -> {
                if (payload.lineId() != null) {
                    var order = new ArrayList<>(members.get(payload.lineId()));
                    payload.entries().forEach(entry -> order.add(entry.questId()));
                    members.put(payload.lineId(), List.copyOf(order));
                }
            }
            case DELETE -> removeMembers(members, Set.copyOf(payload.questIds()));
            case MOVE -> {
                var moving = Set.copyOf(payload.questIds());
                members.computeIfPresent(payload.sourceLineId(), (id, order) ->
                    order.stream().filter(quest -> !moving.contains(quest)).toList());
                var order = new ArrayList<>(members.get(payload.lineId()));
                var existing = Set.copyOf(order);
                payload.questIds().stream().filter(id -> !existing.contains(id)).forEach(order::add);
                members.put(payload.lineId(), List.copyOf(order));
            }
            default -> { } // Sorting reorders the source chapter without changing membership.
        }
    }

    private static void removeMembers(Map<UUID, List<UUID>> members, Set<UUID> removed) {
        if (!removed.isEmpty()) members.replaceAll((id, order) -> Collections.disjoint(removed, order)
            ? order : order.stream().filter(quest -> !removed.contains(quest)).toList());
    }

    private void orderMembers(Map<UUID, List<UUID>> members, State state) {
        members.computeIfPresent(lineId, (id, order) -> {
            // The tree omits dangling chapter entries. Keep them in the membership used for moves.
            var next = new ArrayList<UUID>(Math.max(state.order.size(), order.size()));
            var visible = state.order.iterator();
            for (UUID quest : order) {
                if (!state.quests.containsKey(quest)) next.add(quest);
                else if (visible.hasNext()) next.add(visible.next());
            }
            visible.forEachRemaining(next::add);
            return List.copyOf(next);
        });
    }

    void acknowledge(Step step, long newRevision) {
        step.apply().accept(confirmed);
        if (catalog != null) {
            applyMembership(confirmedMembership, step.payload());
            if (step.payload().action() == Action.CREATE || step.payload().action() == Action.SORT) {
                orderMembers(confirmedMembership, confirmed);
            }
        }
        revision = newRevision;
    }

    QuestLineCatalog confirmedCatalog() {
        if (catalog == null) return null;
        var sizes = confirmedMembership.values().stream().mapToInt(List::size).summaryStatistics();
        if (sizes.getMax() > LoginChapterSnapshot.MAX_NODES_PER_CHAPTER
            || sizes.getSum() > LoginChapterSnapshot.MAX_TOTAL_NODES) return null;
        return new QuestLineCatalog(revision, catalog.chapters().stream().map(chapter ->
            new Chapter(chapter.id(), chapter.name(), confirmedMembership.get(chapter.id()), chapter.iconId())).toList());
    }

    QuestTreeSnapshot confirmed() {
        return new QuestTreeSnapshot(revision, lineId, confirmed.order, confirmed.rankedCount, confirmed.quests);
    }

    void restoreConfirmed() {
        draft = new State(confirmed);
        stagedState = null;
        staged = List.of();
    }

    private static void stage(List<Step> steps, State state, QuestEditPayload payload, Consumer<State> apply) {
        apply.accept(state);
        steps.add(new Step(payload, apply));
    }

    record Step(QuestEditPayload payload, Consumer<State> apply) {}

    record DeleteImpact(int insideQuests, int insideLinks, int outsideQuests, int outsideLinks) {}

    record Move(Step step, int cutCount) {}

    record Checkpoint(State draft, State stagedState, List<Step> staged) {}

    private final class State {
        private final List<UUID> order;
        private final Map<UUID, Node> quests;
        private final Map<UUID, Entry> creates = new HashMap<>();
        private int rankedCount;

        State(Collection<UUID> order, int rankedCount, Map<UUID, Node> quests) {
            this.order = new ArrayList<>(order);
            this.rankedCount = rankedCount;
            this.quests = new HashMap<>(quests);
        }

        State(State state) {
            this(state.order, state.rankedCount, state.quests);
            creates.putAll(state.creates);
        }

        void add(UUID id, Node node) {
            quests.put(id, node);
            Comparator<UUID> comparator = lineId == null ? Comparator.naturalOrder()
                : Comparator.comparing(UuidConverter::encodeUuid);
            int index = Collections.binarySearch(order.subList(rankedCount, order.size()), id, comparator);
            order.add(rankedCount - index - 1, id);
        }

        void remove(Set<UUID> ids) {
            removeFromLine(ids);
            ids.forEach(quests::remove);
            ids.forEach(creates::remove);
            quests.replaceAll((id, node) -> Collections.disjoint(node.parents().keySet(), ids)
                ? node : withoutParents(node, ids));
        }

        void removeFromLine(Set<UUID> ids) {
            rankedCount -= (int) order.subList(0, rankedCount).stream().filter(ids::contains).count();
            order.removeIf(ids::contains);
        }

        void sort(List<UUID> ids) {
            order.clear();
            order.addAll(ids);
            rankedCount = order.size();
        }
    }

    private static Node withoutParents(Node node, Set<UUID> ids) {
        Map<UUID, RequirementType> parents = new HashMap<>(node.parents());
        ids.forEach(parents::remove);
        return new Node(node.title(), parents);
    }
}
