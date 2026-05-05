package net.enelson.sopabyssreturn;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import me.clip.placeholderapi.PlaceholderAPI;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.StringUtil;

public final class SopAbyssReturn extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {
    private final Map<String, WorldRule> worldRules = new HashMap<String, WorldRule>();
    private String bypassPermission;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        reloadPluginState();
        Bukkit.getPluginManager().registerEvents(this, this);
        if (getCommand("sopabyssreturn") != null) {
            getCommand("sopabyssreturn").setExecutor(this);
            getCommand("sopabyssreturn").setTabCompleter(this);
        }
    }

    public void reloadPluginState() {
        reloadConfig();
        this.bypassPermission = getConfig().getString("settings.bypass-permission", "sopabyssreturn.bypass");
        this.worldRules.clear();

        ConfigurationSection section = getConfig().getConfigurationSection("worlds");
        if (section == null) {
            return;
        }

        for (String worldName : section.getKeys(false)) {
            ConfigurationSection worldSection = section.getConfigurationSection(worldName);
            if (worldSection == null) {
                continue;
            }

            this.worldRules.put(worldName.toLowerCase(Locale.ROOT), new WorldRule(
                    worldSection.getBoolean("enabled", true),
                    worldSection.getInt("min-y", 0),
                    worldSection.getString("destination", ""),
                    new ArrayList<String>(worldSection.getStringList("commands"))));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlayerMove(PlayerMoveEvent event) {
        if (event.getTo() == null) {
            return;
        }
        if (event.getFrom().getBlockY() == event.getTo().getBlockY()) {
            return;
        }

        Player player = event.getPlayer();
        if (player.hasPermission(this.bypassPermission)) {
            return;
        }

        WorldRule rule = this.worldRules.get(player.getWorld().getName().toLowerCase(Locale.ROOT));
        if (rule == null || !rule.enabled || event.getTo().getY() >= rule.minY) {
            return;
        }

        Location destination = deserializeLocation(rule.destination);
        if (destination == null) {
            return;
        }

        player.teleport(destination);
        executeCommands(player, destination, rule.commands);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("sopabyssreturn.admin") && !sender.isOp()) {
            return true;
        }

        if (args.length == 1 && "reload".equalsIgnoreCase(args[0])) {
            reloadPluginState();
            sender.sendMessage(message(sender, "reload", null));
            return true;
        }

        if (args.length >= 1 && "setdestination".equalsIgnoreCase(args[0])) {
            if (!(sender instanceof Player)) {
                sender.sendMessage(message(sender, "player-only", null));
                return true;
            }
            if (args.length < 2) {
                sender.sendMessage(message(sender, "world-required", null));
                return true;
            }

            String worldName = args[1];
            ConfigurationSection worldSection = getConfig().getConfigurationSection("worlds." + worldName);
            if (worldSection == null) {
                sender.sendMessage(message(sender, "world-not-configured", replacements("world", worldName)));
                return true;
            }

            Player player = (Player) sender;
            getConfig().set("worlds." + worldName + ".destination", serializeLocation(player.getLocation()));
            saveConfig();
            reloadPluginState();
            sender.sendMessage(message(sender, "destination-set", replacements("world", worldName)));
            return true;
        }

        sender.sendMessage(ChatColor.YELLOW + "/" + label + " reload");
        sender.sendMessage(ChatColor.YELLOW + "/" + label + " setdestination <world>");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> completions = new ArrayList<String>();
        if (args.length == 1) {
            StringUtil.copyPartialMatches(args[0], listOf("reload", "setdestination"), completions);
            return completions;
        }
        if (args.length == 2 && "setdestination".equalsIgnoreCase(args[0])) {
            ConfigurationSection section = getConfig().getConfigurationSection("worlds");
            if (section != null) {
                StringUtil.copyPartialMatches(args[1], new ArrayList<String>(section.getKeys(false)), completions);
            }
        }
        return completions;
    }

    private void executeCommands(Player player, Location destination, List<String> commands) {
        for (String rawCommand : commands) {
            String resolved = applyPlaceholders(player, rawCommand, replacements(
                    "player_name", player.getName(),
                    "player", player.getName(),
                    "world", player.getWorld().getName(),
                    "trigger_world", player.getWorld().getName(),
                    "destination_world", destination.getWorld() == null ? "" : destination.getWorld().getName(),
                    "destination_x", Double.toString(destination.getX()),
                    "destination_y", Double.toString(destination.getY()),
                    "destination_z", Double.toString(destination.getZ())
            ));
            if (resolved == null || resolved.trim().isEmpty()) {
                continue;
            }

            if (resolved.startsWith("[player] ")) {
                Bukkit.dispatchCommand(player, resolved.substring(9));
            } else if (resolved.startsWith("[console] ")) {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), resolved.substring(10));
            } else {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), resolved);
            }
        }
    }

    private String message(CommandSender sender, String key, Map<String, String> replacements) {
        String raw = getConfig().getString("messages." + key, "");
        if (sender instanceof Player) {
            return color(applyPlaceholders((Player) sender, raw, replacements));
        }
        return color(applyReplacements(raw, replacements));
    }

    private String applyPlaceholders(Player player, String input, Map<String, String> replacements) {
        String resolved = applyReplacements(input, replacements);
        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            resolved = PlaceholderAPI.setPlaceholders(player, resolved);
            resolved = applyReplacements(resolved, replacements);
        }
        return resolved;
    }

    private String applyReplacements(String input, Map<String, String> replacements) {
        String resolved = input == null ? "" : input;
        if (replacements == null) {
            return resolved;
        }
        for (Map.Entry<String, String> entry : replacements.entrySet()) {
            resolved = resolved.replace("%" + entry.getKey() + "%", entry.getValue());
        }
        return resolved;
    }

    private Map<String, String> replacements(String... values) {
        Map<String, String> replacements = new HashMap<String, String>();
        for (int index = 0; index + 1 < values.length; index += 2) {
            replacements.put(values[index], values[index + 1]);
        }
        return replacements;
    }

    private List<String> listOf(String first, String second) {
        List<String> values = new ArrayList<String>();
        values.add(first);
        values.add(second);
        return values;
    }

    private String color(String input) {
        return ChatColor.translateAlternateColorCodes('&', input == null ? "" : input);
    }

    private String serializeLocation(Location location) {
        return location.getWorld().getName()
                + "," + location.getX()
                + "," + location.getY()
                + "," + location.getZ()
                + "," + location.getYaw()
                + "," + location.getPitch();
    }

    private Location deserializeLocation(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        String[] split = value.split(",");
        if (split.length < 6) {
            return null;
        }

        World world = Bukkit.getWorld(split[0]);
        if (world == null) {
            return null;
        }

        try {
            return new Location(
                    world,
                    Double.parseDouble(split[1]),
                    Double.parseDouble(split[2]),
                    Double.parseDouble(split[3]),
                    Float.parseFloat(split[4]),
                    Float.parseFloat(split[5]));
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private static final class WorldRule {
        private final boolean enabled;
        private final int minY;
        private final String destination;
        private final List<String> commands;

        private WorldRule(boolean enabled, int minY, String destination, List<String> commands) {
            this.enabled = enabled;
            this.minY = minY;
            this.destination = destination;
            this.commands = commands;
        }
    }
}
