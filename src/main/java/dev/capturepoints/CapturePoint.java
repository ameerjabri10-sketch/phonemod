package dev.capturepoints;

import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

final class CapturePoint {
    enum State { LOCKED, OPEN, CAPTURED }
    enum Phase { CONTROLLING, CAPTURING }

    final int id;
    final String worldName;
    final double x, y, z, radius;

    State state = State.LOCKED;
    Phase phase = Phase.CONTROLLING;
    TeamColor owner;
    double progress; // 0.0 - 1.0 within the current phase
    BossBar bar;

    CapturePoint(int id, String worldName, double x, double y, double z, double radius) {
        this.id = id;
        this.worldName = worldName;
        this.x = x;
        this.y = y;
        this.z = z;
        this.radius = radius;
    }

    Location center() {
        World w = Bukkit.getWorld(worldName);
        return w == null ? null : new Location(w, x, y, z);
    }

    void reset() {
        state = State.LOCKED;
        phase = Phase.CONTROLLING;
        owner = null;
        progress = 0;
        bar = null;
    }
}
