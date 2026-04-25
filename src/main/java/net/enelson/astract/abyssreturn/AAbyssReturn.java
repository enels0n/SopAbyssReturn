package net.enelson.astract.abyssreturn;

import java.io.File;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.plugin.java.JavaPlugin;

public class AAbyssReturn extends JavaPlugin implements Listener, CommandExecutor {

	private Location spawn;
	private int height;
	
	public void onEnable() {
		
		Bukkit.getPluginManager().registerEvents(this, this);
		getCommand("aabyssreturn").setExecutor(this);
		this.reloadConfigs();
	}
	
	@Override
	public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
		if(!sender.isOp())
			return true;
		
		if(args.length > 0 && args[0].equalsIgnoreCase("reload")) {
			this.reloadConfigs();
			sender.sendMessage("The plugin has been reloaded.");
			return true;
		}
		
		if(args.length > 0 && args[0].equalsIgnoreCase("setspawn")) {
			if(!(sender instanceof Player)) {
				sender.sendMessage("This command can be used only by player.");
				return true;
			}
			
			this.spawn = ((Player)sender).getLocation().clone();

			File file = new File(this.getDataFolder(), "config.yml");
			if (!file.exists()) this.saveResource("config.yml", true);
			YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
			config.set("spawn", this.getSerializedLocation(spawn));
			sender.sendMessage("Spawnpoint has set.");
		}
		
		
		return true;
	}
	
	@EventHandler
	public void onMove(PlayerMoveEvent e) {
		if(!e.getPlayer().getWorld().equals(this.spawn.getWorld()))
			return;

		if(e.getTo().getBlockY()<this.height && !e.getPlayer().isPermissionSet("aabyssreturn.bypass")) 
			e.getPlayer().teleport(this.spawn);
	}
	
	private void reloadConfigs() {
		File file = new File(this.getDataFolder(), "config.yml");
		if (!file.exists()) this.saveResource("config.yml", true);
		YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
		
		this.spawn = this.getDeserializedLocation(config.getString("spawn"));
		this.height = config.getInt("min-height");
	}
	
	private Location getDeserializedLocation(String s) {
		final String[] split = s.split(",");
		return new Location(Bukkit.getWorld(split[0]), Double.parseDouble(split[1]), Double.parseDouble(split[2]),
				Double.parseDouble(split[3]),
				Integer.parseInt(split[4]),
				Integer.parseInt(split[5]));
	}

	private String getSerializedLocation(Location loc) {
		return loc.getWorld().getName() + "," + loc.getBlockX() + "," + loc.getBlockY() + "," + loc.getBlockZ() + "," + loc.getYaw() + "," + loc.getPitch();
	}
}
