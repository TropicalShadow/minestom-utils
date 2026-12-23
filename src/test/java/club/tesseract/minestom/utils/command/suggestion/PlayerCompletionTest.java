package club.tesseract.minestom.utils.command.suggestion;

import club.tesseract.minestom.utils.command.HealCommand;
import club.tesseract.minestom.utils.command.StatsCommand;
import club.tesseract.minestom.utils.command.vanilla.*;
import net.minestom.server.command.builder.Command;
import net.minestom.server.command.builder.CommandSyntax;
import net.minestom.server.command.builder.arguments.Argument;
import net.minestom.server.command.builder.arguments.minecraft.SuggestionType;
import net.minestom.server.command.builder.suggestion.SuggestionEntry;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Player;
import net.minestom.server.listener.TabCompleteListener;
import net.minestom.testing.Env;
import net.minestom.testing.EnvTest;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

@EnvTest
class PlayerCompletionTest {

    /** Without GameModeCommand: its static event node can only be attached once per JVM. */
    private static List<Command> commands() {
        return List.of(new HealCommand(), new StatsCommand(), new GiveItemCommand(), new KillCommand(),
                new TeleportCommand(), new ClearItemCommand(), new PlaySoundCommand());
    }

    private static Player operator(Env env) {
        var player = env.createPlayer(env.createFlatInstance(), new Pos(0, 42, 0));
        player.setPermissionLevel(4);
        return player;
    }

    @Test
    void everyPlayerArgumentSuggestsOnlinePlayers(Env env) {
        var player = operator(env);
        String name = player.getUsername();
        commands().forEach(env.process().command()::register);

        for (String base : List.of("heal ", "stats player ", "give ", "kill ", "tp ", "tp " + name + " ",
                "clear ", "playsound minecraft:entity.mule.eat 1 ")) {
            for (String input : List.of(base, base + name.substring(0, 2))) {
                var suggestion = TabCompleteListener.getSuggestion(player, "/" + input);
                assertNotNull(suggestion, "no answer for '" + input + "'");
                assertTrue(suggestion.getEntries().stream().map(SuggestionEntry::getEntry).toList().contains(name),
                        "player missing for '" + input + "'");
            }
        }
    }

    /**
     * The client keeps one pending server request: a second ask_server argument in the same position cancels the
     * first, and a cancelled request leaves the player with no suggestions at all.
     */
    @Test
    void onlyOneArgumentPerPositionAsksTheServer(Env env) {
        commands().forEach(PlayerCompletionTest::assertOneAskServerPerPosition);
    }

    private static void assertOneAskServerPerPosition(Command command) {
        Map<List<String>, Set<String>> asking = new HashMap<>();
        for (CommandSyntax syntax : command.getSyntaxes()) {
            List<String> before = new ArrayList<>();
            for (Argument<?> argument : syntax.getArguments()) {
                if (argument.suggestionType() == SuggestionType.ASK_SERVER) {
                    asking.computeIfAbsent(List.copyOf(before), _ -> new TreeSet<>()).add(argument.getId());
                }
                before.add(argument.getId());
            }
        }
        asking.forEach((before, ids) ->
                assertEquals(1, ids.size(), "/" + command.getName() + " after " + before + ": " + ids));
        command.getSubcommands().forEach(PlayerCompletionTest::assertOneAskServerPerPosition);
    }

    @Test
    void teleportsToOnePlayerButNotToSeveral(Env env) {
        var player = operator(env);
        var other = env.createPlayer(player.getInstance(), new Pos(10, 42, 10));
        env.process().command().register(new TeleportCommand());

        env.process().command().execute(player, "tp @a");
        assertEquals(new Pos(0, 42, 0), player.getPosition());

        env.process().command().execute(player, "tp " + other.getUuid());
        assertEquals(other.getPosition(), player.getPosition());
    }
}
