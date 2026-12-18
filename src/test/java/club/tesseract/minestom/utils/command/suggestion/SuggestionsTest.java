package club.tesseract.minestom.utils.command.suggestion;

import club.tesseract.minestom.utils.command.args.ArgumentSound;
import club.tesseract.minestom.utils.command.args.PlayerArgument;
import net.minestom.server.MinecraftServer;
import net.minestom.server.command.builder.CommandContext;
import net.minestom.server.command.builder.arguments.Argument;
import net.minestom.server.command.builder.arguments.ArgumentType;
import net.minestom.server.command.builder.arguments.minecraft.SuggestionType;
import net.minestom.server.command.builder.suggestion.Suggestion;
import net.minestom.server.command.builder.suggestion.SuggestionEntry;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SuggestionsTest {

    @BeforeAll
    static void server() {
        if (MinecraftServer.process() == null) MinecraftServer.init();
    }

    /** Built the way Minestom's CommandParserImpl builds it: input without the slash, range over the last token. */
    private static Suggestion suggestion(String input) {
        int lastSpace = input.lastIndexOf(' ');
        return new Suggestion(input, lastSpace + 2, input.length() - lastSpace - 1);
    }

    private static List<String> suggest(Argument<?> argument, String input) {
        Suggestion suggestion = suggestion(input);
        argument.getSuggestionCallback().apply(null, new CommandContext(input), suggestion);
        return suggestion.getEntries().stream().map(SuggestionEntry::getEntry).toList();
    }

    @Test
    void typedIsTheLastToken() {
        assertEquals("Ste", Suggestions.typed(suggestion("tp Ste")));
        assertEquals("", Suggestions.typed(suggestion("tp ")));
    }

    @Test
    void matchesLikeVanilla() {
        assertTrue(Suggestions.matches("", "anything"));
        assertTrue(Suggestions.matches("ste", "Steve"));
        assertTrue(Suggestions.matches("stone", "minecraft:stone"));
        assertTrue(Suggestions.matches("stone", "mossy_stone"));
        assertTrue(Suggestions.matches("mule", "minecraft:entity.mule.eat"));
        assertFalse(Suggestions.matches("stone", "limestone"));
        assertFalse(Suggestions.matches("zz", "Steve"));
    }

    @Test
    void addSkipsWhatDoesNotMatch() {
        Suggestion suggestion = suggestion("msg st");
        Suggestions.add(suggestion, "Steve");
        Suggestions.add(suggestion, "Alex");
        assertEquals(List.of("Steve"), suggestion.getEntries().stream().map(SuggestionEntry::getEntry).toList());
    }

    @Test
    void entityArgumentsAskTheServerInsteadOfTheClientTabList() {
        var player = new PlayerArgument("player", true);
        assertEquals(SuggestionType.ASK_SERVER, player.suggestionType());
        assertEquals(List.of("@s", "@p", "@r"), suggest(player, "stats "), "no players online in unit tests");
        assertEquals(List.of("@a"), suggest(new PlayerArgument("players", false), "clear @a"));

        var entities = Suggestions.onlinePlayers(ArgumentType.Entity("targets").onlyPlayers(false).singleEntity(false));
        assertEquals(List.of("@s", "@p", "@r", "@n", "@a", "@e"), suggest(entities, "kill @"));
    }

    @Test
    void soundSuggestionsFollowTheTypedToken() {
        var sound = new ArgumentSound("sound");
        List<String> mule = suggest(sound, "playsound mule");
        assertFalse(mule.isEmpty());
        assertTrue(mule.stream().allMatch(id -> id.contains("mule")), mule.toString());
        assertTrue(mule.contains("minecraft:entity.mule.eat"));
        assertEquals(List.of(), suggest(sound, "playsound zzzz"));
    }
}
