package club.tesseract.minestom.utils.instance.polar;

import club.tesseract.minestom.utils.entity.EntityData;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import net.hollowcube.polar.PolarWorldAccess;
import net.minestom.server.event.instance.InstanceRegisterEvent;
import net.minestom.server.event.EventListener;
import net.minestom.server.instance.Chunk;
import net.minestom.server.instance.Instance;
import net.minestom.server.network.NetworkBuffer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;


@Slf4j
public class PolarPaperWorldAccess implements PolarWorldAccess {

    private static final byte CURRENT_FEATURE_VERSION = 2;
    private final Map<Instance, List<EntityData>> pending = new WeakHashMap<>();
    @Setter
    private EntityCreator entityCreator;

    public PolarPaperWorldAccess(EntityCreator entityCreator) {
        this.entityCreator = entityCreator;
    }

    public PolarPaperWorldAccess() {
        this(new BasicEntityCreator());
    }


    @Override
    public void loadChunkData(@NotNull Chunk chunk, @Nullable NetworkBuffer userData) {
        if (userData == null) return;
        byte FEATURE_VERSION = userData.read(NetworkBuffer.BYTE);
        if (FEATURE_VERSION != CURRENT_FEATURE_VERSION) {
            log.warn("Polar Paper World Access: Unsupported feature version: {}", FEATURE_VERSION);
        }

        List<EntityData> entities = readEntities(userData);
        if (entities.isEmpty()) return;
        Instance instance = chunk.getInstance();
        synchronized (pending) {
            List<EntityData> batch = pending.get(instance);
            if (batch != null) {
                batch.addAll(entities);
                return;
            }
            pending.put(instance, entities);
        }
        if (!instance.isRegistered()) {
            var listener = EventListener.builder(InstanceRegisterEvent.class)
                    .expireCount(1)
                    .handler(event -> scheduleBatch(event.getInstance()))
                    .build();
            instance.eventNode().addListener(listener);
            // Registration can race listener installation.
            if (!instance.isRegistered()) return;
            instance.eventNode().removeListener(listener);
        }
        scheduleBatch(instance);
    }

    private void scheduleBatch(Instance instance) {
        instance.scheduleNextTick(world -> {
            List<EntityData> batch;
            synchronized (pending) {
                batch = pending.remove(world);
            }
            if (batch == null) return;
            for (EntityData data : batch) entityCreator.apply(world, data);
        });
    }

    List<EntityData> readEntities(NetworkBuffer userData) {
        int entities = userData.read(NetworkBuffer.VAR_INT);
        if (entities == 0) return List.of();
        log.debug("Polar Paper World Access: {} entities", entities);
        List<EntityData> entityDataList = new ArrayList<>(entities);
        for (int i = 0; i < entities; i++) {
            try {
                double x = userData.read(NetworkBuffer.DOUBLE);
                double y = userData.read(NetworkBuffer.DOUBLE);
                double z = userData.read(NetworkBuffer.DOUBLE);
                float yaw = userData.read(NetworkBuffer.FLOAT);
                float pitch = userData.read(NetworkBuffer.FLOAT);
                byte[] data = userData.read(NetworkBuffer.BYTE_ARRAY);
                EntityData entityData = new EntityData(x, y, z, yaw, pitch, data);
                entityDataList.add(entityData);
            } catch (Exception ex) {
                log.warn("Polar Paper World Access: Failed to read entity", ex);
            }
        }
        return entityDataList;
    }

}
