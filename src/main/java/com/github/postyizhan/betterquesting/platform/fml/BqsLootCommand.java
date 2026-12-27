package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.storage.BQ_Settings;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.core.storage.AtomicFileStorage;
import com.github.postyizhan.betterquesting.core.storage.json.NbtJsonCodec;
import com.github.postyizhan.betterquesting.questing.commands.QuestCommandRouter;
import com.github.postyizhan.betterquesting.standard.loot.LootRegistry;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.internal.Streams;
import com.google.gson.stream.JsonWriter;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.ChatMessageComponent;
import net.minecraft.CommandBase;
import net.minecraft.CommandException;
import net.minecraft.ICommandSender;
import net.minecraft.NBTTagCompound;
import net.minecraft.ServerPlayer;
import net.minecraft.WrongUsageException;
import net.minecraft.server.MinecraftServer;

/**
 * {@code /bqs_loot default [save|load], /bqs_loot delete [all|<loot_id>]} ported from upstream
 * {@code bq_standard.commands.BQS_Commands}.
 */
final class BqsLootCommand extends CommandBase {
    static final String DEFAULT_LOOT_FILE = "DefaultLoot.json";
    static final long MAX_FILE_BYTES = 16L * 1024L * 1024L;
    private static final JsonParser JSON_PARSER = new JsonParser();
    private static final AtomicFileStorage STORAGE = new AtomicFileStorage();
    private static final NbtJsonCodec NBT_CODEC = new NbtJsonCodec();

    @Override
    public String getCommandName() {
        return "bqs_loot";
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/bqs_loot default [save|load], /bqs_loot delete [all|<loot_id>]";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return QuestCommandRouter.ADMIN_PERMISSION_LEVEL;
    }

    @Override
    public boolean canCommandSenderUseCommand(ICommandSender sender) {
        return super.canCommandSenderUseCommand(sender);
    }

    @Override
    public List addTabCompletionOptions(ICommandSender sender, String[] args) {
        if (args.length == 1) {
            return getListOfStringsMatchingLastWord(args, "default", "delete");
        }
        if (args.length == 2 && "default".equalsIgnoreCase(args[0])) {
            return getListOfStringsMatchingLastWord(args, "save", "load");
        }
        if (args.length == 2 && "delete".equalsIgnoreCase(args[0])) {
            return getListOfStringsMatchingLastWord(args, "all");
        }
        return null;
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        if (!canCommandSenderUseCommand(sender)) {
            throw new CommandException("commands.generic.permission");
        }
        if (args.length != 2) {
            throw new WrongUsageException(getCommandUsage(sender));
        }

        MinecraftServer server = sender instanceof ServerPlayer p ? p.mcServer : MinecraftServer.getServer();
        Path defaultFile = Path.of(BQ_Settings.defaultDir == null || BQ_Settings.defaultDir.isBlank()
            ? "config/betterquesting/" : BQ_Settings.defaultDir).resolve(DEFAULT_LOOT_FILE);

        if ("default".equalsIgnoreCase(args[0]) && "load".equalsIgnoreCase(args[1])) {
            try {
                LootRegistry staged = readDefaultLoot(defaultFile);
                CommonBootstrap.publishQuestLootGroups(server, staged);
                sender.sendChatToPlayer(ChatMessageComponent.createFromText(
                    "Loaded " + staged.size() + " loot groups from " + DEFAULT_LOOT_FILE));
            } catch (IOException | RuntimeException failure) {
                BetterQuestingMod.LOGGER.warn("Failed executing /bqs_loot", failure);
                sender.sendChatToPlayer(ChatMessageComponent.createFromText(
                    "[BetterQuesting] Failed: " + failure.getMessage()));
            }
            return;
        }

        LootRegistry registry = CommonBootstrap.questLootGroups(server);
        if (registry == null) {
            sender.sendChatToPlayer(ChatMessageComponent.createFromText("[BetterQuesting] Loot registry is unavailable."));
            return;
        }

        try {
            if ("default".equalsIgnoreCase(args[0])) {
                if ("save".equalsIgnoreCase(args[1])) {
                    saveDefaultLoot(defaultFile, registry);
                    sender.sendChatToPlayer(ChatMessageComponent.createFromText(
                        "Saved " + registry.size() + " loot groups to " + DEFAULT_LOOT_FILE));
                    return;
                }
            } else if ("delete".equalsIgnoreCase(args[0])) {
                if ("all".equalsIgnoreCase(args[1])) {
                    registry.reset();
                    CommonBootstrap.refreshLootCatalog(server);
                    sender.sendChatToPlayer(ChatMessageComponent.createFromText("Deleted all loot groups."));
                    return;
                }
                int id = parseInt(sender, args[1]);
                if (registry.removeID(id)) {
                    CommonBootstrap.refreshLootCatalog(server);
                    sender.sendChatToPlayer(ChatMessageComponent.createFromText("Deleted loot group " + id));
                } else {
                    sender.sendChatToPlayer(ChatMessageComponent.createFromText("Loot group " + id + " not found."));
                }
                return;
            }
        } catch (IOException | RuntimeException failure) {
            BetterQuestingMod.LOGGER.warn("Failed executing /bqs_loot", failure);
            sender.sendChatToPlayer(ChatMessageComponent.createFromText(
                "[BetterQuesting] Failed: " + failure.getMessage()));
            return;
        }
        throw new WrongUsageException(getCommandUsage(sender));
    }

    static void saveDefaultLoot(Path file, LootRegistry registry) throws IOException {
        NBTTagCompound tag = registry.writeToNBT(new NBTTagCompound(), null);
        JsonObject json = NBT_CODEC.toJson(tag, new JsonObject(), true);
        STORAGE.write(file, out -> {
            JsonWriter writer = new JsonWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8));
            writer.setIndent("  ");
            Streams.write(json, writer);
            writer.flush();
        });
    }

    static int loadDefaultLoot(Path file, LootRegistry registry) throws IOException {
        LootRegistry staged = readDefaultLoot(file);
        synchronized (registry) {
            registry.reset();
            for (var entry : staged.getEntries()) {
                registry.add(entry.getID(), entry.getValue());
            }
            return registry.size();
        }
    }

    static LootRegistry readDefaultLoot(Path file) throws IOException {
        if (Files.isSymbolicLink(file)) {
            throw new IOException("DefaultLoot.json must not be a symbolic link: " + file);
        }
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("DefaultLoot.json not found: " + file);
        }
        long size = Files.size(file);
        if (size > MAX_FILE_BYTES) {
            throw new IOException("DefaultLoot.json exceeds 16 MiB limit (" + size + " bytes): " + file);
        }
        String raw = Files.readString(file, StandardCharsets.UTF_8);
        JsonElement parsed = JSON_PARSER.parse(raw);
        if (parsed == null || !parsed.isJsonObject()) {
            throw new IOException("DefaultLoot.json root is not a JSON object");
        }
        NBTTagCompound tag = NBT_CODEC.toNbt(parsed.getAsJsonObject(), true);
        if (tag == null) {
            throw new IOException("Failed to decode DefaultLoot.json NBT");
        }
        if (tag.hasKey("groups") && NbtCompat.getTagId(tag, "groups") != 9) {
            throw new IOException("DefaultLoot.json 'groups' tag is not a list");
        }
        LootRegistry staged = new LootRegistry();
        staged.readFromNBT(tag, false);
        return staged;
    }
}
