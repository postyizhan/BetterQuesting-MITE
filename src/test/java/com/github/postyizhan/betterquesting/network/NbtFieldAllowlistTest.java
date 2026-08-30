package com.github.postyizhan.betterquesting.network;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.NBTTagCompound;
import org.junit.jupiter.api.Test;

class NbtFieldAllowlistTest {
    private static final NbtLimits LIMITS = new NbtLimits(
        16, 128, 16, 16, 64, 64, 64, 4_096L);
    private static final NbtFieldAllowlist BASIC = NbtFieldAllowlist.builder()
        .required("amount", NbtFieldAllowlist.TagType.INT)
        .optional("note", NbtFieldAllowlist.TagType.STRING)
        .build();

    @Test
    void acceptsOnlyExplicitServerAuthoredFieldsAndReturnsDetachedCopies() {
        NBTTagCompound input = new NBTTagCompound();
        input.setInteger("amount", 3);
        input.setString("note", "ok");
        byte[] encoded = BoundedNbtWireCodec.encode(input, LIMITS);

        NbtFieldAllowlist.AdmissionResult admitted =
            NbtFieldAllowlist.admit(encoded, LIMITS, BASIC);

        assertTrue(admitted.accepted());
        NBTTagCompound first = admitted.root().orElseThrow();
        first.setInteger("amount", 99);
        assertEquals(3, admitted.root().orElseThrow().getInteger("amount"));
        encoded[encoded.length - 1] ^= 1;
        assertArrayEquals(
            BoundedNbtWireCodec.encode(input, LIMITS), admitted.payload());
    }

    @Test
    void rejectsUnknownFieldsWrongTypesAndMissingRequiredFields() {
        NBTTagCompound unknown = new NBTTagCompound();
        unknown.setInteger("amount", 1);
        unknown.setString("unexpected", "no");
        assertRejected(unknown, NbtFieldAllowlist.RejectionReason.UNKNOWN_FIELD);

        NBTTagCompound wrongType = new NBTTagCompound();
        wrongType.setString("amount", "one");
        assertRejected(wrongType, NbtFieldAllowlist.RejectionReason.WRONG_TAG_TYPE);

        NBTTagCompound missing = new NBTTagCompound();
        missing.setString("note", "only");
        assertRejected(missing, NbtFieldAllowlist.RejectionReason.MISSING_REQUIRED_FIELD);
    }

    @Test
    void rejectsClientAuthoritativeIdentityAndPermissionFieldsEvenWhenNamedInSchema() {
        NbtFieldAllowlist schema = NbtFieldAllowlist.builder()
            .required("amount", NbtFieldAllowlist.TagType.INT)
            .optional("playerUuid", NbtFieldAllowlist.TagType.STRING)
            .optional("permission", NbtFieldAllowlist.TagType.STRING)
            .build();
        NBTTagCompound payload = new NBTTagCompound();
        payload.setInteger("amount", 1);
        payload.setString("playerUuid", "client-claim");

        NbtFieldAllowlist.AdmissionResult result = admit(payload, schema);

        assertFalse(result.accepted());
        assertEquals(
            NbtFieldAllowlist.RejectionReason.CLIENT_AUTHORITATIVE_FIELD,
            result.rejectionReason());
        assertTrue(result.root().isEmpty());
    }

    @Test
    void rejectsConflictingFieldsAndSemanticViolationsWithoutPublishingAValue() {
        NbtFieldAllowlist schema = NbtFieldAllowlist.builder()
            .required("left", NbtFieldAllowlist.TagType.INT)
            .optional("right", NbtFieldAllowlist.TagType.INT)
            .conflicts("left", "right")
            .semantic(root -> root.getInteger("left") > 0)
            .build();

        NBTTagCompound conflict = new NBTTagCompound();
        conflict.setInteger("left", 1);
        conflict.setInteger("right", 2);
        NbtFieldAllowlist.AdmissionResult conflictResult = admit(conflict, schema);
        assertEquals(
            NbtFieldAllowlist.RejectionReason.CONFLICTING_FIELDS,
            conflictResult.rejectionReason());
        assertTrue(conflictResult.root().isEmpty());

        NBTTagCompound semantic = new NBTTagCompound();
        semantic.setInteger("left", 0);
        NbtFieldAllowlist.AdmissionResult semanticResult = admit(semantic, schema);
        assertEquals(
            NbtFieldAllowlist.RejectionReason.SEMANTIC_REJECTED,
            semanticResult.rejectionReason());
        assertTrue(semanticResult.root().isEmpty());
    }

    @Test
    void rejectsMalformedTrailingDuplicateOversizedAndTooDeepWireValues() {
        NBTTagCompound valid = new NBTTagCompound();
        valid.setInteger("amount", 1);
        byte[] encoded = BoundedNbtWireCodec.encode(valid, LIMITS);
        assertEquals(
            NbtFieldAllowlist.RejectionReason.MALFORMED_OR_BOUNDED,
            NbtFieldAllowlist.admit(
                concat(encoded, new byte[]{7}), LIMITS, BASIC).rejectionReason());
        assertEquals(
            NbtFieldAllowlist.RejectionReason.MALFORMED_OR_BOUNDED,
            NbtFieldAllowlist.admit(duplicateAmount(), LIMITS, BASIC).rejectionReason());

        NbtLimits tiny = new NbtLimits(16, 128, 16, 16, 64, 64, 64, encoded.length - 1L);
        assertEquals(
            NbtFieldAllowlist.RejectionReason.OVERSIZED,
            NbtFieldAllowlist.admit(encoded, tiny, BASIC).rejectionReason());

        NBTTagCompound deep = new NBTTagCompound();
        NBTTagCompound child = deep;
        for (int i = 0; i < 8; i++) {
            NBTTagCompound next = new NBTTagCompound();
            child.setTag("nested", next);
            child = next;
        }
        child.setInteger("amount", 1);
        NbtLimits shallow = new NbtLimits(3, 128, 16, 16, 64, 64, 64, 4_096L);
        assertEquals(
            NbtFieldAllowlist.RejectionReason.MALFORMED_OR_BOUNDED,
            NbtFieldAllowlist.admit(
                BoundedNbtWireCodec.encode(deep, LIMITS), shallow, BASIC).rejectionReason());
    }

    @Test
    void rejectsUnscopedCompoundAndListDeclarations() {
        assertThrows(
            IllegalArgumentException.class,
            () -> NbtFieldAllowlist.builder()
                .required("nested", NbtFieldAllowlist.TagType.COMPOUND)
                .build());
        assertThrows(
            IllegalArgumentException.class,
            () -> NbtFieldAllowlist.builder()
                .optional("items", NbtFieldAllowlist.TagType.LIST)
                .build());
    }


    @Test
    void semanticValidatorExceptionsFailClosed() {
        AtomicInteger calls = new AtomicInteger();
        NbtFieldAllowlist schema = NbtFieldAllowlist.builder()
            .required("amount", NbtFieldAllowlist.TagType.INT)
            .semantic(root -> {
                calls.incrementAndGet();
                throw new IllegalStateException("bad validator");
            })
            .build();
        NBTTagCompound payload = new NBTTagCompound();
        payload.setInteger("amount", 1);

        NbtFieldAllowlist.AdmissionResult result = admit(payload, schema);

        assertEquals(1, calls.get());
        assertEquals(
            NbtFieldAllowlist.RejectionReason.SEMANTIC_REJECTED,
            result.rejectionReason());
        assertTrue(result.root().isEmpty());
    }

    private static void assertRejected(
        NBTTagCompound payload,
        NbtFieldAllowlist.RejectionReason reason
    ) {
        assertEquals(reason, admit(payload, BASIC).rejectionReason());
    }

    private static NbtFieldAllowlist.AdmissionResult admit(
        NBTTagCompound payload,
        NbtFieldAllowlist schema
    ) {
        return NbtFieldAllowlist.admit(
            BoundedNbtWireCodec.encode(payload, LIMITS), LIMITS, schema);
    }

    private static byte[] duplicateAmount() {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream output = new DataOutputStream(bytes);
            output.writeByte(diskId(10));
            output.writeUTF("");
            output.writeByte(diskId(3));
            output.writeUTF("amount");
            output.writeInt(1);
            output.writeByte(diskId(3));
            output.writeUTF("amount");
            output.writeInt(2);
            output.writeByte(0);
            output.flush();
            return bytes.toByteArray();
        } catch (IOException failure) {
            throw new AssertionError(failure);
        }
    }

    private static byte diskId(int tagId) {
        return (byte) (128 - tagId);
    }

    private static byte[] concat(byte[] first, byte[] second) {
        byte[] result = Arrays.copyOf(first, first.length + second.length);
        System.arraycopy(second, 0, result, first.length, second.length);
        return result;
    }
}
