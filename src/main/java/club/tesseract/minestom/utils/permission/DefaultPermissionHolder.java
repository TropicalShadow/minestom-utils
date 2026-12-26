package club.tesseract.minestom.utils.permission;

import club.tesseract.minestom.utils.permission.cache.PermissionCache;
import club.tesseract.minestom.utils.permission.event.PlayerPermissionsRecalculateEvent;
import club.tesseract.minestom.utils.permission.group.PermissionGroup;
import club.tesseract.minestom.utils.permission.group.PermissionGroupRegistry;
import net.kyori.adventure.text.Component;
import net.minestom.server.MinecraftServer;
import net.minestom.server.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ForkJoinPool;

public class DefaultPermissionHolder implements PermissionHolder {

    private final Player player;

    private final PermissionNode root = new PermissionNode();

    // Mutations and snapshot construction share this holder's monitor.
    private final Set<String> groupIds = new HashSet<>();
    private boolean scheduled;
    private boolean dirty;
    private volatile PermissionCache cache = new PermissionCache();

    public DefaultPermissionHolder(Player player) {
        this.player = player;
    }

    @Override
    public @Nullable String getSuffix() {
        return cache.suffix;
    }

    @Override
    public @Nullable String getPrefix() {
        return cache.prefix;
    }

    @Override
    public synchronized @NotNull CompletableFuture<SetPermissionResult> setPermission(String permission, Boolean value) {
        // TODO - correctly handle null value as unset permission node, remove from tree
        TriState state =
                Boolean.TRUE.equals(value) ? TriState.TRUE :
                        Boolean.FALSE.equals(value) ? TriState.FALSE :
                        TriState.DEFAULT;

        String normalized = permission.toLowerCase(Locale.ROOT);
        if (normalized.startsWith("group.")) {
            String groupId = normalized.substring("group.".length());
            PermissionGroup group = PermissionGroupRegistry.get(groupId);
            if (group != null) {
                if (state == TriState.TRUE) {
                    groupIds.add(group.getId().toLowerCase(Locale.ROOT));
                } else {
                    groupIds.remove(group.getId().toLowerCase(Locale.ROOT));
                }
                recalcAsync();
                return CompletableFuture.completedFuture(new SetPermissionResult(true, null, group));
            }
        }

        apply(root, normalized, state);

        recalcAsync();

        return CompletableFuture.completedFuture(
                new SetPermissionResult(true, null, null)
        );
    }

    private void apply(PermissionNode node, String permission, TriState value) {
        String[] parts = permission.split("\\.");

        for (String part : parts) {
            node = node.children.computeIfAbsent(part, ignored -> new PermissionNode());
        }

        node.value = value;
    }

    @Override
    public TriState hasPermission(String permission) {
        String normalized = permission.toLowerCase(Locale.ROOT);
        Map<String, TriState> perms = cache.permissions;

        // Direct match first
        TriState direct = perms.get(normalized);
        if (direct != null && direct != TriState.DEFAULT) {
            return direct;
        }

        if (perms.isEmpty()) return TriState.DEFAULT;
        for (int dot = normalized.lastIndexOf('.'); dot >= 0; dot = normalized.lastIndexOf('.', dot - 1)) {
            TriState parent = perms.get(normalized.substring(0, dot + 1).concat("*"));
            if (parent != null && parent != TriState.DEFAULT) return parent;
        }

        // Check global wildcard
        TriState globalWildcard = perms.get("*");
        if (globalWildcard != null && globalWildcard != TriState.DEFAULT) {
            return globalWildcard;
        }

        return direct != null ? direct : TriState.DEFAULT;
    }


    private void recalcAsync() {
        dirty = true;
        if (scheduled) return;
        scheduled = true;
        ForkJoinPool.commonPool().execute(this::recalculate);
    }

    private void recalculate() {
        try {
            synchronized (this) {
                dirty = false;
                rebuildCache();
            }
            MinecraftServer.getGlobalEventHandler().call(new PlayerPermissionsRecalculateEvent(player));
        } finally {
            synchronized (this) {
                scheduled = false;
                if (dirty) recalcAsync();
            }
        }
    }

    private void rebuildCache() {
        PermissionCache newCache = new PermissionCache();

        flattenTree(root, "", newCache.permissions);

        List<PermissionGroup> allGroups = collectAllGroups(resolveGroups());
        allGroups.sort(Comparator.comparingInt(PermissionGroup::getWeight));

        for (PermissionGroup group : allGroups) {
            flattenTree(group.getRoot(), "", newCache.permissions);
        }

        newCache.prefix = resolveMeta("prefix");
        newCache.suffix = resolveMeta("suffix");

        this.cache = newCache;
    }

    private List<PermissionGroup> collectAllGroups(List<PermissionGroup> topGroups) {
        Set<String> visited = new HashSet<>();
        List<PermissionGroup> all = new ArrayList<>();
        Deque<PermissionGroup> stack = new ArrayDeque<>(topGroups);
        while (!stack.isEmpty()) {
            PermissionGroup group = stack.pop();
            if (!visited.add(group.getId())) continue;
            all.add(group);
            for (PermissionGroup parent : group.getParents()) {
                stack.push(parent);
            }
        }
        return all;
    }

    private void flattenTree(PermissionNode node, String prefix, Map<String, TriState> out) {

        if (node == null) return;

        if (node.value != TriState.DEFAULT) {
            out.put(prefix.isEmpty() ? "*" : prefix, node.value);
        }

        for (Map.Entry<String, PermissionNode> entry : node.children.entrySet()) {

            String nextKey = prefix.isEmpty()
                    ? entry.getKey()
                    : prefix + "." + entry.getKey();

            flattenTree(entry.getValue(), nextKey, out);
        }
    }


    private String resolveMeta(String key) {

        String best = null;

        List<PermissionGroup> allGroups = collectAllGroups(resolveGroups());
        allGroups.sort((a, b) -> Integer.compare(b.getWeight(), a.getWeight()));

        for (PermissionGroup group : allGroups) {
            String value = group.getMeta(key);
            if (value != null) {
                best = value;
            }
        }

        return best;
    }

    private List<PermissionGroup> resolveGroups() {
        List<PermissionGroup> groups = new ArrayList<>();
        for (String id : groupIds) {
            PermissionGroup group = PermissionGroupRegistry.get(id);
            if (group != null) {
                groups.add(group);
            }
        }
        return groups;
    }

    @Override
    public @NotNull Component getName() {
        return player.getName();
    }

    @Override
    public @NotNull java.util.UUID getUuid() {
        return player.getUuid();
    }
}