package com.personajes.menu;

import com.personajes.compat.WarModBridge;
import com.personajes.perm.SlotLimits;
import com.personajes.slot.CharacterSlot;
import com.personajes.slot.PlayerSlots;
import com.personajes.slot.SlotManager;
import com.personajes.slot.SlotStore;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * La pantalla de personajes: un cofre virtual de tres filas.
 *
 * <p>Contenedor de servidor y no pantalla de cliente, igual que el menú de clases de warMod y por lo
 * mismo: funciona con un cliente vanilla y todo lo que decide se comprueba en el servidor, donde
 * están los datos. Aquí no hay nada que se pueda arrastrar: los objetos son botones.
 *
 * <p>Tiene tres caras —los huecos, la elección de clase y la confirmación de borrado— y las tres
 * viven en el mismo contenedor, así que al jugador no le parpadea la ventana al cambiar de paso.
 */
public class CharacterMenu extends ChestMenu {
   public static final int ROWS = 3;
   public static final int SIZE = ROWS * 9;

   /** Dónde se pinta cada hueco: la fila de en medio y luego la de abajo. Caben catorce. */
   private static final int[] SPOTS = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25};
   private static final int BACK = 18;
   private static final int CONFIRM = 11;
   private static final int CANCEL = 15;
   private static final int SUBJECT = 13;

   private enum Page {
      SLOTS,
      CLASSES,
      NEW,
      DELETE
   }

   private final ServerPlayer player;
   private final SimpleContainer container;
   private Page page = Page.SLOTS;
   /** El hueco sobre el que se está decidiendo algo, en las páginas de clase y de borrado. */
   private int target = -1;
   private List<String> classIds = List.of();

   public static void open(ServerPlayer player) {
      open(player, -1);
   }

   /** Con un hueco indicado se abre ya en la elección de clase para ese hueco. */
   public static void open(ServerPlayer player, int classFor) {
      SimpleContainer container = new SimpleContainer(SIZE);
      player.openMenu(new SimpleMenuProvider(
         (id, inv, who) -> new CharacterMenu(id, inv, container, (ServerPlayer)who, classFor),
         Component.translatable("personajes.menu.title")
      ));
      if (classFor < 0 && nativeScreen(player)) {
         // La pantalla que pinta el mod, si el cliente la tiene: no necesita FancyMenu ni ningún diseño.
         com.personajes.slot.SlotPreviews.sendNative(player, player.containerMenu.containerId);
      } else {
         // Para la pantalla de selección de FancyMenu, si la hay.
         com.personajes.slot.SlotPreviews.send(player);
      }

      // Después de abrir, no en el constructor: el aviso tiene que llegar detrás del cofre o lo tapa.
      if (classFor >= 0) {
         WarModBridge.openClassScreen(player);
      }
   }

   /**
    * La clave con la que warMod busca la pantalla de FancyMenu de cada página ({@code fancyMenuScreens}):
    * {@code personajes:slots}, {@code personajes:classes}, {@code personajes:new} o {@code personajes:delete}.
    * warMod la lee por reflexión; no hace falta que esté instalado.
    */
   public String fancyMenuKey() {
      // Con la pantalla propia delante no se pide la de FancyMenu: llegaría después y la taparía.
      if (this.page == Page.SLOTS && nativeScreen(this.player)) {
         return "personajes_nativo:slots";
      }

      return "personajes:" + this.page.name().toLowerCase(java.util.Locale.ROOT);
   }

   /** ¿Pinta este cliente la pantalla de selección por su cuenta? Lo dice que traiga su canal. */
   public static boolean nativeScreen(ServerPlayer player) {
      return com.personajes.Personajes.config().nativeSelectionScreen
         && net.neoforged.neoforge.network.registration.NetworkRegistry.hasChannel(
            player.connection, com.personajes.net.SlotsPayload.TYPE.id());
   }

   /** El hueco para el que se está eligiendo clase, o -1 si la pantalla no está en esa página. */
   public int classTarget() {
      return this.page == Page.CLASSES ? this.target : -1;
   }

   private CharacterMenu(int id, Inventory inventory, SimpleContainer container, ServerPlayer player, int classFor) {
      super(MenuType.GENERIC_9x3, id, inventory, container, ROWS);
      this.player = player;
      this.container = container;
      if (classFor >= 0) {
         this.target = classFor;
         this.page = Page.CLASSES;
      }

      this.refresh();
   }

   // --- pintado ---------------------------------------------------------------------------------

   private void refresh() {
      for (int i = 0; i < SIZE; i++) {
         this.container.setItem(i, Icons.filler());
      }

      switch (this.page) {
         case SLOTS -> this.buildSlots();
         case CLASSES -> this.buildClasses();
         case NEW -> this.buildNew();
         case DELETE -> this.buildDelete();
      }

      this.broadcastChanges();
   }

   private void buildSlots() {
      PlayerSlots slots = SlotStore.get(this.player.getUUID());
      int limit = SlotLimits.limit(this.player);
      int shown = Math.min(SPOTS.length, Math.max(limit, 1) + 1);

      for (int index = 0; index < shown; index++) {
         int spot = SPOTS[index];
         if (index >= limit) {
            // Un hueco bloqueado a la vista: enseña que existe y cómo se consigue, que es justo lo
            // que hace que alguien se plantee comprarlo.
            this.container.setItem(spot, Icons.of(
               Items.IRON_BARS,
               Icons.tr("personajes.menu.slot.locked", index + 1),
               Icons.tr("personajes.menu.slot.locked.lore")
            ));
            continue;
         }

         CharacterSlot slot = slots.slot(index);
         if (slot.sealed && !slot.hasClass()) {
            // El personaje de siempre, al que solo le falta elegir clase.
            this.container.setItem(spot, Icons.of(
               Items.WRITABLE_BOOK,
               Icons.tr("personajes.menu.slot.no_class", index + 1),
               Icons.tr("personajes.menu.slot.no_class.lore1"),
               Icons.tr("personajes.menu.slot.no_class.lore2"),
               Icons.blank(),
               Icons.tr("personajes.menu.slot.no_class.click")
            ));
            continue;
         }

         this.container.setItem(spot, slot.sealed ? sealedIcon(index, slot, slots.active == index) : emptyIcon(index));
      }
   }

   private static ItemStack emptyIcon(int index) {
      return Icons.of(
         Items.PAPER,
         Icons.tr("personajes.menu.slot.empty", index + 1),
         Icons.tr("personajes.menu.slot.empty.lore1"),
         Icons.blank(),
         Icons.tr("personajes.menu.slot.empty.lore2"),
         Icons.tr("personajes.menu.slot.empty.lore3"),
         Icons.tr("personajes.menu.slot.empty.lore4"),
         Icons.tr("personajes.menu.slot.empty.lore5"),
         Icons.blank(),
         Icons.tr("personajes.menu.slot.empty.click")
      );
   }

   /**
    * El aviso antes de crear un personaje nuevo teniendo otro en marcha.
    *
    * <p>Es el paso que faltaba: al jugador le parecía que «crear personaje» era estrenar el sistema,
    * no empezar un segundo personaje desnudo, y se llevaba el susto de verse el inventario vacío.
    */
   private void buildNew() {
      PlayerSlots slots = SlotStore.get(this.player.getUUID());
      String current = slots.active >= 0 ? String.valueOf(slots.active + 1) : "—";
      this.container.setItem(SUBJECT, Icons.titled(
         Items.PAPER,
         Icons.tr("personajes.menu.new.title", this.target + 1),
         List.of(
            Icons.tr("personajes.menu.new.lore1"),
            Icons.blank(),
            slots.active >= 0
               ? Icons.tr("personajes.menu.new.kept")
               : Icons.tr("personajes.menu.new.none_active"),
            slots.active >= 0
               ? Icons.tr("personajes.menu.new.kept_in", current)
               : Icons.blank()
         )
      ));
      this.container.setItem(CONFIRM, Icons.of(
         Items.LIME_STAINED_GLASS_PANE, Icons.tr("personajes.menu.new.confirm"), Icons.tr("personajes.menu.new.confirm.lore")
      ));
      this.container.setItem(CANCEL, Icons.of(
         Items.RED_STAINED_GLASS_PANE, Icons.tr("personajes.menu.new.cancel"), Icons.tr("personajes.menu.new.cancel.lore")
      ));
   }

   private ItemStack sealedIcon(int index, CharacterSlot slot, boolean active) {
      String classId = slot.warmod.getString("warmod_class");
      Item icon = WarModBridge.classIcon(classId).orElse(Items.PLAYER_HEAD);
      Component label = WarModBridge.classLabel(classId).<Component>map(Component::literal).orElse(Icons.tr("personajes.menu.card.no_class"));
      List<Component> lore = new ArrayList<>();
      lore.add(Icons.tr("personajes.menu.card.class", label));
      lore.add(Icons.tr("personajes.menu.card.health", hearts(slot, classId)));
      lore.add(Icons.tr("personajes.menu.card.last_played", ago(slot.lastPlayed)));
      if (slot.lastLife) {
         lore.add(Icons.blank());
         lore.add(Icons.tr("personajes.menu.card.last_life"));
         lore.add(Icons.tr("personajes.menu.card.last_life.lore"));
      }

      lore.add(Icons.blank());
      lore.add(Icons.tr(active ? "personajes.menu.card.playing" : "personajes.menu.card.click_play"));
      lore.add(Icons.tr("personajes.menu.card.click_delete"));

      Component name = slot.name.isEmpty() ? Icons.tr("personajes.menu.card.slot", index + 1) : Component.literal(slot.name);
      return Icons.titled(icon, Component.literal(slot.lastLife ? "§c" : "§f").append(name), lore);
   }

   private static String hearts(CharacterSlot slot, String classId) {
      double value = WarModBridge.classHearts(classId);
      return value == Math.floor(value) ? String.valueOf((int)value) : String.valueOf(value);
   }

   /** Cuánto hace que se jugó, en palabras: una fecha exacta no le dice nada a nadie. */
   private static Component ago(long when) {
      if (when <= 0L) {
         return Icons.tr("personajes.menu.ago.never");
      }

      Duration elapsed = Duration.ofMillis(Math.max(0L, System.currentTimeMillis() - when));
      long days = elapsed.toDays();
      if (days > 0L) {
         return days == 1L ? Icons.tr("personajes.menu.ago.yesterday") : Icons.tr("personajes.menu.ago.days", days);
      }

      long hours = elapsed.toHours();
      if (hours > 0L) {
         return hours == 1L ? Icons.tr("personajes.menu.ago.hour") : Icons.tr("personajes.menu.ago.hours", hours);
      }

      long minutes = elapsed.toMinutes();
      return minutes <= 1L ? Icons.tr("personajes.menu.ago.moment") : Icons.tr("personajes.menu.ago.minutes", minutes);
   }

   private void buildClasses() {
      this.classIds = WarModBridge.classIds();
      for (int i = 0; i < this.classIds.size() && i < SPOTS.length; i++) {
         String classId = this.classIds.get(i);
         this.container.setItem(SPOTS[i], Icons.titled(
            WarModBridge.classIcon(classId).orElse(Items.PLAYER_HEAD),
            Component.literal(WarModBridge.classLabel(classId).orElse(classId)),
            List.of(
               Icons.tr("personajes.menu.card.health", (int)WarModBridge.classHearts(classId)),
               Icons.blank(),
               Icons.tr("personajes.menu.class.final"),
               Icons.tr("personajes.menu.class.final.lore"),
               Icons.blank(),
               Icons.tr("personajes.menu.class.click")
            )
         ));
      }

      this.container.setItem(BACK, Icons.of(Items.ARROW, Icons.tr("personajes.menu.back"), Icons.tr("personajes.menu.class.back.lore")));
   }

   private void buildDelete() {
      PlayerSlots slots = SlotStore.get(this.player.getUUID());
      CharacterSlot slot = slots.slot(this.target);
      this.container.setItem(SUBJECT, this.sealedIcon(this.target, slot, false));
      this.container.setItem(CONFIRM, Icons.of(
         Items.LIME_STAINED_GLASS_PANE,
         Icons.tr("personajes.menu.delete.confirm"),
         Icons.tr("personajes.menu.delete.lore1"),
         Icons.tr("personajes.menu.delete.lore2"),
         Icons.blank(),
         Icons.tr("personajes.menu.delete.click")
      ));
      this.container.setItem(CANCEL, Icons.of(Items.RED_STAINED_GLASS_PANE, Icons.tr("personajes.menu.delete.cancel"), Icons.tr("personajes.menu.delete.cancel.lore")));
   }

   // --- clics -----------------------------------------------------------------------------------

   @Override
   public void clicked(int slot, int button, ClickType input, Player who) {
      // Clic en el inventario propio: no se llama a super. Mientras se elige personaje no hay nada
      // que mover, y así no se puede colar un intercambio con el contenedor.
      if (slot < 0 || slot >= SIZE) {
         return;
      }

      switch (this.page) {
         case SLOTS -> this.clickedSlots(slot, button);
         case CLASSES -> this.clickedClasses(slot);
         case NEW -> this.clickedNew(slot);
         case DELETE -> this.clickedDelete(slot);
      }
   }

   private void clickedSlots(int spot, int button) {
      int index = indexOf(spot);
      if (index < 0 || index >= SlotLimits.limit(this.player)) {
         return;
      }

      PlayerSlots slots = SlotStore.get(this.player.getUUID());
      CharacterSlot slot = slots.slot(index);
      if (slot.sealed && !slot.hasClass()) {
         // El personaje de siempre al que solo le falta la clase: no hay nada que avisar.
         this.target = index;
         this.page = Page.CLASSES;
         this.refresh();
         WarModBridge.openClassScreen(this.player);
         return;
      }

      if (!slot.sealed) {
         this.target = index;
         this.page = Page.NEW;
         this.refresh();
         return;
      }

      // Botón derecho: borrar, con confirmación. El izquierdo entra a jugar.
      if (button == 1) {
         this.target = index;
         this.page = Page.DELETE;
         this.refresh();
         return;
      }

      this.player.closeContainer();
      SlotManager.enter(this.player, index, false);
   }

   private void clickedClasses(int spot) {
      if (spot == BACK) {
         this.page = Page.SLOTS;
         this.target = -1;
         this.refresh();
         return;
      }

      int index = indexOf(spot);
      if (index < 0 || index >= this.classIds.size()) {
         return;
      }

      String classId = this.classIds.get(index);
      int target = this.target;
      this.player.closeContainer();
      SlotManager.create(this.player, target, classId);
   }

   private void clickedNew(int spot) {
      if (spot == CANCEL) {
         this.page = Page.SLOTS;
         this.target = -1;
         this.refresh();
      } else if (spot == CONFIRM) {
         this.page = Page.CLASSES;
         this.refresh();
         WarModBridge.openClassScreen(this.player);
      }
   }

   private void clickedDelete(int spot) {
      if (spot == CANCEL) {
         this.page = Page.SLOTS;
         this.target = -1;
         this.refresh();
         return;
      }

      if (spot == CONFIRM) {
         SlotManager.delete(this.player, this.target);
         this.page = Page.SLOTS;
         this.target = -1;
         this.refresh();
      }
   }

   private static int indexOf(int spot) {
      for (int i = 0; i < SPOTS.length; i++) {
         if (SPOTS[i] == spot) {
            return i;
         }
      }

      return -1;
   }

   /** Nada se mueve de aquí: el contenedor son botones. */
   @Override
   public ItemStack quickMoveStack(Player who, int index) {
      return ItemStack.EMPTY;
   }

   @Override
   public boolean stillValid(Player who) {
      return true;
   }
}
