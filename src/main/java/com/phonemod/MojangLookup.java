package com.phonemod;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/** Turns a Minecraft username into a real, verified contact (name + UUID) using Mojang's public API. */
public final class MojangLookup {
    private static final HttpClient HTTP = HttpClient.newHttpClient();

    private MojangLookup() {}

    public static CompletableFuture<Optional<Contacts.Contact>> lookup(String username) {
        if (!username.matches("[A-Za-z0-9_]{3,16}")) {
            return CompletableFuture.completedFuture(Optional.empty());
        }
        HttpRequest req = HttpRequest.newBuilder(
                URI.create("https://api.mojang.com/users/profiles/minecraft/" + username)).GET().build();
        return HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString()).thenApply(resp -> {
            if (resp.statusCode() != 200) return Optional.<Contacts.Contact>empty();
            JsonObject o = JsonParser.parseString(resp.body()).getAsJsonObject();
            String id = o.get("id").getAsString();
            String uuid = id.replaceFirst(
                    "(\\w{8})(\\w{4})(\\w{4})(\\w{4})(\\w{12})", "$1-$2-$3-$4-$5");
            return Optional.of(new Contacts.Contact(o.get("name").getAsString(), uuid));
        }).exceptionally(t -> Optional.empty());
    }
}
