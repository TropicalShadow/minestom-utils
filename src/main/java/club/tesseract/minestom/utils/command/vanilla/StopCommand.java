package club.tesseract.minestom.utils.command.vanilla;

import club.tesseract.minestom.utils.command.CommandCategory;
import club.tesseract.minestom.utils.command.CommandMetadata;
import club.tesseract.minestom.utils.command.condition.ExtraConditions;
import club.tesseract.minestom.utils.misc.Palette;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.minestom.server.MinecraftServer;
import net.minestom.server.command.CommandSender;
import net.minestom.server.command.builder.Command;
import net.minestom.server.entity.Player;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

@CommandMetadata(
        categories = {CommandCategory.ADMIN, CommandCategory.SERVER, CommandCategory.VANILLA},
        description = "Stops the server"
)
public class StopCommand extends Command {

    private static final long CONFIRMATION_LIFETIME_MS = 30_000L;
    private static final String STOP_PERMISSION = "minecraft.command.stop";
    private final Runnable gracefulStop;
    private final Runnable immediateStop;
    private final LongSupplier clock;
    private final ConcurrentMap<UUID, PendingStop> pendingStops = new ConcurrentHashMap<>();

    private record PendingStop(Runnable action, long expiresAtMs) { }

    public StopCommand() {
        this(defaultStopAction(), directStop(), System::currentTimeMillis);
    }

    public StopCommand(Runnable gracefulStop, Runnable immediateStop) {
        this(gracefulStop, immediateStop, System::currentTimeMillis);
    }

    StopCommand(Runnable gracefulStop, Runnable immediateStop, LongSupplier clock) {
        super("stop");
        this.gracefulStop = java.util.Objects.requireNonNull(gracefulStop, "gracefulStop");
        this.immediateStop = java.util.Objects.requireNonNull(immediateStop, "immediateStop");
        this.clock = java.util.Objects.requireNonNull(clock, "clock");

        // Check permissions in each executor rather than on the command itself so a denied
        // confirmation can consume its pending action instead of leaving a replayable prompt.
        setCondition(ExtraConditions.alwaysTrue());
        setDefaultExecutor((sender, _) -> requestStop(sender, this.gracefulStop, false));
        addSyntax((sender, _) -> requestStop(sender, this.immediateStop, true), "immediate");
        addSyntax((sender, _) -> confirm(sender), "confirm");
        addSyntax((sender, _) -> cancel(sender), "cancel");
    }

    private static Runnable directStop() {
        return () -> Thread.startVirtualThread(MinecraftServer::stopCleanly);
    }

    private static Runnable defaultStopAction() {
        return defaultStopAction(Thread::startVirtualThread, MinecraftServer::stopCleanly, StopCommand::announceStop);
    }

    static Runnable defaultStopAction(Consumer<Runnable> asyncRunner, Runnable stop, Runnable announce) {
        return () -> {
            announce.run();
            asyncRunner.accept(stop);
        };
    }

    private static void announceStop() {
        net.minestom.server.adventure.audience.PacketGroupingAudience
                .of(MinecraftServer.getConnectionManager().getOnlinePlayers())
                .sendMessage(Component.text("Stopping the server...", Palette.WARNING.color()));
    }

    private void requestStop(CommandSender sender, Runnable action, boolean immediate) {
        if (!mayStop(sender)) {
            sender.sendMessage(Component.text("You do not have permission to stop the server.", Palette.ERROR.color()));
            return;
        }
        if (!(sender instanceof Player player)) {
            action.run();
            return;
        }
        long now = clock.getAsLong();
        pendingStops.put(player.getUuid(), new PendingStop(action, now + CONFIRMATION_LIFETIME_MS));
        String description = immediate ? "Stop the server immediately?" : "Gracefully stop the server?";
        Component confirm = Component.text("[Confirm]", Palette.SUCCESS.color())
                .clickEvent(ClickEvent.runCommand("/stop confirm"))
                .hoverEvent(HoverEvent.showText(Component.text("Confirm: " + description, Palette.MUTED.color())));
        Component cancel = Component.text("[Cancel]", Palette.ERROR.color())
                .clickEvent(ClickEvent.runCommand("/stop cancel"))
                .hoverEvent(HoverEvent.showText(Component.text("Cancel the stop request", Palette.MUTED.color())));
        player.sendMessage(Component.text(description, Palette.WARNING.color())
                .append(Component.newline())
                .append(confirm)
                .append(Component.space())
                .append(cancel));
    }

    private void confirm(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("There is no pending stop confirmation.", Palette.ERROR.color()));
            return;
        }
        if (!mayStop(sender)) {
            pendingStops.remove(player.getUuid());
            player.sendMessage(Component.text("You do not have permission to stop the server.", Palette.ERROR.color()));
            return;
        }
        PendingStop pending = pendingStops.remove(player.getUuid());
        if (pending == null) {
            player.sendMessage(Component.text("There is no pending stop confirmation.", Palette.ERROR.color()));
            return;
        }
        if (clock.getAsLong() >= pending.expiresAtMs()) {
            player.sendMessage(Component.text("That stop confirmation expired.", Palette.ERROR.color()));
            return;
        }
        pending.action().run();
    }

    private void cancel(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("There is no pending stop confirmation.", Palette.ERROR.color()));
            return;
        }
        if (!mayStop(sender)) {
            pendingStops.remove(player.getUuid());
            player.sendMessage(Component.text("You do not have permission to stop the server.", Palette.ERROR.color()));
            return;
        }
        if (pendingStops.remove(player.getUuid()) == null) {
            player.sendMessage(Component.text("There is no pending stop confirmation.", Palette.ERROR.color()));
            return;
        }
        player.sendMessage(Component.text("Stop cancelled.", Palette.MUTED.color()));
    }

    private static boolean mayStop(CommandSender sender) {
        return ExtraConditions.orOp(ExtraConditions.hasPermission(STOP_PERMISSION)).canUse(sender, "stop");
    }
}
