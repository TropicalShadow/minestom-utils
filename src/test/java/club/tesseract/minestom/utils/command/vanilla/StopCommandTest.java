package club.tesseract.minestom.utils.command.vanilla;

import club.tesseract.minestom.utils.command.CommandCategory;
import club.tesseract.minestom.utils.command.CommandRegistry;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.minestom.server.MinecraftServer;
import net.minestom.server.command.CommandSender;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Player;
import net.minestom.server.network.packet.server.play.SystemChatPacket;
import net.minestom.testing.Collector;
import net.minestom.testing.Env;
import net.minestom.testing.EnvTest;
import net.minestom.testing.TestConnection;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

@EnvTest
class StopCommandTest {

    private record TestPlayer(Player player, TestConnection connection) { }

    private static TestPlayer player(Env env) {
        TestConnection connection = env.createConnection();
        Player player = connection.connect(env.createFlatInstance(), new Pos(0, 42, 0));
        player.setPermissionLevel(4);
        return new TestPlayer(player, connection);
    }

    private static StopCommand register(Runnable graceful, Runnable immediate, AtomicLong clock) {
        StopCommand command = new StopCommand(graceful, immediate, clock::get);
        MinecraftServer.getCommandManager().register(command);
        return command;
    }

    private static List<Component> messages(Collector<SystemChatPacket> packets) {
        return packets.collect().stream().map(SystemChatPacket::message).toList();
    }

    private static List<ClickEvent> clickEvents(Component component) {
        List<ClickEvent> events = new ArrayList<>();
        collectClickEvents(component, events);
        return events;
    }

    private static void collectClickEvents(Component component, List<ClickEvent> events) {
        ClickEvent<?> click = component.clickEvent();
        if (click != null) events.add(click);
        component.children().forEach(child -> collectClickEvents(child, events));
    }

    private static void execute(CommandSender sender, String input) {
        MinecraftServer.getCommandManager().execute(sender, input);
    }

    @Test
    void bareStopPromptsPlayerAndConfirmRunsGracefulAction(Env env) {
        AtomicInteger graceful = new AtomicInteger();
        AtomicInteger immediate = new AtomicInteger();
        AtomicLong clock = new AtomicLong(100);
        TestPlayer testPlayer = player(env);
        Collector<SystemChatPacket> packets = testPlayer.connection().trackIncoming(SystemChatPacket.class);
        register(graceful::incrementAndGet, immediate::incrementAndGet, clock);

        execute(testPlayer.player(), "stop");

        assertEquals(0, graceful.get());
        List<ClickEvent> clicks = messages(packets).stream().flatMap(c -> clickEvents(c).stream()).toList();
        assertEquals(List.of("/stop confirm", "/stop cancel"), clicks.stream()
                .filter(click -> click.action() == ClickEvent.Action.RUN_COMMAND)
                .map(click -> ((ClickEvent.Payload.Text) click.payload()).value()).toList());

        execute(testPlayer.player(), "stop confirm");

        assertEquals(1, graceful.get());
        assertEquals(0, immediate.get());
    }

    @Test
    void immediateStopPromptsPlayerAndConfirmRunsImmediateAction(Env env) {
        AtomicInteger graceful = new AtomicInteger();
        AtomicInteger immediate = new AtomicInteger();
        TestPlayer testPlayer = player(env);
        Collector<SystemChatPacket> packets = testPlayer.connection().trackIncoming(SystemChatPacket.class);
        register(graceful::incrementAndGet, immediate::incrementAndGet, new AtomicLong(100));

        execute(testPlayer.player(), "stop immediate");

        List<ClickEvent> clicks = messages(packets).stream().flatMap(c -> clickEvents(c).stream()).toList();
        assertTrue(clicks.stream().anyMatch(click -> click.action() == ClickEvent.Action.RUN_COMMAND
                && ((ClickEvent.Payload.Text) click.payload()).value().equals("/stop confirm")));
        execute(testPlayer.player(), "stop confirm");

        assertEquals(0, graceful.get());
        assertEquals(1, immediate.get());
    }

    @Test
    void cancellationClearsPendingStopWithoutRunningAnAction(Env env) {
        AtomicInteger actions = new AtomicInteger();
        Player player = player(env).player();
        register(actions::incrementAndGet, actions::incrementAndGet, new AtomicLong(100));

        execute(player, "stop");
        execute(player, "stop cancel");
        execute(player, "stop confirm");

        assertEquals(0, actions.get());
    }

    @Test
    void expiredConfirmationDoesNotRunAnAction(Env env) {
        AtomicInteger actions = new AtomicInteger();
        AtomicLong clock = new AtomicLong(100);
        TestPlayer testPlayer = player(env);
        Collector<SystemChatPacket> packets = testPlayer.connection().trackIncoming(SystemChatPacket.class);
        register(actions::incrementAndGet, actions::incrementAndGet, clock);

        execute(testPlayer.player(), "stop");
        clock.addAndGet(30_001);
        execute(testPlayer.player(), "stop confirm");

        assertEquals(0, actions.get());
        assertTrue(messages(packets).stream().anyMatch(message -> message.toString().toLowerCase().contains("expired")));
    }

    @Test
    void confirmationIsConsumedAndPermissionIsRechecked(Env env) {
        AtomicInteger actions = new AtomicInteger();
        Player player = player(env).player();
        register(actions::incrementAndGet, actions::incrementAndGet, new AtomicLong(100));

        execute(player, "stop");
        player.setPermissionLevel(0);
        execute(player, "stop confirm");
        assertEquals(0, actions.get());

        player.setPermissionLevel(4);
        execute(player, "stop confirm");
        assertEquals(0, actions.get());

        execute(player, "stop immediate");
        execute(player, "stop confirm");
        execute(player, "stop confirm");
        assertEquals(1, actions.get());
    }

    @Test
    void consoleRunsSelectedActionWithoutPrompt(Env env) {
        AtomicInteger graceful = new AtomicInteger();
        AtomicInteger immediate = new AtomicInteger();
        register(graceful::incrementAndGet, immediate::incrementAndGet, new AtomicLong(100));

        execute(MinecraftServer.getCommandManager().getConsoleSender(), "stop");
        execute(MinecraftServer.getCommandManager().getConsoleSender(), "stop immediate");

        assertEquals(1, graceful.get());
        assertEquals(1, immediate.get());
    }

    @Test
    void defaultStopActionAnnouncesAndSchedulesDirectMinestomStop() {
        AtomicReference<Runnable> scheduled = new AtomicReference<>();
        AtomicInteger stopped = new AtomicInteger();
        AtomicInteger announced = new AtomicInteger();

        Runnable action = StopCommand.defaultStopAction(scheduled::set, stopped::incrementAndGet,
                announced::incrementAndGet);

        action.run();

        assertEquals(1, announced.get());
        assertEquals(0, stopped.get());
        assertNotNull(scheduled.get());
        scheduled.get().run();
        assertEquals(1, stopped.get());
    }

    @Test
    void commandRegistryPassesConfiguredActionsToStopCommand(Env env) {
        AtomicInteger graceful = new AtomicInteger();
        AtomicInteger immediate = new AtomicInteger();
        CommandRegistry.reset();
        try {
            CommandRegistry.configureStopActions(graceful::incrementAndGet, immediate::incrementAndGet);
            CommandRegistry.initialize();
            StopCommand command = CommandRegistry.getCommandsByCategory(CommandCategory.ADMIN).stream()
                    .filter(StopCommand.class::isInstance)
                    .map(StopCommand.class::cast)
                    .findFirst().orElseThrow();
            MinecraftServer.getCommandManager().register(command);

            execute(MinecraftServer.getCommandManager().getConsoleSender(), "stop");
            execute(MinecraftServer.getCommandManager().getConsoleSender(), "stop immediate");

            assertEquals(1, graceful.get());
            assertEquals(1, immediate.get());
        } finally {
            CommandRegistry.reset();
        }
    }

}
