package com.github.postyizhan.betterquesting.network.party;

/**
 * The kind of party manipulation requested by a party action wire message.
 *
 * <p>The wire codes are the upstream {@code ACTION_*} constants from
 * {@code betterquesting.network.handlers.NetPartyAction}. They are part of the
 * persisted/wire contract and must never be renumbered or reordered: any change
 * would silently break compatibility with previously persisted payloads and
 * with any peer still speaking the upstream protocol.</p>
 */
public enum PartyAction {

    /** Create a new party. Payload carries a {@code "name"} string. */
    CREATE(0),

    /** Delete an existing party. Payload carries only the party id. */
    DELETE(1),

    /** Replace a party's data. Payload carries a {@code "data"} compound. */
    EDIT(2),

    /** Invite a player to a party. Payload carries {@code "username"} and {@code "expiry"}. */
    INVITE(3),

    /** Accept a pending invitation. Payload carries only the party id. */
    ACCEPT_INVITE(4),

    /** Kick a player from a party. Payload carries a {@code "username"} string. */
    KICK(5);

    private final int wireCode;

    PartyAction(int wireCode) {
        this.wireCode = wireCode;
    }

    /**
     * Returns the upstream {@code ACTION_*} constant for this action.
     *
     * @return the wire code, part of the persisted/wire contract
     */
    public int wireCode() {
        return wireCode;
    }

    /**
     * Resolves a wire code back to an action.
     *
     * <p>This deliberately returns {@code null} rather than throwing, because
     * incoming wire data is untrusted; callers are expected to treat an
     * unknown code as a malformed message and fail closed.</p>
     *
     * @param code the wire code read from a payload
     * @return the matching action, or {@code null} if the code is unknown
     */
    public static PartyAction fromWire(int code) {
        for (PartyAction action : values()) {
            if (action.wireCode == code) {
                return action;
            }
        }
        return null;
    }
}
