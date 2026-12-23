package club.tesseract.minestom.utils.command.vanilla;

import club.tesseract.minestom.utils.command.CommandCategory;
import club.tesseract.minestom.utils.command.CommandMetadata;
import club.tesseract.minestom.utils.command.condition.ExtraConditions;
import club.tesseract.minestom.utils.command.suggestion.Suggestions;
import net.kyori.adventure.text.Component;
import club.tesseract.minestom.utils.misc.Palette;
import net.minestom.server.MinecraftServer;
import net.minestom.server.command.CommandSender;
import net.minestom.server.command.builder.Command;
import net.minestom.server.command.builder.arguments.ArgumentType;
import net.minestom.server.command.builder.arguments.minecraft.ArgumentEntity;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.GameMode;
import net.minestom.server.entity.Player;
import net.minestom.server.event.EventFilter;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.player.PlayerGameModeRequestEvent;
import net.minestom.server.event.trait.PlayerEvent;
import net.minestom.server.utils.entity.EntityFinder;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;

@CommandMetadata(
        categories = {CommandCategory.ADMIN, CommandCategory.PLAYER, CommandCategory.VANILLA},
        description = "Changes your gamemode"
)
public class GameModeCommand extends Command {

    private final static EventNode<PlayerEvent> eventNode = EventNode.type("gamemode-command-events", EventFilter.PLAYER);

    static{
        eventNode.addListener(PlayerGameModeRequestEvent.class, event ->{
            Player player = event.getPlayer();
            GameMode gameMode = event.getRequestedGameMode();
            String gameModeName = gameMode.name().toLowerCase(Locale.ROOT);

            String formattedPermission = "minecraft.command.gamemode.%s".formatted(gameModeName);
            Component gameModeComponent = Component.translatable("gameMode.%s".formatted(gameModeName)).color(Palette.TEXT.color());
            Component successSelf = Component.translatable("commands.gamemode.success.self", gameModeComponent).color(Palette.MUTED.color());
            Component failedSelf = Component.translatable("debug.creative_spectator.error").color(Palette.MUTED.color());

            if (!ExtraConditions.hasPermission("minecraft.command.gamemode").canUse(player, null) &&
                    !ExtraConditions.hasPermission(formattedPermission).canUse(player, null)) {
                player.sendMessage(failedSelf);
                return;
            }

            if(player.setGameMode(gameMode)){
                player.sendMessage(successSelf);
            }else{
                player.sendMessage(failedSelf);
            }
        });
    }

    public static class ShortcutGameModeCommand extends Command {

        public ShortcutGameModeCommand(String name, GameMode gameMode) {
            super(name);
            setup(gameMode);
        }

        private void setup(GameMode gameMode) {
            String gameModeName = gameMode.name().toLowerCase(Locale.ROOT);
            String formattedPermission = "minecraft.command.gamemode.%s".formatted(gameModeName);

            setCondition(ExtraConditions.orOp(
                    ExtraConditions.hasPermission("minecraft.command.gamemode"),
                    ExtraConditions.hasPermission(formattedPermission)
            ));

            setDefaultExecutor((sender, _) -> {
                if (!(sender instanceof Player player)) return;

                Component gameModeComponent = Component.translatable("gameMode.%s".formatted(gameModeName)).color(Palette.TEXT.color());
                Component successSelf = Component.translatable("commands.gamemode.success.self", gameModeComponent).color(Palette.MUTED.color());
                Component failedSelf = Component.translatable("debug.creative_spectator.error").color(Palette.MUTED.color());

                if (player.setGameMode(gameMode)) {
                    player.sendMessage(successSelf);
                } else {
                    player.sendMessage(failedSelf);
                }
            });

            var playerArgument = playerArgument();
            addSyntax((sender, context) -> changeGameMode(sender, context.get(playerArgument), gameMode), playerArgument);
        }
    }

    private static ArgumentEntity playerArgument() {
        return Suggestions.onlinePlayers(ArgumentType.Entity("player").onlyPlayers(true));
    }

    private static void changeGameMode(CommandSender sender, EntityFinder playerFinder, GameMode gameMode) {
        Component failedSelf = Component.translatable("debug.creative_spectator.error").color(Palette.MUTED.color());
        List<Entity> entities = playerFinder.find(sender);
        if (entities.isEmpty()) {
            sender.sendMessage(Component.translatable("argument.entity.notfound.player").color(Palette.ERROR.color()));
            return;
        }

        Component gameModeComponent = Component.translatable("gameMode.%s".formatted(gameMode.name().toLowerCase(Locale.ROOT))).color(Palette.TEXT.color());
        Component successSelf = Component.translatable("commands.gamemode.success.self", gameModeComponent).color(Palette.MUTED.color());
        boolean collectiveSenderReply = entities.size() > 1;
        AtomicInteger successfullyChanges = new AtomicInteger(0);
        entities.forEach(entity -> {
            if (!(entity instanceof Player player)) return;

            if(player.setGameMode(gameMode)){
                if (entity == sender) {
                    sender.sendMessage(successSelf);
                } else {
                    player.sendMessage(
                            Component.translatable("gameMode.changed")
                                    .arguments(gameModeComponent)
                                    .color(Palette.MUTED.color())
                    );

                    if(!collectiveSenderReply) {
                        sender.sendMessage(Component.translatable(
                                "commands.gamemode.success.other",
                                Objects.requireNonNullElse(
                                        player.getDisplayName(),
                                        player.getName()
                                ),
                                gameModeComponent));
                    }
                }
                successfullyChanges.incrementAndGet();
            }else {
                if(entity == sender) {
                    sender.sendMessage(failedSelf);
                }
            }
        });
        if(collectiveSenderReply){
            sender.sendMessage(Component.translatable(
                    "commands.gamemode.success.other",
                    Component.text(successfullyChanges.get()).append(Component.translatable("entity.minecraft.player")),
                    gameModeComponent
            ));
        }
    }

    public static List<Command> getShortcutCommands() {
        return List.of(
                new ShortcutGameModeCommand("gms", GameMode.SURVIVAL),
                new ShortcutGameModeCommand("gm0", GameMode.SURVIVAL),
                new ShortcutGameModeCommand("gmc", GameMode.CREATIVE),
                new ShortcutGameModeCommand("gm1", GameMode.CREATIVE),
                new ShortcutGameModeCommand("gma", GameMode.ADVENTURE),
                new ShortcutGameModeCommand("gm2", GameMode.ADVENTURE),
                new ShortcutGameModeCommand("gmsp", GameMode.SPECTATOR),
                new ShortcutGameModeCommand("gm3", GameMode.SPECTATOR)
        );
    }

    private static class ExactGameModeCommand extends Command {

        private static final Map<GameMode, String[]> SHORTHAND_COMMANDS = Map.of(
                GameMode.SURVIVAL, new String[]{"s", "0"},
                GameMode.CREATIVE, new String[]{"c", "1"},
                GameMode.ADVENTURE, new String[]{"a", "2"},
                GameMode.SPECTATOR, new String[]{"sp", "3"}
        );

        public ExactGameModeCommand(GameMode gameMode) {
            super(gameMode.name().toLowerCase(Locale.ROOT), SHORTHAND_COMMANDS.get(gameMode));

            String formattedPermission = "minecraft.command.gamemode.%s".formatted(getName());

            setCondition(ExtraConditions.orOp(
                    ExtraConditions.hasPermission("minecraft.command.gamemode"),
                    ExtraConditions.hasPermission(formattedPermission)
            ));

            EntityFinder defaultEntityFinder = new EntityFinder();
            defaultEntityFinder.setTargetSelector(EntityFinder.TargetSelector.SELF);
            var playerArgument = playerArgument();
            playerArgument.setDefaultValue(defaultEntityFinder);

            addSyntax((sender, context) -> changeGameMode(sender, context.get(playerArgument), gameMode), playerArgument);
        }

    }

    public GameModeCommand() {
        super("gamemode");

        setCondition(ExtraConditions.orOp(ExtraConditions.hasPermission("minecraft.command.gamemode")));

        for (GameMode gameMode : GameMode.values()) {
            addSubcommand(new ExactGameModeCommand(gameMode));
        }

        MinecraftServer.getGlobalEventHandler().addChild(eventNode);
    }

}