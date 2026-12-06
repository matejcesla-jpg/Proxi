# ProximityChat 1.0.4

Paper 1.21.11, Java 21.

## Behavior

- Normal player chat is visible only to players in the same world and within the smaller simulation distance of the sender/recipient pair.
- The range is `min(maximum-distance, min(sender simulation distance, recipient simulation distance) * 16)` blocks, measured horizontally (X/Z).
- Join, quit, death, and advancement announcement messages use the same nearby-player filter.
- `/msg`, `/tell`, `/w`, and other private-message commands are not intercepted; they continue to work through their own command handlers.
- Original chat renderer and original chat viewer filtering are preserved.
- The server console can receive all normal player chat.

## Build

Requires Java 21 and Maven. Run in this folder:

```bash
mvn clean package
```

The plugin JAR will be created at `target/ProximityChat-1.0.4.jar`.

## Install

Copy the JAR into the server's `plugins` folder and restart Paper.

## Permissions

- `proximitychat.reload` (default: OP): `/proximitychat reload`
- `proximitychat.bypass` (default: false): receive nearby public messages from any distance
- `proximitychat.global` (default: false): send normal chat globally

Private-message commands are deliberately not changed.
