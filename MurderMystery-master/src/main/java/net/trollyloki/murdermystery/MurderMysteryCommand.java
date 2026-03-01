package net.trollyloki.murdermystery;

import net.trollyloki.minigames.library.managers.Game;
import net.trollyloki.minigames.library.managers.Party;
import net.trollyloki.murdermystery.game.Map;
import net.trollyloki.murdermystery.game.MurderMysteryGame;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

public class MurderMysteryCommand implements CommandExecutor, TabCompleter {

    private static final String ADMIN_PERM = "murdermystery.admin";

    private final MurderMysteryPlugin plugin;

    public MurderMysteryCommand(MurderMysteryPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sendUsage(sender, label);
            return false;
        }

        String sub = args[0].toLowerCase();
        switch (sub) {
            case "reload":
                return handleReload(sender, label);
            case "maps":
                return handleMaps(sender, label, args);
            case "start":
                return handleStart(sender, label, args);
            case "stop":
                return handleStop(sender, label);
            default:
                sendUsage(sender, label);
                return false;
        }
    }

    private void sendUsage(CommandSender sender, String label) {
        String help = "start|stop";
        if (sender.hasPermission(ADMIN_PERM))
            help += "|reload|maps";
        sender.sendMessage(ChatColor.RED + "Usage: /" + label + " <" + help + ">");
    }

    private boolean handleReload(CommandSender sender, String label) {
        if (!sender.hasPermission(ADMIN_PERM)) {
            sendUsage(sender, label);
            return false;
        }
        plugin.reloadConfig();
        sender.sendMessage(ChatColor.GREEN + "The configuration has been reloaded");
        return true;
    }

    private boolean handleMaps(CommandSender sender, String label, String[] args) {
        if (!sender.hasPermission(ADMIN_PERM)) {
            sendUsage(sender, label);
            return false;
        }
        if (args.length < 2) {
            sender.sendMessage(ChatColor.RED + "Usage: /" + label + " maps <list|add|remove|setactive>");
            return false;
        }
        switch (args[1].toLowerCase()) {
            case "list":
                return handleMapsList(sender);
            case "add":
                return handleMapsAdd(sender, label, args);
            case "remove":
                return handleMapsRemove(sender, label, args);
            case "setactive":
                return handleMapsSetActive(sender, label, args);
            default:
                sender.sendMessage(ChatColor.RED + "Usage: /" + label + " maps <list|add|remove|setactive>");
                return false;
        }
    }

    private boolean handleMapsList(CommandSender sender) {
        Set<String> maps = plugin.listMaps();
        sender.sendMessage(ChatColor.GREEN + "Current Maps: (" + maps.size() + ")");
        for (String key : maps) {
            Map map = plugin.loadMap(key);
            String string = " - " + map.getName() + " (" + key + ") - ";
            string += map.isActive() ? ChatColor.GREEN + "Active" : ChatColor.RED + "Not active";
            sender.sendMessage(string);
        }
        return true;
    }

    private boolean handleMapsAdd(CommandSender sender, String label, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage(ChatColor.RED + "Only players can use this command");
            return false;
        }
        if (args.length <= 3) {
            sender.sendMessage(ChatColor.RED + "Usage: /" + label + " maps add <map> <displayname>");
            return false;
        }
        args[2] = args[2].toLowerCase();
        if (plugin.loadMap(args[2]) != null) {
            sender.sendMessage(ChatColor.RED + "A map with that key already exists");
            return false;
        }
        String displayName = String.join(" ", Arrays.copyOfRange(args, 3, args.length));
        Location location = ((Player) sender).getLocation();
        location.setX(location.getBlockX() + 0.5);
        location.setY(location.getBlockY());
        location.setZ(location.getBlockZ() + 0.5);
        location.setYaw(90 * (Math.round(location.getYaw() / 90)));
        location.setPitch(90 * (Math.round(location.getPitch() / 90)));
        Map map = new Map(false, displayName, location);
        plugin.saveMap(args[2], map);
        sender.sendMessage(ChatColor.GREEN + map.getName() + " created" +
                ". Use \"/" + label + " maps setactive " + args[2] + " true\" to put it in rotation.");
        return true;
    }

    private boolean handleMapsRemove(CommandSender sender, String label, String[] args) {
        if (args.length <= 2) {
            sender.sendMessage(ChatColor.RED + "Usage: /" + label + " maps remove <map>");
            return false;
        }
        args[2] = args[2].toLowerCase();
        Map map = plugin.loadMap(args[2]);
        if (map == null) {
            sender.sendMessage(ChatColor.RED + "Unknown map '" + args[2] + "'");
            return false;
        }
        plugin.removeMap(args[2]);
        sender.sendMessage(ChatColor.GREEN + "Removed " + map.getName());
        return true;
    }

    private boolean handleMapsSetActive(CommandSender sender, String label, String[] args) {
        if (args.length <= 3) {
            sender.sendMessage(ChatColor.RED + "Usage: /" + label + " maps setactive <map> <true|false>");
            return false;
        }
        Boolean active = null;
        if (args[3].equalsIgnoreCase("true"))
            active = true;
        else if (args[3].equalsIgnoreCase("false"))
            active = false;
        if (active == null) {
            sender.sendMessage(ChatColor.RED + "Usage: /" + label + " maps setactive <map> <true|false>");
            return false;
        }
        args[2] = args[2].toLowerCase();
        Map map = plugin.loadMap(args[2]);
        if (map == null) {
            sender.sendMessage(ChatColor.RED + "Unknown map '" + args[2] + "'");
            return false;
        }
        map.setActive(active);
        plugin.saveMap(args[2], map);
        sender.sendMessage(ChatColor.GREEN + map.getName() + " is "
                + (active ? "now active" : "no longer active"));
        return true;
    }

    private boolean handleStart(CommandSender sender, String label, String[] args) {
        Party party = getModeratingParty(sender);
        if (party == null)
            return false;

        Map map;
        if (args.length > 1) {
            map = plugin.loadMap(args[1]);
            if (map == null) {
                sender.sendMessage(ChatColor.RED + "Unknown map '" + args[1] + "'");
                return false;
            }
        } else {
            map = plugin.loadRandomMap();
        }

        int potatoChance = plugin.getConfig().getInt("chance.hotpotato");
        int invisChance = plugin.getConfig().getInt("chance.invis");
        int speedChance = plugin.getConfig().getInt("chance.speed");
        for (int i = 2; i < args.length; i++) {
            switch (args[i].toLowerCase()) {
                case "potato" -> potatoChance = 100;
                case "invis" -> invisChance = 100;
                case "speed" -> speedChance = 100;
            }
        }

        sender.sendMessage(ChatColor.GREEN + "Starting game on " + map.getName());
        MurderMysteryGame game = new MurderMysteryGame(plugin.getManager(), plugin);
        try {
            game.addAll(party);
            game.start(map, potatoChance, invisChance, speedChance);
        } catch (IllegalStateException e) {
            sender.sendMessage(ChatColor.RED + "Failed to start game: " + e.getMessage());
            game.close();
            return false;
        }
        return true;
    }

    private boolean handleStop(CommandSender sender, String label) {
        MurderMysteryGame game = getMurderMysteryGame(sender);
        if (game == null)
            return false;
        if (!game.isRunning()) {
            sender.sendMessage(ChatColor.RED + "Your game has not been started");
            return false;
        }
        game.stop();
        sender.sendMessage(ChatColor.GREEN + "Stopped game");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        return null;
    }

    public Party getModeratingParty(CommandSender sender) {

        if (!(sender instanceof Player player)) {
            sender.sendMessage(ChatColor.RED + "Only players can use this command");
            return null;
        }

        Party party = plugin.getManager().getParty(player.getUniqueId());
        if (party == null || !party.isModerator(player.getUniqueId())) {
            sender.sendMessage(ChatColor.RED + "You must be a party moderator to start a murder mystery game");
            return null;
        }

        return party;

    }

    public MurderMysteryGame getMurderMysteryGame(CommandSender sender) {

        if (!(sender instanceof Player player)) {
            sender.sendMessage(ChatColor.RED + "Only players can use this command");
            return null;
        }

        Game game = plugin.getManager().getGame(player.getUniqueId());
        if (!(game instanceof MurderMysteryGame)) {
            sender.sendMessage(ChatColor.RED + "You are not in a murder mystery game");
            return null;
        }

        return (MurderMysteryGame) game;

    }

}
