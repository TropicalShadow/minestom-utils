package club.tesseract.minestom.utils.command.suggestion;

import net.kyori.adventure.text.Component;
import net.minestom.server.MinecraftServer;
import net.minestom.server.command.builder.arguments.minecraft.ArgumentEntity;
import net.minestom.server.command.builder.suggestion.Suggestion;
import net.minestom.server.command.builder.suggestion.SuggestionEntry;
import net.minestom.server.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * Helpers for server-side ({@code ask_server}) tab completion.
 *
 * <p>Minestom sends a callback's entries to the client as they are and the client asks again on every key press, so a
 * callback should only add what matches the token being typed, as vanilla's {@code SharedSuggestionProvider.suggest}
 * does. {@link #add} does that check.
 */
public final class Suggestions {

    private Suggestions() {
    }

    /**
     * The text being completed: the part of the input covered by the suggestion's range. Minestom counts the range
     * from the client's text, which has the leading slash its input does not, hence the one-off.
     */
    public static @NotNull String typed(@NotNull Suggestion suggestion) {
        String input = suggestion.getInput();
        int from = Math.clamp(suggestion.getStart() - 1L, 0, input.length());
        int to = Math.clamp((long) from + suggestion.getLength(), from, input.length());
        return input.substring(from, to);
    }

    /**
     * Vanilla's {@code SharedSuggestionProvider.matchesSubStr}, ignoring case: the candidate starts with the typed
     * text, or a part of it after {@code .}, {@code _} or {@code :} does ({@code stone} finds {@code minecraft:stone}
     * and {@code mossy_stone}).
     */
    public static boolean matches(@NotNull String typed, @NotNull String candidate) {
        if (typed.isEmpty()) return true;
        String needle = typed.toLowerCase(Locale.ROOT);
        String hay = candidate.toLowerCase(Locale.ROOT);
        for (int i = 0; ; ) {
            if (hay.startsWith(needle, i)) return true;
            int next = nextSeparator(hay, i);
            if (next < 0) return false;
            i = next + 1;
        }
    }

    /** Adds the candidate if it matches what is being typed. */
    public static void add(@NotNull Suggestion suggestion, @NotNull String candidate) {
        add(suggestion, candidate, null);
    }

    /** Adds the candidate, with a tooltip, if it matches what is being typed. */
    public static void add(@NotNull Suggestion suggestion, @NotNull String candidate, @Nullable Component tooltip) {
        if (matches(typed(suggestion), candidate)) suggestion.addEntry(new SuggestionEntry(candidate, tooltip));
    }

    /**
     * Makes an entity argument complete from the server's online players and the selectors it accepts.
     *
     * <p>Without a callback the client completes an entity argument from its own tab list, which on most servers holds
     * fake entries (layout columns, headers, NPCs). With one, Minestom marks the node {@code ask_server}, and the
     * client still parses selectors and names itself.
     */
    public static <T extends ArgumentEntity> @NotNull T onlinePlayers(@NotNull T argument) {
        argument.setSuggestionCallback((sender, context, suggestion) -> {
            add(suggestion, "@s");
            add(suggestion, "@p");
            add(suggestion, "@r");
            if (!argument.isOnlyPlayers()) add(suggestion, "@n");
            if (!argument.isOnlySingleEntity()) {
                add(suggestion, "@a");
                if (!argument.isOnlyPlayers()) add(suggestion, "@e");
            }
            for (Player player : MinecraftServer.getConnectionManager().getOnlinePlayers()) {
                add(suggestion, player.getUsername());
            }
        });
        return argument;
    }

    private static int nextSeparator(String candidate, int from) {
        int best = -1;
        for (char separator : new char[]{'.', '_', ':'}) {
            int at = candidate.indexOf(separator, from);
            if (at >= 0 && (best < 0 || at < best)) best = at;
        }
        return best;
    }
}
