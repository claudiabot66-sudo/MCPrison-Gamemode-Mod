# MC Prison

A Fabric mod for Minecraft 1.21.1 that adds a prison escape gamemode. You wake up in a cell of a prison that is generated anew for every world. Keep to the schedule, gather contraband, and break out.

## Install

1. Install Minecraft Java Edition 1.21.1 and run it once.
2. Install [Fabric Loader](https://fabricmc.net/use/installer/) for 1.21.1.
3. Put these two files in your `mods` folder (`.minecraft/mods`):
   - `mcprison-1.0.0.jar` from the [releases page](https://github.com/claudiabot66-sudo/MCPrison-Gamemode-Mod/releases)
   - [Fabric API](https://modrinth.com/mod/fabric-api/versions?g=1.21.1) for 1.21.1
4. Start the game with the Fabric profile.

## Start the gamemode

Singleplayer, Create New World, open the World tab, and click World Type until it says **Prison Escape**. Leave the game mode on Survival. The seed decides the prison.

On a server, set `level-type=mcprison\:prison_escape` in `server.properties` before the world is first created. Everyone who plays needs the mod.

## How to play

- The bar at the top shows the time, the current period and where you should be.
- Be in the yard for both roll calls, 07:00 and 17:00. Missing one is the only thing that starts a lockdown.
- Prison blocks take no damage at all until you use the right tool.
- Search lockers once a day for materials, and eat at meal times: the meal leaves you a spoon. Craft tools in your inventory.
- Guards arrest you if they see you holding contraband, breaking things, in a restricted area, or out of your cell at night. Sneaking helps, and so does breaking their line of sight.
- Being caught returns you to your cell, takes your contraband and repairs every block you broke. A contraband pouch hides what is inside it.
- You are free once you are 24 blocks past the outer wall.

| Tool | Breaks | Recipe |
| --- | --- | --- |
| Spoon | Cracked walls, dirt | Eat a prison meal, or 2 iron nuggets stacked |
| Screwdriver | Vent covers, furniture | Iron nugget above a stick |
| File | Cell bars, doors | Iron ingot above a stick |
| Wire Cutters | Chain link fence, razor wire | 2 iron ingots above a stick and string |
| Makeshift Pickaxe | Prison walls, floors, concrete | Spoon and iron ingot above a stick and string |

## Commands

`/prison status` shows the day, time and period. `/prison new` starts over in a new prison once you have escaped. With cheats on: `/prison period <name>`, `/prison lockdown`, `/prison capture` and `/prison restore`.

## Development

`./gradlew build` makes the jar, `./gradlew runGametest` runs the server tests, and `tools/playtest.sh` plays the mod in a real client and saves screenshots.
