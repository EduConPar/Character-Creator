# Character Creator 0.2.6

## New
- **A proper character selection screen.** Players with the mod on their client no longer pick a character from a chest: they get a wooden board with four slots per page. A taken slot shows the character itself — your skin wearing what that character had on when you left it, cosmetic armor included — with its class and level underneath; a free slot shows a plus sign, and a slot you don't have yet shows a padlock. The figure's head follows the mouse.
- **Click to play, click to create.** Clicking a character enters it; clicking a free slot goes straight to choosing its class. Arrows on the sides turn the page when you have more than four slots on show.
- **Tooltips that say what a slot is.** A free slot explains that your other characters stay saved, a locked one how to get it, and a character on its last life warns you before you enter.
- **Nothing to install besides the mod.** The screen is drawn by Character Creator itself: no FancyMenu, no layouts or images to hand out to players.

## Changed
- The chest menu is still there as a fallback: a client running an older version of the mod keeps seeing it, and `"nativeSelectionScreen": false` in `config/personajes.json` brings it back for everyone.
- Deleting a character is not on the new screen; use `/personaje borrar <slot> confirmar`.

## Notes
- Server and clients should both be updated to 0.2.6 to see the new screen. An updated server still accepts 0.2.5 clients.
