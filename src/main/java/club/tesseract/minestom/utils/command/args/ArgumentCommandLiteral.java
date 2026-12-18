package club.tesseract.minestom.utils.command.args;

import club.tesseract.minestom.utils.command.suggestion.Suggestions;
import net.minestom.server.MinecraftServer;
import net.minestom.server.command.ArgumentParserType;
import net.minestom.server.command.CommandSender;
import net.minestom.server.command.builder.CommandDispatcher;
import net.minestom.server.command.builder.CommandResult;
import net.minestom.server.command.builder.arguments.Argument;
import net.minestom.server.command.builder.exception.ArgumentSyntaxException;
import net.minestom.server.command.builder.Command;
import net.minestom.server.command.builder.condition.CommandCondition;
import org.jetbrains.annotations.NotNull;

import static net.minestom.server.command.builder.arguments.ArgumentCommand.INVALID_COMMAND_ERROR;

public class ArgumentCommandLiteral extends Argument<@NotNull CommandResult> {

    public ArgumentCommandLiteral(String id) {
        super(id, true, true);


        // Only the command name (the first word), and only commands the sender may see, as the client's own command
        // tree does.
        setSuggestionCallback((sender, context, suggestion) -> {
            String raw = context.getRaw(this);
            if (raw != null && raw.stripLeading().contains(" ")) return;
            for (Command command : MinecraftServer.getCommandManager().getDispatcher().getCommands()) {
                CommandCondition condition = command.getCondition();
                if (condition == null || condition.canUse(sender, null)) Suggestions.add(suggestion, command.getName());
            }
        });
    }

    @Override
    public CommandResult parse(@NotNull CommandSender sender, String input) throws ArgumentSyntaxException {
        final String commandString = input.trim();
        CommandDispatcher dispatcher = MinecraftServer.getCommandManager().getDispatcher();
        CommandResult result = dispatcher.parse(sender, commandString);

        if (result.getType() != CommandResult.Type.SUCCESS)
            throw new ArgumentSyntaxException("Invalid command", input, INVALID_COMMAND_ERROR);

        return result;
    }

    @Override
    public ArgumentParserType parser() {
        return null;
    }
}
