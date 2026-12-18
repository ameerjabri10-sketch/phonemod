package com.phonemod;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/** config/phonemod.json */
public final class Config {
    /** Address of the Phone Mod server everyone in your friend group uses (ws:// or wss://). */
    public static String serverUrl = "ws://localhost:8080";
    /** If true, calls from people who are not in your contacts are declined automatically. */
    public static boolean onlyContacts = true;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("phonemod.json");

    private Config() {}

    public static void load() {
        try {
            if (Files.exists(FILE)) {
                try (Reader r = Files.newBufferedReader(FILE)) {
                    JsonObject o = JsonParser.parseReader(r).getAsJsonObject();
                    if (o.has("serverUrl")) serverUrl = o.get("serverUrl").getAsString().trim();
                    if (o.has("onlyContacts")) onlyContacts = o.get("onlyContacts").getAsBoolean();
                }
            }
            save(); // writes defaults on first run, and fills in missing keys
        } catch (Exception e) {
            System.err.println("[phonemod] Could not read config: " + e);
        }
    }

    private static void save() {
        JsonObject o = new JsonObject();
        o.addProperty("serverUrl", serverUrl);
        o.addProperty("onlyContacts", onlyContacts);
        try (Writer w = Files.newBufferedWriter(FILE)) {
            GSON.toJson(o, w);
        } catch (Exception e) {
            System.err.println("[phonemod] Could not write config: " + e);
        }
    }
}
