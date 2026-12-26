package com.github.postyizhan.betterquesting.client.gui2.party;

import com.github.postyizhan.betterquesting.api.enums.EnumPartyStatus;
import com.github.postyizhan.betterquesting.api.util.BigItemStack;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import javax.annotation.Nullable;

/**
 * Headless-testable view and action bridge for Tier 2 party screens
 * ({@link GuiPartyCreate}, {@link GuiPartyManage}, {@link GuiPartyInvite}).
 */
public interface PartyViewContext {
    PartyViewContext EMPTY = new EmptyContext();

    static PartyViewContext live() {
        return LiveHolder.provider.get();
    }

    static void setLiveProvider(Supplier<PartyViewContext> provider) {
        LiveHolder.provider = Objects.requireNonNull(provider, "provider");
    }

    record PartyData(int partyId, String name, boolean shareRewards, List<MemberData> members) {
        public MemberData findMember(@Nullable UUID uuid) {
            if (uuid == null || members == null) return null;
            for (MemberData member : members) {
                if (uuid.equals(member.uuid())) return member;
            }
            return null;
        }
    }

    record MemberData(UUID uuid, String name, EnumPartyStatus status, int lives) {}

    record InviteData(int partyId, String partyName, long expiryMillis) {}

    @Nullable
    UUID viewerId();

    String viewerName();

    int viewerLives();

    boolean isHardcore();

    boolean isPartyEnabled();

    boolean isOperator();

    @Nullable
    PartyData currentParty();

    List<InviteData> pendingInvites();

    List<String> onlinePlayerNames();

    @Nullable
    BigItemStack heartIcon(int count);

    default long currentTimeMillis() {
        return System.currentTimeMillis();
    }

    void requestCreate(String name);

    void requestEdit(int partyId, String name, boolean shareRewards);

    void requestInvite(int partyId, String username, long durationMillis);

    void requestAcceptInvite(int partyId);

    void requestDeclineInvite(int partyId);

    void requestKick(int partyId, String username);

    final class LiveHolder {
        private static volatile Supplier<PartyViewContext> provider = () -> EMPTY;

        private LiveHolder() {
        }
    }

    final class EmptyContext implements PartyViewContext {
        @Override
        public UUID viewerId() {
            return null;
        }

        @Override
        public String viewerName() {
            return "";
        }

        @Override
        public int viewerLives() {
            return 0;
        }

        @Override
        public boolean isHardcore() {
            return false;
        }

        @Override
        public boolean isPartyEnabled() {
            return false;
        }

        @Override
        public boolean isOperator() {
            return false;
        }

        @Override
        public PartyData currentParty() {
            return null;
        }

        @Override
        public List<InviteData> pendingInvites() {
            return List.of();
        }

        @Override
        public List<String> onlinePlayerNames() {
            return List.of();
        }

        @Override
        public BigItemStack heartIcon(int count) {
            return null;
        }

        @Override
        public void requestCreate(String name) {
        }

        @Override
        public void requestEdit(int partyId, String name, boolean shareRewards) {
        }

        @Override
        public void requestInvite(int partyId, String username, long durationMillis) {
        }

        @Override
        public void requestAcceptInvite(int partyId) {
        }

        @Override
        public void requestDeclineInvite(int partyId) {
        }

        @Override
        public void requestKick(int partyId, String username) {
        }
    }
}
