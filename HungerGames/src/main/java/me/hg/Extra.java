package me.hg;

import org.bukkit.Material;

/** Optional match extras, switched on in /hg gui. */
enum Extra {
    DEATH_LIGHTNING("death-lightning", "Death lightning", "Harmless lightning when someone dies", Material.LIGHTNING_ROD),
    PLAYER_HEADS("player-heads", "Player heads", "Players drop their head on death", Material.SKELETON_SKULL),
    STARTER_KIT("starter-kit", "Starter kit", "Wooden sword and bread at the start", Material.BREAD),
    NIGHT_VISION("night-vision", "Night vision", "See in the dark all match", Material.ENDER_EYE),
    DOUBLE_HEALTH("double-health", "Double hearts", "Everyone gets 20 hearts", Material.APPLE),
    NO_HUNGER("no-hunger", "No hunger", "The food bar never drops", Material.COOKED_BEEF),
    AUTO_SMELT("auto-smelt", "Auto smelt", "Ores drop ingots", Material.FURNACE),
    KILL_STREAKS("kill-streaks", "Kill streaks", "Announce players with 2+ kills", Material.DIAMOND_SWORD),
    FINAL_GLOW("final-glow", "Final 3 glow", "The last 3 players glow", Material.GLOWSTONE),
    WINNER_FIREWORKS("winner-fireworks", "Winner fireworks", "Fireworks for the winner", Material.FIREWORK_ROCKET);

    final String key, title, description;
    final Material icon;

    Extra(String key, String title, String description, Material icon) {
        this.key = "extras." + key;
        this.title = title;
        this.description = description;
        this.icon = icon;
    }
}
