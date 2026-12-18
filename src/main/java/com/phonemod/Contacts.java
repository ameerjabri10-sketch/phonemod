package com.phonemod;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Saved contacts, stored in config/phonemod_contacts.json. */
public final class Contacts {
    public record Contact(String name, String uuid) {}

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("phonemod_contacts.json");
    private static List<Contact> list = new ArrayList<>();

    private Contacts() {}

    public static List<Contact> all() { return list; }

    public static boolean add(Contact c) {
        for (Contact existing : list) {
            if (existing.uuid().equalsIgnoreCase(c.uuid())) return false;
        }
        list.add(c);
        save();
        return true;
    }

    public static boolean hasUuid(String uuid) {
        String n = uuid.replace("-", "").toLowerCase();
        for (Contact c : list) {
            if (c.uuid().replace("-", "").toLowerCase().equals(n)) return true;
        }
        return false;
    }

    public static void remove(Contact c) {
        list.remove(c);
        save();
    }

    public static void load() {
        try {
            if (Files.exists(FILE)) {
                try (Reader r = Files.newBufferedReader(FILE)) {
                    List<Contact> loaded = GSON.fromJson(r, new TypeToken<List<Contact>>() {}.getType());
                    if (loaded != null) list = new ArrayList<>(loaded);
                }
            }
        } catch (Exception e) {
            System.err.println("[phonemod] Could not load contacts: " + e);
        }
    }

    private static void save() {
        try (Writer w = Files.newBufferedWriter(FILE)) {
            GSON.toJson(list, w);
        } catch (Exception e) {
            System.err.println("[phonemod] Could not save contacts: " + e);
        }
    }
}
