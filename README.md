# CapturePoints

A team capture-point plugin for Paper 1.21.11. Build with Java 21 and Maven.

Each configured point can be captured once per event. When a team captures a
point, the plugin announces in chat that the team was awarded the configured
amount; it does not deposit money. The event ends after all configured points
are captured, or an admin stops it. Start it again to reset the points for
another event.

## Build and install

Run `mvn package` from this directory. Copy
`target/CapturePoints-1.0.0.jar` into the server's `plugins` directory, then
restart the server.

## Commands

- `/capturepoint team <red|blue|yellow|purple|green>` — join a team.
- `/capturepoint setpoint <id> [radius]` — set a point at your location (admin).
- `/capturepoint start` — start an event (admin).
- `/capturepoint stop` — stop an event (admin).
- `/capturepoint status` — show event and point status.

Set at least one point before starting. Point locations and team assignments
are saved across restarts.
