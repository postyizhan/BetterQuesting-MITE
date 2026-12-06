package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.questing.commands.LivesCommand;
import com.github.postyizhan.betterquesting.questing.commands.QuestCommandRouter;
import com.github.postyizhan.betterquesting.storage.NameCache;
import com.github.postyizhan.betterquesting.storage.QuestSettings;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.ChatMessageComponent;
import net.minecraft.CommandBase;
import net.minecraft.CommandException;
import net.minecraft.ICommandSender;
import net.minecraft.RConConsoleSource;
import net.minecraft.ServerPlayer;
import net.minecraft.WrongUsageException;
import net.minecraft.server.MinecraftServer;

final class LivesAdminCommand extends CommandBase {
    private static final String USAGE = "betterquesting.cmd.lives.usage";
    private static final String UNAVAILABLE = "betterquesting.lives.save_failed";
    private static final Properties CONSOLE_LANG = loadConsoleLang();
    private static final QuestCommandRouter ROUTER = new QuestCommandRouter(QuestCommandRouter.Root.ADMIN,
        List.of(new QuestCommandRouter.SubCommand("lives", "[get|reset|set|add|max|default]",
            args -> args.length <= 4)));

    @Override
    public String getCommandName() {
        return QuestCommandRouter.ADMIN_ROOT;
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return sender instanceof ServerPlayer ? USAGE : CONSOLE_LANG.getProperty(USAGE, USAGE);
    }

    @Override
    public int getRequiredPermissionLevel() {
        return QuestCommandRouter.ADMIN_PERMISSION_LEVEL;
    }

    @Override
    public boolean canCommandSenderUseCommand(ICommandSender sender) {
        if (sender instanceof ServerPlayer player) {
            MinecraftServer server = player.mcServer;
            return QuestEditServerWiring.isEditor(player, CommonBootstrap.writableQuestDatabase(server),
                MiteHardcoreLives.playerId(server, player.getEntityName()));
        }
        return (sender instanceof MinecraftServer || sender instanceof RConConsoleSource)
            && super.canCommandSenderUseCommand(sender);
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        switch (ROUTER.route(args, canCommandSenderUseCommand(sender), false).status()) {
            case NO_PERMISSION -> throw new CommandException("commands.generic.permission");
            case WRONG_USAGE -> throw new WrongUsageException(getCommandUsage(sender));
            case DISPATCH -> { }
        }

        MinecraftServer server = sender instanceof ServerPlayer player ? player.mcServer : MinecraftServer.getServer();
        LifeDatabaseLifecycle lives = CommonBootstrap.writableLifeDatabase(server);
        if (lives == null) throw commandException(sender, new CommandException(UNAVAILABLE));

        List<ServerPlayer> players = new ArrayList<>();
        List<Target> online = new ArrayList<>();
        for (Object entry : server.getConfigurationManager().playerEntityList) {
            if (entry instanceof ServerPlayer player) {
                Target target = namedTarget(server, player.getEntityName());
                if (target != null) {
                    players.add(player);
                    online.add(target);
                }
            }
        }
        Target self = sender instanceof ServerPlayer player ? namedTarget(server, player.getEntityName()) : null;
        Result result;
        try {
            result = execute(args, lives, CommonBootstrap.questSettings(server), self, online,
                text -> parseTarget(server, text));
        } catch (IOException | RuntimeException failure) {
            if (failure instanceof CommandException commandFailure) throw commandException(sender, commandFailure);
            BetterQuestingMod.LOGGER.error("Could not run the BetterQuesting lives command", failure);
            throw commandException(sender, new CommandException(UNAVAILABLE));
        }
        sender.sendChatToPlayer(chatResponse(sender, result.message()));
        for (int index = 0; index < online.size(); index++) {
            if (result.changed().contains(online.get(index).id())) {
                MiteHardcoreLives.onAdminLifeChange(players.get(index));
            }
        }
    }

    private static ChatMessageComponent chatResponse(ICommandSender sender, LivesCommand.Message message) {
        if (sender instanceof ServerPlayer) {
            return ChatMessageComponent.createFromTranslationWithSubstitutions(message.key(), message.args());
        }
        return ChatMessageComponent.createFromText(consoleText(message.key(), message.args()));
    }

    private static CommandException commandException(ICommandSender sender, CommandException failure) {
        if (sender instanceof ServerPlayer) return failure;
        String text = consoleText(failure.getMessage(), failure.getErrorOjbects());
        return failure instanceof WrongUsageException ? new WrongUsageException(text) : new CommandException(text);
    }

    private static String consoleText(String key, Object... args) {
        return String.format(Locale.ROOT, CONSOLE_LANG.getProperty(key, key), args);
    }

    private static Properties loadConsoleLang() {
        Properties lang = new Properties();
        try (var stream = LivesAdminCommand.class.getResourceAsStream("/assets/betterquesting/lang/en_US.lang")) {
            if (stream == null) throw new IOException("Missing BetterQuesting en_US.lang");
            lang.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
        } catch (IOException failure) {
            BetterQuestingMod.LOGGER.error("Could not load BetterQuesting console language", failure);
        }
        return lang;
    }

    private static Target parseTarget(MinecraftServer server, String input) {
        try {
            UUID id = UUID.fromString(input);
            if (id.toString().equalsIgnoreCase(input)) return new Target(id, NameCache.INSTANCE.getName(id));
        } catch (IllegalArgumentException invalidUuid) {
            // The argument may be a username.
        }
        return namedTarget(server, input);
    }

    private static Target namedTarget(MinecraftServer server, String username) {
        UUID id = MiteHardcoreLives.playerId(server, username);
        return id == null ? null : new Target(id, username);
    }

    static Result execute(String[] args, LifeDatabaseLifecycle lives, QuestSettingsLifecycle settings,
        Target self, List<Target> online, Function<String, Target> resolveTarget) throws IOException {
        String action = args.length == 1 ? "get" : args[1];
        boolean query = action.equalsIgnoreCase("get");
        if (query || action.equalsIgnoreCase("reset")) {
            if (args.length > 3) throw new WrongUsageException(USAGE);
            Target target = args.length == 3 ? requireTarget(resolveTarget, args[2]) : self;
            if (target == null) throw new WrongUsageException(USAGE);
            int count = query ? lives.lives().peekLives(target.id())
                : lives.commit(next -> next.resetLives(target.id()));
            String key = query ? "betterquesting.cmd.lives.get" : "betterquesting.cmd.lives.reset";
            return new Result(new LivesCommand.Message(key, new Object[] {target.name(), count}),
                query ? List.of() : List.of(target.id()));
        }

        if (args.length < 3) throw new WrongUsageException(USAGE);
        var invocation = LivesCommand.parse(action, args[2], args.length == 4)
            .orElseThrow(() -> new WrongUsageException(USAGE));
        if (invocation.writesSetting()) {
            if (args.length != 3) throw new WrongUsageException(USAGE);
            if (settings == null) throw new IOException("Quest settings are unavailable");
            settings.saveLifeSetting(invocation.action() == LivesCommand.Action.MAX
                ? NativeProps.LIVES_MAX : NativeProps.LIVES_DEF, invocation.value());
            return new Result(LivesCommand.message(invocation, null, 0), List.of());
        }

        Target target = invocation.scope() == LivesCommand.Scope.PLAYER ? requireTarget(resolveTarget, args[3]) : null;
        List<UUID> affected = target == null ? online.stream().map(Target::id).distinct().toList() : List.of(target.id());
        int limit = Math.max(0, QuestSettings.INSTANCE.getProperty(NativeProps.LIVES_MAX));
        int count = lives.commit(next -> {
            int after = Math.min(invocation.value(), limit);
            for (UUID id : affected) {
                if (invocation.action() == LivesCommand.Action.ADD) {
                    long sum = (long) next.peekLives(id) + invocation.value();
                    after = (int) Math.max(0L, Math.min(sum, limit));
                }
                next.setLives(id, after);
            }
            return after;
        });
        return new Result(LivesCommand.message(invocation, target == null ? null : target.name(), count), affected);
    }

    private static Target requireTarget(Function<String, Target> resolveTarget, String text) {
        Target target = resolveTarget.apply(text);
        if (target == null) throw new CommandException("betterquesting.cmd.lives.unknown_player", text);
        return target;
    }

    record Target(UUID id, String name) {}
    record Result(LivesCommand.Message message, List<UUID> changed) {}
}
