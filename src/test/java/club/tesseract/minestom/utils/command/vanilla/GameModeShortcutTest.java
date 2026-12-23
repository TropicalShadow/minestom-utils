package club.tesseract.minestom.utils.command.vanilla;

import net.minestom.server.command.builder.suggestion.SuggestionEntry;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.GameMode;
import net.minestom.server.listener.TabCompleteListener;
import net.minestom.testing.Env;
import net.minestom.testing.EnvTest;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@EnvTest
class GameModeShortcutTest {

    private static final Map<String, GameMode> SHORTCUTS = Map.of(
            "gms", GameMode.SURVIVAL, "gm0", GameMode.SURVIVAL,
            "gmc", GameMode.CREATIVE, "gm1", GameMode.CREATIVE,
            "gma", GameMode.ADVENTURE, "gm2", GameMode.ADVENTURE,
            "gmsp", GameMode.SPECTATOR, "gm3", GameMode.SPECTATOR);

    @Test
    void shortcutsChangeTheNamedPlayerOrTheSender(Env env) {
        var instance = env.createFlatInstance();
        var sender = env.createPlayer(instance, new Pos(0, 42, 0));
        var target = env.createPlayer(instance, new Pos(5, 42, 0));
        sender.setPermissionLevel(4);
        var commands = env.process().command();
        GameModeCommand.getShortcutCommands().forEach(commands::register);

        SHORTCUTS.forEach((name, mode) -> {
            GameMode other = mode == GameMode.CREATIVE ? GameMode.SURVIVAL : GameMode.CREATIVE;
            sender.setGameMode(other);
            target.setGameMode(other);

            commands.execute(sender, name + " " + target.getUuid());
            assertEquals(mode, target.getGameMode(), "/" + name + " <player>");
            assertEquals(other, sender.getGameMode(), "/" + name + " <player> must leave the sender alone");

            commands.execute(sender, name);
            assertEquals(mode, sender.getGameMode(), "/" + name);

            var suggestion = TabCompleteListener.getSuggestion(sender, "/" + name + " ");
            assertNotNull(suggestion, "/" + name + " suggests nothing");
            assertTrue(suggestion.getEntries().stream().map(SuggestionEntry::getEntry).toList().contains(target.getUsername()));
        });
    }

    @Test
    void shortcutsNeedPermissionForOtherPlayersToo(Env env) {
        var instance = env.createFlatInstance();
        var sender = env.createPlayer(instance, new Pos(0, 42, 0));
        var target = env.createPlayer(instance, new Pos(5, 42, 0));
        target.setGameMode(GameMode.SURVIVAL);
        var commands = env.process().command();
        GameModeCommand.getShortcutCommands().forEach(commands::register);

        commands.execute(sender, "gmc " + target.getUuid());
        assertEquals(GameMode.SURVIVAL, target.getGameMode());
    }
}
