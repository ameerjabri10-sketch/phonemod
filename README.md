# Phone Mod

A **client-side** Fabric mod for Minecraft **1.21.11**. Press a key, a phone pops up on the right of your screen, and you can call friends by Minecraft username, even when you are on different servers.

- Rebindable key in *Options > Controls > Key Binds > Phone Mod* (default **P**)
- Contacts by Minecraft username (verified through Mojang, saved between sessions)
- Voice calls, plus a small pixelated video feed of the other player's game view
- Call screen with Mute, Speaker, Camera on/off, **Flip** (switches first/third person), Hide, End
- Incoming-call screen with a ringtone
- Works across servers, because calls go through a small relay server, not the Minecraft server

## How it works

```
 your game  <--- WebSocket --->  phonemod server  <--- WebSocket --->  friend's game
 (the mod)                       (server/, Node)                        (the mod)
```

The relay only matches callers and forwards audio/video. It checks every player with Minecraft's session server (the same check game servers use), so nobody can pretend to be someone else. Everyone who wants to call each other needs the mod **and** must use the same server URL.

## 1. Run the server

Needs Node 18+.

```
cd server
npm install
npm start            # listens on :8080
```

Host it anywhere that runs Node or Docker (a cheap VPS, Fly.io, Render, Railway...). A `Dockerfile` is included. For anything beyond your own PC put it behind **wss://** (HTTPS), e.g. through your host's TLS or a reverse proxy.

Testing with offline/cracked launcher accounts: `ALLOW_UNVERIFIED=1 npm start` (never use that on a public server).
`npm test` runs an automated end-to-end test of the call flow.

## 2. Install the mod

Download the jar from the Actions tab (artifact `phonemod-jar`) or build it yourself:

```
./gradlew build      # Windows: gradlew.bat build   (needs Java 25 to run Gradle; the mod targets Java 21)
```

Put `build/libs/phonemod-<version>.jar` (not the `-sources` one) into `.minecraft/mods` together with **Fabric API** for 1.21.11.

Start the game once, then edit `config/phonemod.json`:

```json
{
  "serverUrl": "wss://your-server.example.com",
  "onlyContacts": true
}
```

`onlyContacts: true` automatically declines calls from people who are not in your contacts.

## Using it

1. Join any world or server. The phone shows a green dot when it is connected to the call server.
2. Press **P**, type a username, press **Add**.
3. Press **Call <name>**. They get a ringing popup and a bell sound.
4. During a call: **Hide** closes the phone but keeps the call going. Press **P** again to bring it back.

Use headphones, otherwise your microphone picks up the other person from your speakers. On macOS, Minecraft/the launcher needs microphone permission.

## Limits (by design, for now)

- Video is tiny (96x54, ~5 fps) on purpose: it is cheap and works everywhere. The part of the picture covered by your own phone is cut out.
- **Flip** changes your actual in-game camera (front view), which is also what the other person sees.
- Audio and video go through the relay server. Use `wss://` so they are encrypted on the way to it. The server operator can technically see the traffic, so host it yourself.
- The phone key opens the phone; close it with ESC (or **Hide** during a call).

## Development

`./gradlew runClient` starts a dev client. Mappings are Yarn 1.21.11 (the last Yarn version). Server code is in `server/`.

MIT licensed.
