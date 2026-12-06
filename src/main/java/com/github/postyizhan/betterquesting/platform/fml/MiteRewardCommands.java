package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.ToIntFunction;
import java.util.regex.Pattern;

/** Server-local command policy for quest rewards. */
final class MiteRewardCommands {
    static final String ALLOWLIST_PROPERTY = "bq.reward.commandAllowlist";
    private static final Pattern VERB = Pattern.compile("[a-z][a-z0-9_-]*");
    private static final Pattern PLAYER_NAME = Pattern.compile("[A-Za-z0-9_]{1,16}");
    private static final Pattern SEPARATOR = Pattern.compile("[\\p{Cc}\\p{Zl}\\p{Zp};|&]");
    private static final Set<String> BLOCKED = Set.of(
        "op", "deop", "ban", "ban-ip", "banlist", "pardon", "pardon-ip", "kick", "whitelist",
        "stop", "restart", "reload", "save-all", "save-off", "save-on", "publish", "debug",
        "execute", "function", "bq_admin", "bq_claim_for", "setblock", "fill", "clone");

    private final List<String> prefixes;

    MiteRewardCommands(String allowlist) {
        prefixes = Arrays.stream(allowlist.split(",")).map(MiteRewardCommands::normalize)
            .filter(prefix -> prefix != null).toList();
    }

    private static String normalize(String command) {
        if (command == null || SEPARATOR.matcher(command).find()) return null;
        String normalized = command.trim();
        if (normalized.startsWith("/")) normalized = normalized.substring(1);
        int space = normalized.indexOf(' ');
        String verb = space < 0 ? normalized : normalized.substring(0, space);
        if (!VERB.matcher(verb).matches() || BLOCKED.contains(verb)) return null;
        return normalized.replaceAll(" +", " ");
    }

    private String allowedCommand(String command, String name, UUID player, UUID quest) {
        String expanded = command;
        if (expanded != null && expanded.contains("VAR_NAME") && !PLAYER_NAME.matcher(name).matches()) {
            expanded = null;
        }
        if (expanded != null) expanded = expanded.replace("VAR_UUID", player.toString()).replace("VAR_NAME", name);
        String normalized = normalize(expanded);
        if (normalized == null || prefixes.stream().noneMatch(prefix ->
            normalized.equals(prefix) || normalized.startsWith(prefix + " "))) {
            BetterQuestingMod.LOGGER.warn("BetterQuesting refused command reward player={} quest={}", player, quest);
            return null;
        }
        return normalized;
    }

    boolean allows(String command, String name, UUID player, UUID quest) {
        return allowedCommand(command, name, player, quest) != null;
    }

    boolean run(String command, String name, UUID player, ToIntFunction<String> execute) {
        String allowed = allowedCommand(command, name, player, null);
        if (allowed == null) return false;
        if (execute.applyAsInt(allowed) <= 0) {
            // The dispatcher can return zero after calling a command handler that threw.
            throw new IllegalStateException("Native command did not report success");
        }
        return true;
    }
}
