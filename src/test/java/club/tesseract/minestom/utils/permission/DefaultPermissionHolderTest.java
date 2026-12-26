package club.tesseract.minestom.utils.permission;

import club.tesseract.minestom.utils.permission.event.PlayerPermissionsRecalculateEvent;
import net.minestom.server.MinecraftServer;
import net.minestom.server.coordinate.Pos;
import net.minestom.testing.Env;
import net.minestom.testing.EnvTest;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@EnvTest
class DefaultPermissionHolderTest {
    @Test
    void burstPublishesFinalSnapshotWithNearestWildcard(Env env) throws InterruptedException {
        var player = env.createPlayer(env.createFlatInstance(), new Pos(0, 42, 0));
        var holder = new DefaultPermissionHolder(player);
        assertEquals(TriState.DEFAULT, holder.hasPermission("game.play"));
        var published = new CountDownLatch(1);
        MinecraftServer.getGlobalEventHandler().addListener(PlayerPermissionsRecalculateEvent.class, event -> {
            if (event.player() == player && holder.hasPermission("done") == TriState.FALSE)
                published.countDown();
        });
        holder.setPermission("*", true);
        holder.setPermission("game.*", false);
        holder.setPermission("game.play.*", true);
        holder.setPermission("game.play.join", false);
        holder.setPermission("game.play.join", true);
        holder.setPermission("done", false);
        assertTrue(published.await(5, TimeUnit.SECONDS));
        assertEquals(TriState.TRUE, holder.hasPermission("other"));
        assertEquals(TriState.FALSE, holder.hasPermission("game.admin"));
        assertEquals(TriState.TRUE, holder.hasPermission("GAME.play.watch"));
        assertEquals(TriState.TRUE, holder.hasPermission("game.play.join"));
    }
}
