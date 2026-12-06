package cz.proximitychat;

import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerAdvancementDoneEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public final class ProximityChat extends JavaPlugin implements Listener {
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();

    private int maximumDistance;
    private boolean consoleReceivesAll;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadSettings();
        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info("Enabled. Public messages use per-player simulation distance (maximum "
                + maximumDistance + " blocks). Private-message commands are untouched.");
    }

    private void loadSettings() {
        reloadConfig();
        maximumDistance = Math.max(1, getConfig().getInt("maximum-distance", 256));
        consoleReceivesAll = getConfig().getBoolean("console-receives-all", true);
    }

    /**
     * Paper fires AsyncChatEvent asynchronously. We cancel the normal broadcast and
     * perform all world/location checks on the server thread.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        event.setCancelled(true);

        UUID senderId = event.getPlayer().getUniqueId();
        Component message = event.message();
        Component displayName = event.getPlayer().displayName();
        ChatRenderer renderer = event.renderer();

        // Preserve recipients selected by other chat plugins (vanish, ignore, etc.).
        Set<UUID> originalRecipients = new HashSet<>();
        for (Audience viewer : event.viewers()) {
            if (viewer instanceof Player player) {
                originalRecipients.add(player.getUniqueId());
            }
        }
        originalRecipients.add(senderId);

        Bukkit.getScheduler().runTask(this, () -> {
            Player sender = Bukkit.getPlayer(senderId);
            if (sender == null || !sender.isOnline()) return;

            boolean global = sender.hasPermission("proximitychat.global");
            World world = sender.getWorld();
            Location origin = sender.getLocation();

            for (Player recipient : Bukkit.getOnlinePlayers()) {
                if (!originalRecipients.contains(recipient.getUniqueId())) continue;
                if (!recipient.getWorld().equals(world)) continue;
                if (recipient.getUniqueId().equals(senderId)
                        || recipient.hasPermission("proximitychat.bypass")
                        || global
                        || isInRange(sender, recipient, origin)) {
                    recipient.sendMessage(renderer.render(sender, displayName, message, recipient));
                }
            }

            if (consoleReceivesAll) {
                Audience console = Bukkit.getConsoleSender();
                console.sendMessage(renderer.render(sender, displayName, message, console));
            }
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onJoin(PlayerJoinEvent event) {
        String message = event.getJoinMessage();
        event.setJoinMessage(null);
        if (message == null || message.isEmpty()) return;
        sendLegacyToNearby(event.getPlayer(), message, true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onQuit(PlayerQuitEvent event) {
        String message = event.getQuitMessage();
        event.setQuitMessage(null);
        if (message == null || message.isEmpty()) return;
        sendLegacyToNearby(event.getPlayer(), message, false);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDeath(PlayerDeathEvent event) {
        String message = event.getDeathMessage();
        event.setDeathMessage(null);
        if (message == null || message.isEmpty()) return;
        sendLegacyToNearby(event.getEntity(), message, true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onAdvancement(PlayerAdvancementDoneEvent event) {
        Component message = event.message();
        event.message(null);
        if (message == null) return;
        sendComponentToNearby(event.getPlayer(), message, true);
    }

    private void sendLegacyToNearby(Player source, String legacyMessage, boolean includeSource) {
        sendComponentToNearby(source, LEGACY.deserialize(legacyMessage), includeSource);
    }

    private void sendComponentToNearby(Player source, Component message, boolean includeSource) {
        Location origin = source.getLocation();
        World world = source.getWorld();

        for (Player recipient : Bukkit.getOnlinePlayers()) {
            if (!recipient.getWorld().equals(world)) continue;
            if (!includeSource && recipient.getUniqueId().equals(source.getUniqueId())) continue;
            if (recipient.getUniqueId().equals(source.getUniqueId())
                    || recipient.hasPermission("proximitychat.bypass")
                    || isInRange(source, recipient, origin)) {
                recipient.sendMessage(message);
            }
        }
    }

    /**
     * Uses the smaller simulation distance of the two players. Simulation distance
     * is expressed in chunks, so one chunk is converted to 16 blocks. The comparison
     * is horizontal (X/Z), matching the chunk-based nature of simulation distance.
     */
    private boolean isInRange(Player source, Player recipient, Location origin) {
        int simulationChunks = Math.max(1,
                Math.min(source.getSimulationDistance(), recipient.getSimulationDistance()));
        double radius = Math.min(maximumDistance, simulationChunks * 16.0);
        Location target = recipient.getLocation();
        double dx = target.getX() - origin.getX();
        double dz = target.getZ() - origin.getZ();
        return dx * dx + dz * dz <= radius * radius;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!command.getName().equalsIgnoreCase("proximitychat")) return false;
        if (!sender.hasPermission("proximitychat.reload")) {
            sender.sendMessage("§cYou do not have permission to use this command.");
            return true;
        }
        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            loadSettings();
            sender.sendMessage("§aProximityChat reloaded. Maximum distance: " + maximumDistance + " blocks.");
            return true;
        }
        sender.sendMessage("§eUsage: /proximitychat reload");
        return true;
    }
}
