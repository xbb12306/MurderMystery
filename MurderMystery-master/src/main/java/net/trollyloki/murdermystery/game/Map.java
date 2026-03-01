package net.trollyloki.murdermystery.game;

import net.trollyloki.minigames.library.utils.MiniGameUtils;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;

public class Map {

    private boolean active;
    private String name;
    private Location location;


    public Map(boolean active, String name, Location location) {
        this.active = active;
        this.name = name;
        this.location = location;
    }



    public boolean isActive() {
        return active;
    }


    public String getName() {
        return name;
    }


    public Location getLocation() {
        return location;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void setLocation(Location location) {
        this.location = location;
    }

}
