package com.github.postyizhan.betterquesting.network.party;

import net.minecraft.NBTTagCompound;

import java.util.Objects;

/**
 * An immutable value object representing one party action wire message
 * (the message type handled by upstream {@code NetPartyAction}).
 *
 * <p>Field availability depends on the {@link PartyAction}:</p>
 * <ul>
 *   <li>{@code name} is meaningful only for {@link PartyAction#CREATE};</li>
 *   <li>{@code username} is meaningful only for {@link PartyAction#INVITE}
 *       and {@link PartyAction#KICK};</li>
 *   <li>{@code expiry} is meaningful only for {@link PartyAction#INVITE};</li>
 *   <li>{@code data} is meaningful only for {@link PartyAction#EDIT}.</li>
 * </ul>
 *
 * <p>Invariants: {@code name} and {@code username} are never {@code null}
 * ({@code ""} when absent); {@code data} is never {@code null} (an empty
 * compound when absent) and is private — {@link #data()} returns a deep copy so
 * callers cannot mutate internal state. The constructor also copies its
 * argument, so the message never shares NBT state with its caller.</p>
 *
 * <p>Note on equality: {@code equals}/{@code hashCode} are deliberately not
 * implemented. The embedded {@link NBTTagCompound} is mutable, so value-based
 * comparison would be misleading (two messages could be equal one moment and
 * unequal the next). Identity comparison is the only supported semantics.</p>
 */
public final class PartyActionMessage {

    private final PartyAction action;
    private final int partyId;
    private final String name;
    private final String username;
    private final long expiry;
    private final NBTTagCompound data;

    /**
     * Sole constructor; performs all null-checks and defensively copies the
     * data compound so the message owns its state.
     *
     * @param action   the action, never null
     * @param partyId  the party id (-1 means "absent", matching the upstream default)
     * @param name     the party name, never null ({@code ""} when not applicable)
     * @param username the target username, never null ({@code ""} when not applicable)
     * @param expiry   the invitation expiry timestamp (0 when not applicable)
     * @param data     the party data compound, never null (copied)
     */
    private PartyActionMessage(PartyAction action, int partyId, String name,
                               String username, long expiry, NBTTagCompound data) {
        this.action = Objects.requireNonNull(action, "action");
        this.partyId = partyId;
        this.name = Objects.requireNonNull(name, "name");
        this.username = Objects.requireNonNull(username, "username");
        this.expiry = expiry;
        this.data = (NBTTagCompound) Objects.requireNonNull(data, "data").copy();
    }

    /**
     * Builds a request to create a new party.
     *
     * @param name the new party's name, never null
     * @return the message
     * @throws NullPointerException if {@code name} is null
     */
    public static PartyActionMessage create(String name) {
        Objects.requireNonNull(name, "name");
        return new PartyActionMessage(PartyAction.CREATE, -1, name, "", 0L, new NBTTagCompound());
    }

    /**
     * Builds a request to delete a party.
     *
     * @param partyId the party id
     * @return the message
     */
    public static PartyActionMessage delete(int partyId) {
        return new PartyActionMessage(PartyAction.DELETE, partyId, "", "", 0L, new NBTTagCompound());
    }

    /**
     * Builds a request to replace a party's data.
     *
     * @param partyId the party id
     * @param data    the replacement data, never null (a copy is stored)
     * @return the message
     * @throws NullPointerException if {@code data} is null
     */
    public static PartyActionMessage edit(int partyId, NBTTagCompound data) {
        Objects.requireNonNull(data, "data");
        return new PartyActionMessage(PartyAction.EDIT, partyId, "", "", 0L, data);
    }

    /**
     * Builds a request to invite a player to a party.
     *
     * @param partyId  the party id
     * @param username the invitee's username, never null
     * @param expiry   the expiry timestamp (milliseconds since epoch, per upstream)
     * @return the message
     * @throws NullPointerException if {@code username} is null
     */
    public static PartyActionMessage invite(int partyId, String username, long expiry) {
        Objects.requireNonNull(username, "username");
        return new PartyActionMessage(PartyAction.INVITE, partyId, "", username, expiry, new NBTTagCompound());
    }

    /**
     * Builds a request to accept a pending invitation.
     *
     * @param partyId the party id
     * @return the message
     */
    public static PartyActionMessage acceptInvite(int partyId) {
        return new PartyActionMessage(PartyAction.ACCEPT_INVITE, partyId, "", "", 0L, new NBTTagCompound());
    }

    /**
     * Builds a request to kick a player from a party.
     *
     * @param partyId  the party id
     * @param username the player to kick, never null
     * @return the message
     * @throws NullPointerException if {@code username} is null
     */
    public static PartyActionMessage kick(int partyId, String username) {
        Objects.requireNonNull(username, "username");
        return new PartyActionMessage(PartyAction.KICK, partyId, "", username, 0L, new NBTTagCompound());
    }

    /**
     * Reconstructs a message from fully decoded wire fields.
     *
     * <p>Internal: used by {@link PartyActionCodec} which must be able to set
     * every field to exactly what the wire carried (including the party id for
     * actions whose public factories do not take one). Not part of the public
     * API.</p>
     *
     * @param action   the action, never null
     * @param partyId  the party id
     * @param name     the name, never null
     * @param username the username, never null
     * @param expiry   the expiry timestamp
     * @param data     the data compound, never null (copied)
     * @return the message
     */
    static PartyActionMessage of(PartyAction action, int partyId, String name,
                                 String username, long expiry, NBTTagCompound data) {
        return new PartyActionMessage(action, partyId, name, username, expiry, data);
    }

    /**
     * @return the requested action, never null
     */
    public PartyAction action() {
        return action;
    }

    /**
     * @return the party id, or {@code -1} when absent (upstream default)
     */
    public int partyId() {
        return partyId;
    }

    /**
     * @return the party name, never null ({@code ""} when not applicable)
     */
    public String name() {
        return name;
    }

    /**
     * @return the target username, never null ({@code ""} when not applicable)
     */
    public String username() {
        return username;
    }

    /**
     * @return the invitation expiry timestamp, or {@code 0} when not applicable
     */
    public long expiry() {
        return expiry;
    }

    /**
     * Returns a deep copy of the party data so callers cannot mutate this
     * message's internal state.
     *
     * @return a copy of the data compound, never null (empty when not applicable)
     */
    public NBTTagCompound data() {
        return (NBTTagCompound) data.copy();
    }
}
