# Trial Chamber Reset Button (Fabric)

A Minecraft Fabric mod for **Minecraft 26.4.1** that lets you instantly reset the 30-minute Trial Spawner cooldown in Trial Chambers through a sleek Veinminer-inspired UI, keybinds, or commands.

## Features

- **Veinminer-Style Translucent UI** (Default key: `R`)
  - Tabbed interface (**Reset Modes** & **Settings**) with live server scanning of Trial Spawner cooldowns, remaining timers, distances, and Vault states.
  - **5 Reset Scopes**:
    1. **Entire Trial Chamber** — Resets every Trial Spawner across the entire Trial Chamber structure you are in (or nearest loaded one).
    2. **Current Room** — Resets only the specific Trial Chamber room/piece (`StructurePiece`) you are standing inside.
    3. **Nearest Trial Chamber** — Locates the closest loaded Trial Chamber within search range and resets it.
    4. **Nearest Spawner** — Immediately resets only the single closest Trial Spawner to you.
    5. **Custom Radius** — Resets all Trial Spawners within a configurable radius (`8`–`128` blocks).
  - Inline toggles right inside each card for **Cooldown Only / Force All**, **Vault Reset**, **Clear/Keep Ominous**, and radius/chunk steppers.
  - Built-in **HELP** guide overlay and live status feedback bar.
- **Quick Reset Hotkey** — Optional unbound keybind in Controls to immediately trigger your last selected mode without opening the menu.
- **Commands** — `/trialreset [entire|room|nearest|spawner|radius <blocks>|status]`
- **Singleplayer, LAN & Dedicated Server Ready** — Server-authoritative networking with configurable OP permissions, Vault reset policy, and optional anti-spam cooldown.

## Requirements

- **Minecraft**: `26.4.1`
- **Mod Loader**: Fabric Loader `>= 0.20.0`
- **Fabric API**: `0.170.1+26.4.1`
- **Java**: Java 25+

## Configuration

- **Client config**: `config/trialchamberreset-client.json`
- **Server config**: `config/trialchamberreset-server.json`

## Building from Source

```bash
./gradlew build
```

The built mod JAR will be output to `build/libs/trial-chamber-reset-1.0.0.jar`.

## License

MIT License — see [LICENSE](LICENSE).
