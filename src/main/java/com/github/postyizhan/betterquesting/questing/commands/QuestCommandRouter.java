package com.github.postyizhan.betterquesting.questing.commands;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;

/**
 * Pure routing logic shared by the {@code /bq_admin} and {@code /bq_user} root commands.
 *
 * <p>This class mirrors the dispatch behaviour of upstream {@code BQ_CommandAdmin} /
 * {@code BQ_CommandUser} without touching any Minecraft type. The platform layer is expected to
 * resolve the operator flag, call {@link #route(String[], boolean, boolean)} and act on the
 * resulting {@link Route}.</p>
 */
public final class QuestCommandRouter {

    /** Root command name of the administrator command. */
    public static final String ADMIN_ROOT = "bq_admin";

    /** Root command name of the player command. */
    public static final String USER_ROOT = "bq_user";

    /**
     * Permission level required by the admin command, upstream
     * {@code BQ_CommandAdmin#getRequiredPermissionLevel()}.
     */
    public static final int ADMIN_PERMISSION_LEVEL = 2;

    /** Which root command this router serves. */
    public enum Root {
        ADMIN,
        USER
    }

    /** Outcome of a routing decision. */
    public enum Status {
        DISPATCH,
        WRONG_USAGE,
        NO_PERMISSION
    }

    /**
     * One sub command.
     *
     * @param name non-blank sub command name, matched case-insensitively against {@code args[0]}
     * @param usageSuffix optional usage suffix; {@code null} is equivalent to the empty string
     * @param validArgs receives the full argument array where {@code args[0]} is the sub command
     *     name; {@code null} means the upstream default {@code args.length == 1}
     */
    public record SubCommand(String name, String usageSuffix, Predicate<String[]> validArgs) {
    }

    /**
     * Routing decision.
     *
     * @param status outcome of the routing decision
     * @param subCommand the matched sub command, or {@code null} when none was identified
     * @param usage usage text for display; the root usage for {@link Status#DISPATCH} and
     *     {@link Status#NO_PERMISSION}, root or sub command usage for {@link Status#WRONG_USAGE}
     */
    public record Route(Status status, SubCommand subCommand, String usage) {
    }

    private static final Predicate<String[]> DEFAULT_VALID_ARGS = args -> args.length == 1;

    private final Root root;
    private final String rootCommandName;
    private final List<SubCommand> subCommands;
    private final String rootUsage;

    /**
     * @param root root command served by this router
     * @param subCommands sub commands in registration order; {@code null} means none
     * @throws IllegalArgumentException if {@code root} is {@code null} or a sub command name is
     *     {@code null} or blank
     */
    public QuestCommandRouter(Root root, List<SubCommand> subCommands) {
        if (root == null) {
            throw new IllegalArgumentException("root must not be null");
        }

        this.root = root;
        this.rootCommandName = root == Root.ADMIN ? ADMIN_ROOT : USER_ROOT;

        List<SubCommand> registered = new ArrayList<>();
        if (subCommands != null) {
            for (SubCommand subCommand : subCommands) {
                if (subCommand == null) {
                    continue;
                }

                String name = subCommand.name();
                if (name == null || name.trim().isEmpty()) {
                    throw new IllegalArgumentException("sub command name must not be null or blank");
                }

                registered.add(subCommand);
            }
        }

        this.subCommands = Collections.unmodifiableList(registered);
        this.rootUsage = buildRootUsage();
    }

    /**
     * Usage text for the root command, assembled exactly like upstream
     * {@code BQ_CommandAdmin#getCommandUsage(ICommandSender)}: {@code "/<root> <name>"} per sub
     * command, {@code " <suffix>"} appended when the suffix is non-empty, {@code ", "} between
     * entries.
     *
     * @return the usage text, or the empty string when there are no sub commands
     */
    public String rootUsage() {
        return rootUsage;
    }

    /**
     * Decides what the platform layer should do with an invocation.
     *
     * <p>Permission is checked before arguments, matching upstream
     * {@code BQ_CommandAdmin#canCommandSenderUseCommand(ICommandSender)} /
     * {@code BQ_CommandAdmin#getRequiredPermissionLevel()} (level 2 unless
     * {@code unrestrictAdminCommands} is set). {@code BQ_CommandUser} overrides both the required
     * level (0) and the sender check (always true), which is what {@link Root#USER} models here.
     * Argument dispatch then mirrors
     * {@code BQ_CommandAdmin#processCommand(ICommandSender, String[])}: an empty argument list is a
     * usage error, the first sub command whose name equals {@code args[0]} case-insensitively is
     * selected, and its {@code validArgs} decides between dispatch and a usage error. A sub
     * command with a {@code null} {@code validArgs} uses the upstream
     * {@code QuestCommandBase#validArgs(String[])} default {@code args.length == 1}.</p>
     *
     * @param args raw arguments, {@code args[0]} being the sub command name when present
     * @param senderIsOperator whether the sender passes the default operator level check
     * @param unrestrictAdminCommands upstream {@code BQ_Settings.unrestrictAdminCommands}
     * @return the routing decision; never {@code null}
     */
    public Route route(String[] args, boolean senderIsOperator, boolean unrestrictAdminCommands) {
        if (!isPermitted(senderIsOperator, unrestrictAdminCommands)) {
            return new Route(Status.NO_PERMISSION, null, rootUsage);
        }

        if (args == null || args.length == 0 || args[0] == null) {
            return new Route(Status.WRONG_USAGE, null, rootUsage);
        }

        for (SubCommand subCommand : subCommands) {
            if (!subCommand.name().equalsIgnoreCase(args[0])) {
                continue;
            }

            if (acceptsArgs(subCommand, args)) {
                return new Route(Status.DISPATCH, subCommand, rootUsage);
            }

            return new Route(Status.WRONG_USAGE, subCommand, subCommandUsage(subCommand));
        }

        return new Route(Status.WRONG_USAGE, null, rootUsage);
    }

    private boolean isPermitted(boolean senderIsOperator, boolean unrestrictAdminCommands) {
        if (root == Root.USER) {
            return true;
        }

        return senderIsOperator || unrestrictAdminCommands;
    }

    /**
     * Tests the matched sub command's {@code validArgs} against the full argument array.
     *
     * <p>This is a deliberate deviation from upstream {@code BQ_CommandAdmin#processCommand}, which
     * does not catch anything thrown by {@code validArgs} and lets it propagate out of the
     * command. Here {@code validArgs} is a caller-injected {@link Predicate}; when it throws a
     * {@link RuntimeException} the arguments are treated as invalid ({@link Status#WRONG_USAGE})
     * so that a defect in a third-party implementation cannot crash the command system.</p>
     */
    private boolean acceptsArgs(SubCommand subCommand, String[] args) {
        try {
            Predicate<String[]> validArgs = subCommand.validArgs();
            return (validArgs == null ? DEFAULT_VALID_ARGS : validArgs).test(args);
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    private static String suffixOf(SubCommand subCommand) {
        return subCommand.usageSuffix() == null ? "" : subCommand.usageSuffix();
    }

    /**
     * Builds the text of the {@code WrongUsageException} raised when a sub command was matched
     * but rejected its arguments, assembled exactly like upstream
     * {@code QuestCommandBase#getException(CommandBase)}: {@code "<root> <name>"} plus
     * {@code " <suffix>"} when the suffix is non-empty, with no leading {@code "/"}.
     *
     * <p>This is the {@code WrongUsageException} text, not the usage list text. The usage list
     * shown by {@code getCommandUsage} is {@link #rootUsage()}, which keeps its leading
     * {@code "/"}.</p>
     */
    private String subCommandUsage(SubCommand subCommand) {
        StringBuilder text = new StringBuilder().append(rootCommandName).append(" ").append(subCommand.name());
        String suffix = suffixOf(subCommand);

        if (!suffix.isEmpty()) {
            text.append(" ").append(suffix);
        }

        return text.toString();
    }

    private String buildRootUsage() {
        StringBuilder text = new StringBuilder();

        for (int i = 0; i < subCommands.size(); i++) {
            SubCommand subCommand = subCommands.get(i);
            text.append("/")
                .append(rootCommandName)
                .append(" ")
                .append(subCommand.name());

            String suffix = suffixOf(subCommand);
            if (!suffix.isEmpty()) {
                text.append(" ").append(suffix);
            }

            if (i < subCommands.size() - 1) {
                text.append(", ");
            }
        }

        return text.toString();
    }
}
