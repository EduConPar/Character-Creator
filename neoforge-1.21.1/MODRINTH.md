# Character Creator

**Several characters per player, on one account. Each one with its own inventory, class, skill tree, spawn point — and its own two lives.**

Character Creator is an add-on for Warmod. Instead of one player being one character forever, every account gets a handful of slots. Pick a slot, pick a class, and that character carries everything: what it owns, where it sleeps, what it has learned, and how many lives it has left. Switch to another slot and it is a different person, with its own everything — the first character stays exactly as you left it, down to the selected hotbar slot.

## How a character works

- **Create it** with `/personaje crear <slot> <class>`. The class comes from Warmod, and a new character can be handed its starter kit. Every new character starts at the centre of the world (0, 0), not wherever the selection camera happened to be.
- **Play it.** Log in and you continue with the character you last used. No prompts, no screens.
- **Switch** from the selection screen: `/personaje usar <slot>`, or the chest menu. While you are choosing you sit in spectator and nothing can touch you.
- **Two lives.** The first death leaves the character on its last life — a skill point buys it back. The second death is final: the character is gone, and its things stay where it fell (or vanish with it, your choice). The first death keeps the character's bed or respawn anchor, so it comes back there; a new character always starts at world spawn.
- **A protected start.** For its first 24 hours of play — counted only while that character is the one being played — a new character can't hurt other players and can't be hurt by them. It can give that up for good with `/personaje proteccion quitar confirmar`. Characters that existed before this feature don't get it.
- **Ten slots at most.** Two are free; the rest are handed out through the `personajes.slots` permission node, so LuckPerms or any permission mod decides who gets more, and an admin can gift extra slots on top.

A character saves its own inventory and hotbar, armor, Curios accessories, cosmetic armor, experience, health, hunger, air, position, and its respawn point, plus everything Warmod knows about it: class, skill tree and attributes, and what the character has learned (Iron's Spellbooks spells, Epic Fight skills, Iron's Gems 'n Jewelry patterns), which is lost with it on its final death.

## Careful with the things people own

Losing a character's inventory to a crash is the sort of bug nobody forgives, so the save path is deliberate: a character is written on logout, on every world autosave, and again when the server stops — before the server saves and drops the players, not after. If a swap is interrupted halfway, the mod knows the slot was mid-swap and resumes it on the next login instead of restoring a stale body over a newer one. Accessories that go missing from their Curios slots are handed back when you log in, and cosmetic armor is not dropped twice on death.

For anything that still goes wrong, `/personajes recuperar <player>` gives a player back the last thing the mod took from them.

## Commands

| Command | What it does |
| --- | --- |
| `/personaje` | The selection screen |
| `/personaje crear <slot> <class>` | Create a character in that slot |
| `/personaje usar <slot>` | Switch to it |
| `/personaje borrar <slot>` | Delete it, with a confirmation step |
| `/personaje proteccion` | How much new-character protection is left |
| `/personaje proteccion quitar confirmar` | Give up the protection for good |
| `/personaje lista` | Your characters, last played first |
| `/personajes slots <player>` | How many slots someone has (admin) |
| `/personajes recuperar <player>` | Give back the last thing taken (admin) |

## Config

`config/personajes.json`, five values:

```json
{
  "freeSlots": 2,
  "maxSlots": 10,
  "giveClassKit": true,
  "dropOnFinalDeath": true,
  "newCharacterProtectionHours": 24.0
}
```

## Requirements

- Minecraft **1.21.1**
- **NeoForge** 21.1 or newer
- **Warmod** 0.3 or newer — classes and skill trees come from it

Optional, used when present: **Curios API** and **Cosmetic Armor Reworked**, so accessories and cosmetics travel with the character they belong to.

Released under the MIT license.
