package club.tesseract.minestom.utils.instance.polar;

import net.minestom.server.MinecraftServer;
import net.minestom.server.instance.DynamicChunk;
import net.minestom.server.instance.InstanceContainer;
import net.minestom.server.network.NetworkBuffer;
import net.minestom.server.world.DimensionType;
import net.minestom.testing.Env;
import net.minestom.testing.EnvTest;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

@EnvTest
class PolarPaperWorldAccessTest {
    @Test
    void registrationDrainsPreloadedChunksOnlyOnce(Env env) {
        var world = new InstanceContainer(UUID.randomUUID(), DimensionType.OVERWORLD);
        var manager = MinecraftServer.getInstanceManager();
        var seen = new ArrayList<Double>();
        var access = new PolarPaperWorldAccess((instance, data) -> seen.add(data.x()));
        for (int i = 0; i < 2; i++) {
            var buffer = NetworkBuffer.resizableBuffer();
            buffer.write(NetworkBuffer.BYTE, (byte) 2);
            buffer.write(NetworkBuffer.VAR_INT, 1);
            buffer.write(NetworkBuffer.DOUBLE, i * 16.0);
            buffer.write(NetworkBuffer.DOUBLE, 0.0);
            buffer.write(NetworkBuffer.DOUBLE, 0.0);
            buffer.write(NetworkBuffer.FLOAT, 0f);
            buffer.write(NetworkBuffer.FLOAT, 0f);
            buffer.write(NetworkBuffer.BYTE_ARRAY, new byte[0]);
            access.loadChunkData(new DynamicChunk(world, i, 0), buffer);
        }
        manager.registerInstance(world);
        env.tick();
        assertEquals(List.of(0.0, 16.0), seen);
        manager.unregisterInstance(world);
        manager.registerInstance(world);
        env.tick();
        assertEquals(2, seen.size());
    }
}
