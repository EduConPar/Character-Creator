# Character Creator 0.2.1

- **Custom class screens can create characters.** While a player is choosing the class for a new character, `/clase elegir` creates it in that slot with the weapon or spells they picked, and closes the menu.
- **The class page can open a FancyMenu screen.** If Warmod's `classScreenFancyMenuGui` names one, it opens on top of the class page.
- Run outside the class page, `/clase elegir` does nothing and tells the player to open it first.
- Each page of the character menu has its own key for Warmod's `fancyMenuScreens`: `personajes:slots`, `personajes:classes`, `personajes:new` and `personajes:delete`.
- **Requires Warmod 0.3.3 or newer.**
