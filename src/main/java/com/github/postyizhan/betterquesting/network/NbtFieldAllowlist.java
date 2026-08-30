package com.github.postyizhan.betterquesting.network;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.NBTBase;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;

/**
 * A server-authored, closed NBT schema for a mutation payload.
 *
 * <p>The wire codec deliberately remains generic and opaque. This class is the semantic seam a
 * real C2S handler can install when it starts accepting NBT: every compound member must be declared
 * by this allowlist, declared types must match, required members must be present, and optional
 * members may be made mutually exclusive. No schema can be supplied by the payload itself.</p>
 *
 * <p>The result owns a detached tree and never exposes that tree directly. Callers receive a fresh
 * copy on every {@link AdmissionResult#root()} call, so a handler cannot mutate the value retained
 * by the admission result or publish a partially validated tree.</p>
 */
public final class NbtFieldAllowlist {
    private static final Set<String> CLIENT_AUTHORITATIVE_NAMES = Set.of(
        "uuid",
        "playeruuid",
        "identity",
        "identityuuid",
        "playerid",
        "username",
        "playername",
        "permission",
        "permissions",
        "permissionresult",
        "authorization",
        "authorized",
        "op",
        "isop",
        "admin",
        "isadmin",
        "role",
        "roles",
        "canedit",
        "canuseredit",
        "editmode",
        "owner",
        "owneruuid",
        "ownerid"
    );

    private final Map<String, Rule> fields;
    private final List<Set<String>> conflictGroups;
    private final List<SemanticValidator> semanticValidators;

    private NbtFieldAllowlist(
        Map<String, Rule> fields,
        List<Set<String>> conflictGroups,
        List<SemanticValidator> semanticValidators
    ) {
        this.fields = Collections.unmodifiableMap(new LinkedHashMap<String, Rule>(fields));
        List<Set<String>> groups = new ArrayList<Set<String>>();
        for (Set<String> group : conflictGroups) {
            groups.add(Collections.unmodifiableSet(new HashSet<String>(group)));
        }
        this.conflictGroups = Collections.unmodifiableList(groups);
        this.semanticValidators = Collections.unmodifiableList(
            new ArrayList<SemanticValidator>(semanticValidators));
    }

    public static Builder builder() {
        return new Builder();
    }

    /**
     * Applies the bounded wire decoder and then this immutable server-authored schema.
     *
     * <p>All malformed, trailing, duplicate, over-sized, and over-deep input is rejected before
     * schema validation. A validator exception is also a rejection, never a successful admission.</p>
     */
    public static AdmissionResult admit(
        byte[] encoded,
        NbtLimits limits,
        NbtFieldAllowlist allowlist
    ) {
        if (encoded == null || limits == null || allowlist == null) {
            return AdmissionResult.rejected(RejectionReason.MALFORMED_OR_BOUNDED, "");
        }
        if ((long) encoded.length > limits.maxSerializedBytes()) {
            return AdmissionResult.rejected(RejectionReason.OVERSIZED, "");
        }

        Optional<NBTTagCompound> decoded = BoundedNbtWireCodec.decode(encoded, limits);
        if (decoded.isEmpty()) {
            return AdmissionResult.rejected(RejectionReason.MALFORMED_OR_BOUNDED, "");
        }

        NBTTagCompound detached;
        try {
            detached = (NBTTagCompound) decoded.orElseThrow().copy();
        } catch (RuntimeException failure) {
            return AdmissionResult.rejected(RejectionReason.MALFORMED_OR_BOUNDED, "");
        }

        Validation validation = allowlist.validateCompound(detached, "");
        if (!validation.accepted) {
            return AdmissionResult.rejected(validation.reason, validation.fieldPath);
        }
        for (SemanticValidator validator : allowlist.semanticValidators) {
            boolean accepted;
            try {
                // Give each callback its own detached copy. A callback is server code, but it must
                // not be able to mutate the tree retained for the eventual handler.
                accepted = validator.test((NBTTagCompound) detached.copy());
            } catch (RuntimeException failure) {
                return AdmissionResult.rejected(
                    RejectionReason.SEMANTIC_REJECTED, validation.fieldPath);
            }
            if (!accepted) {
                return AdmissionResult.rejected(
                    RejectionReason.SEMANTIC_REJECTED, validation.fieldPath);
            }
        }
        return AdmissionResult.accepted(encoded, detached);
    }

    public enum TagType {
        BYTE(1),
        SHORT(2),
        INT(3),
        LONG(4),
        FLOAT(5),
        DOUBLE(6),
        BYTE_ARRAY(7),
        STRING(8),
        LIST(9),
        COMPOUND(10),
        INT_ARRAY(11);

        private final int id;

        TagType(int id) {
            this.id = id;
        }
    }

    /** A server-side semantic check over a detached copy of the candidate root. */
    @FunctionalInterface
    public interface SemanticValidator extends Predicate<NBTTagCompound> {
        @Override
        boolean test(NBTTagCompound root);
    }

    public enum RejectionReason {
        NONE,
        MALFORMED_OR_BOUNDED,
        OVERSIZED,
        UNKNOWN_FIELD,
        WRONG_TAG_TYPE,
        MISSING_REQUIRED_FIELD,
        DUPLICATE_FIELD,
        CONFLICTING_FIELDS,
        CLIENT_AUTHORITATIVE_FIELD,
        SEMANTIC_REJECTED
    }

    /** Immutable outcome of admission; rejected outcomes contain no tree or payload. */
    public static final class AdmissionResult {
        private final boolean accepted;
        private final RejectionReason rejectionReason;
        private final String fieldPath;
        private final byte[] payload;
        private final NBTTagCompound root;

        private AdmissionResult(
            boolean accepted,
            RejectionReason rejectionReason,
            String fieldPath,
            byte[] payload,
            NBTTagCompound root
        ) {
            this.accepted = accepted;
            this.rejectionReason = Objects.requireNonNull(rejectionReason, "rejectionReason");
            this.fieldPath = Objects.requireNonNull(fieldPath, "fieldPath");
            this.payload = payload == null ? new byte[0] : payload.clone();
            this.root = root;
        }

        private static AdmissionResult accepted(byte[] payload, NBTTagCompound root) {
            return new AdmissionResult(true, RejectionReason.NONE, "", payload, root);
        }

        private static AdmissionResult rejected(RejectionReason reason, String fieldPath) {
            return new AdmissionResult(false, reason, fieldPath, null, null);
        }

        public boolean accepted() {
            return accepted;
        }

        public boolean isAccepted() {
            return accepted;
        }

        public RejectionReason rejectionReason() {
            return rejectionReason;
        }

        public String fieldPath() {
            return fieldPath;
        }

        /** Returns a new detached tree, or empty for every rejected result. */
        public Optional<NBTTagCompound> root() {
            if (!accepted) {
                return Optional.empty();
            }
            return Optional.of((NBTTagCompound) root.copy());
        }

        /** Returns a defensive copy of the exact bounded bytes that were admitted. */
        public byte[] payload() {
            return payload.clone();
        }
    }

    /** Builder used by server code to declare a closed allowlist before registering a handler. */
    public static final class Builder {
        private final Map<String, Rule> fields = new LinkedHashMap<String, Rule>();
        private final List<Set<String>> conflictGroups = new ArrayList<Set<String>>();
        private final List<SemanticValidator> semanticValidators = new ArrayList<SemanticValidator>();

        public Builder required(String name, TagType type) {
            return field(name, type, true, null);
        }

        public Builder optional(String name, TagType type) {
            return field(name, type, false, null);
        }

        public Builder requiredCompound(String name, NbtFieldAllowlist nested) {
            return field(name, TagType.COMPOUND, true, requireNested(nested));
        }

        public Builder optionalCompound(String name, NbtFieldAllowlist nested) {
            return field(name, TagType.COMPOUND, false, requireNested(nested));
        }

        public Builder requiredList(String name, TagType elementType) {
            if (elementType == TagType.COMPOUND) {
                throw new IllegalArgumentException(
                    "compound list elements require an explicit element schema");
            }
            return list(name, true, elementType, null);
        }

        public Builder optionalList(String name, TagType elementType) {
            if (elementType == TagType.COMPOUND) {
                throw new IllegalArgumentException(
                    "compound list elements require an explicit element schema");
            }
            return list(name, false, elementType, null);
        }

        public Builder requiredCompoundList(String name, NbtFieldAllowlist elementSchema) {
            return list(name, true, TagType.COMPOUND, requireNested(elementSchema));
        }

        public Builder optionalCompoundList(String name, NbtFieldAllowlist elementSchema) {
            return list(name, false, TagType.COMPOUND, requireNested(elementSchema));
        }

        /** Makes all listed fields mutually exclusive. */
        public Builder conflicts(String... names) {
            Objects.requireNonNull(names, "names");
            if (names.length < 2) {
                throw new IllegalArgumentException("a conflict group needs at least two fields");
            }
            Set<String> group = new HashSet<String>();
            for (String name : names) {
                validateName(name);
                if (!group.add(name)) {
                    throw new IllegalArgumentException("duplicate field in conflict group: " + name);
                }
            }
            conflictGroups.add(group);
            return this;
        }

        public Builder semantic(SemanticValidator validator) {
            semanticValidators.add(Objects.requireNonNull(validator, "validator"));
            return this;
        }

        public NbtFieldAllowlist build() {
            for (Set<String> group : conflictGroups) {
                for (String name : group) {
                    if (!fields.containsKey(name)) {
                        throw new IllegalStateException(
                            "conflict field is not allowlisted: " + name);
                    }
                }
            }
            return new NbtFieldAllowlist(fields, conflictGroups, semanticValidators);
        }

        private Builder field(
            String name,
            TagType type,
            boolean required,
            NbtFieldAllowlist nested
        ) {
            validateName(name);
            Objects.requireNonNull(type, "type");
            if ((type == TagType.COMPOUND || type == TagType.LIST) && nested == null) {
                throw new IllegalArgumentException(
                    "compound/list fields require an explicit nested schema");
            }
            if (fields.put(name, new Rule(type, required, nested, null)) != null) {
                throw new IllegalArgumentException("duplicate allowlisted field: " + name);
            }
            return this;
        }

        private Builder list(
            String name,
            boolean required,
            TagType elementType,
            NbtFieldAllowlist nested
        ) {
            validateName(name);
            Objects.requireNonNull(elementType, "elementType");
            if (nested != null && elementType != TagType.COMPOUND) {
                throw new IllegalArgumentException("nested list schema requires compound elements");
            }
            if (fields.put(name, new Rule(TagType.LIST, required, null, new ListSpec(elementType, nested)))
                != null) {
                throw new IllegalArgumentException("duplicate allowlisted field: " + name);
            }
            return this;
        }

        private static NbtFieldAllowlist requireNested(NbtFieldAllowlist nested) {
            return Objects.requireNonNull(nested, "nested");
        }

        private static void validateName(String name) {
            Objects.requireNonNull(name, "name");
            if (name.isEmpty() || name.length() > 64) {
                throw new IllegalArgumentException("invalid NBT field name");
            }
            for (int index = 0; index < name.length(); index++) {
                if (Character.isISOControl(name.charAt(index))) {
                    throw new IllegalArgumentException("NBT field name contains control data");
                }
            }
        }
    }

    private Validation validateCompound(NBTTagCompound compound, String prefix) {
        Set<String> present = new HashSet<String>();
        try {
            for (Object value : compound.getTags()) {
                if (!(value instanceof NBTBase)) {
                    return Validation.rejected(RejectionReason.MALFORMED_OR_BOUNDED, prefix);
                }
                NBTBase child = (NBTBase) value;
                String name = child.getName();
                if (name == null) {
                    return Validation.rejected(RejectionReason.MALFORMED_OR_BOUNDED, prefix);
                }
                String path = path(prefix, name);
                if (!present.add(name)) {
                    return Validation.rejected(RejectionReason.DUPLICATE_FIELD, path);
                }
                if (isClientAuthoritativeName(name)) {
                    return Validation.rejected(RejectionReason.CLIENT_AUTHORITATIVE_FIELD, path);
                }
                Rule rule = fields.get(name);
                if (rule == null) {
                    return Validation.rejected(RejectionReason.UNKNOWN_FIELD, path);
                }
                if ((child.getId() & 0xff) != rule.type.id) {
                    return Validation.rejected(RejectionReason.WRONG_TAG_TYPE, path);
                }
                Validation nested = validateNested(rule, child, path);
                if (!nested.accepted) {
                    return nested;
                }
            }
        } catch (RuntimeException failure) {
            return Validation.rejected(RejectionReason.MALFORMED_OR_BOUNDED, prefix);
        }

        for (Map.Entry<String, Rule> entry : fields.entrySet()) {
            if (entry.getValue().required && !present.contains(entry.getKey())) {
                return Validation.rejected(
                    RejectionReason.MISSING_REQUIRED_FIELD, path(prefix, entry.getKey()));
            }
        }
        for (Set<String> group : conflictGroups) {
            String found = null;
            int count = 0;
            for (String name : group) {
                if (present.contains(name)) {
                    found = name;
                    count++;
                }
            }
            if (count > 1) {
                return Validation.rejected(
                    RejectionReason.CONFLICTING_FIELDS, path(prefix, found));
            }
        }
        return Validation.accepted();
    }

    private static Validation validateNested(Rule rule, NBTBase child, String path) {
        if (rule.nested != null) {
            return rule.nested.validateCompound((NBTTagCompound) child, path);
        }
        if (rule.list != null) {
            NBTTagList list = (NBTTagList) child;
            for (int index = 0; index < list.tagCount(); index++) {
                NBTBase element = list.tagAt(index);
                String elementPath = path + "[" + index + "]";
                if (element == null || (element.getId() & 0xff) != rule.list.elementType.id) {
                    return Validation.rejected(RejectionReason.WRONG_TAG_TYPE, elementPath);
                }
                if (rule.list.nested != null) {
                    Validation nested = rule.list.nested.validateCompound(
                        (NBTTagCompound) element, elementPath);
                    if (!nested.accepted) {
                        return nested;
                    }
                }
            }
        }
        return Validation.accepted();
    }

    private static String path(String prefix, String name) {
        return prefix.isEmpty() ? name : prefix + "." + name;
    }

    private static boolean isClientAuthoritativeName(String name) {
        return CLIENT_AUTHORITATIVE_NAMES.contains(name.toLowerCase(Locale.ROOT));
    }

    private static final class Rule {
        private final TagType type;
        private final boolean required;
        private final NbtFieldAllowlist nested;
        private final ListSpec list;

        private Rule(TagType type, boolean required, NbtFieldAllowlist nested, ListSpec list) {
            this.type = type;
            this.required = required;
            this.nested = nested;
            this.list = list;
        }
    }

    private static final class ListSpec {
        private final TagType elementType;
        private final NbtFieldAllowlist nested;

        private ListSpec(TagType elementType, NbtFieldAllowlist nested) {
            this.elementType = elementType;
            this.nested = nested;
        }
    }

    private static final class Validation {
        private final boolean accepted;
        private final RejectionReason reason;
        private final String fieldPath;

        private Validation(boolean accepted, RejectionReason reason, String fieldPath) {
            this.accepted = accepted;
            this.reason = reason;
            this.fieldPath = fieldPath;
        }

        private static Validation accepted() {
            return new Validation(true, RejectionReason.NONE, "");
        }

        private static Validation rejected(RejectionReason reason, String fieldPath) {
            return new Validation(false, reason, fieldPath);
        }
    }
}
