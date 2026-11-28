package com.personajes.slot;

import com.personajes.Personajes;
import com.personajes.compat.WarModBridge;
import com.personajes.net.HardcorePayload;
import com.personajes.perm.SlotLimits;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/**
 * Quién es quién: entrar al servidor, cambiar de personaje, morirse y volver.
 *
 * <p>La regla de oro es que el cuerpo del jugador siempre pertenece a un slot. Antes de tocar nada
 * se guarda el slot activo, y solo entonces se carga otro. Si no, es cuestión de minutos que alguien
 * duplique su inventario cambiando de personaje en el momento justo.
 */
public final class SlotManager {
   /** Jugadores que están en la pantalla de selección: en espectador y sin cuerpo cargado. */
   private static final Set<UUID> CHOOSING = new HashSet<>();
   /** Los que han muerto del todo y tienen que volver a la pantalla en cuanto reaparezcan. */
   private static final Set<UUID> PENDING_SELECTION = new HashSet<>();
   /** Cuándo se le reabrió por última vez la pantalla a cada uno, para no hacerlo a cada segundo. */
   private static final java.util.Map<UUID, Long> REOPENED = new java.util.HashMap<>();
   /** Tres segundos entre intento e intento de reabrir la pantalla. */
   private static final long REOPEN_TICKS = 60L;

   private SlotManager() {
   }

   public static boolean isChoosing(ServerPlayer player) {
      return CHOOSING.contains(player.getUUID());
   }

   // --- entrar y salir --------------------------------------------------------------------------

   /** Al conectarse se entra directo al último personaje que se jugó; si no hay ninguno, a elegir. */
   public static void onLogin(ServerPlayer player) {
      PlayerSlots slots = SlotStore.get(player.getUUID());
      if (slots.slots.isEmpty()) {
         adopt(player);
         return;
      }

      // Murió y se fue antes de reaparecer (salió en la pantalla de muerte, o warMod lo mató por
      // desconectarse en combate). onDeath ya guardó lo que tocaba: el cuerpo que trae está vacío y
      // capturarlo lo machacaría. Se espera a que reaparezca y onRespawn hace el resto.
      if (player.isDeadOrDying()) {
         CharacterSlot slot = slots.activeSlot();
         if (slot == null) {
            PENDING_SELECTION.add(player.getUUID());
         } else {
            syncHardcore(player, slot.lastLife);
         }
         return;
      }

      int limit = SlotLimits.limit(player);
      int index = loginIndex(slots, limit);
      if (index < 0) {
         openSelection(player);
         return;
      }

      // Si es el mismo personaje que estaba jugando y nadie se quedó a medio cambiar, el cuerpo que
      // Minecraft acaba de cargar ya es el suyo: se sigue con él. Ver resume().
      if (canResume(slots, index)) {
         resume(player, index);
      } else {
         enter(player, index, true);
      }
   }

   /**
    * Con qué personaje entra al conectarse, o -1 si toca pantalla de selección.
    *
    * <p>Manda el que estaba jugando; el más reciente solo es el recambio para cuando ese no vale
    * —por ejemplo si se desconectó estando en la pantalla, que deja el activo en -1—.
    */
   public static int loginIndex(PlayerSlots slots, int limit) {
      int index = slots.active;
      if (index < 0 || index >= limit || !slots.slot(index).sealed) {
         index = slots.lastPlayed();
      }

      return index >= 0 && index < limit ? index : -1;
   }

   /** Si el cuerpo que trae puesto el jugador ya es el de ese personaje y no hay que restaurar nada. */
   public static boolean canResume(PlayerSlots slots, int index) {
      return index >= 0 && index == slots.active && !slots.swapping;
   }

   /**
    * Sigue con el personaje que ya se estaba jugando, sin tocarle nada.
    *
    * <p>Esta es la diferencia entre perder una tarde de juego y no perderla. El cuerpo del personaje
    * activo vive en el fichero de jugador de Minecraft, que es el que se guarda solo cada pocos
    * minutos y al apagar; la copia de aquí es del último cambio de personaje. Si el servidor se cayó
    * sin avisar, la copia es la vieja y el fichero de Minecraft el bueno, así que al entrar <b>no se
    * restaura nada</b>: se toma lo que trae puesto y se vuelve a copiar aquí.
    *
    * <p>Restaurar solo tiene sentido cuando el cuerpo cargado es de otro personaje, que es justo lo
    * que dice {@code active}: cambiar de personaje deja siempre el cuerpo del elegido.
    */
   private static void resume(ServerPlayer player, int index) {
      PlayerSlots slots = SlotStore.get(player.getUUID());
      CharacterSlot slot = slots.slot(index);
      slots.active = index;

      // Antes de copiar nada: si llega sin curios puestos y su personaje tenía, se los devolvemos.
      // Una versión anterior se los quitaba sin querer al guardar, y como aquí manda lo que trae
      // puesto, capturar sin mirar convertiría aquella pérdida en definitiva.
      List<ItemStack> back = com.personajes.compat.CuriosBridge.rescue(
         player, slot.body.getList("Curios", net.minecraft.nbt.Tag.TAG_COMPOUND)
      );
      if (!back.isEmpty()) {
         Personajes.LOGGER.info(
            "Devueltos {} curios guardados a {}: llegó sin ellos puestos",
            back.size(), player.getGameProfile().getName()
         );
         tell(player, Component.translatable("personajes.curios.recovered", back.size()).withStyle(ChatFormatting.AQUA));
      }

      slot.body = Body.capture(player);
      slot.warmod = WarModBridge.export(player);
      slot.lastPlayed = System.currentTimeMillis();
      CHOOSING.remove(player.getUUID());
      SlotStore.save(player.getUUID());
      syncHardcore(player, slot.lastLife);
      tellProtection(player, slot);
   }

   /** Guarda a todo el que esté conectado. Se llama al apagar el servidor y con cada guardado suyo. */
   public static void saveAll(net.minecraft.server.MinecraftServer server) {
      for (ServerPlayer player : server.getPlayerList().getPlayers()) {
         try {
            saveActive(player);
         } catch (RuntimeException e) {
            Personajes.LOGGER.error("No se pudo guardar el personaje de {}", player.getGameProfile().getName(), e);
         }
      }
   }

   /**
    * La primera vez que un jugador entra con este mod puesto, lo que ya tenía <b>se conserva</b>.
    *
    * <p>Quien llevaba meses en el servidor no puede perder su inventario, su experiencia ni su cama
    * porque se instale un mod: su personaje de siempre pasa a ser el del primer hueco, tal cual, con
    * la clase que ya tuviera en warMod. Para un jugador nuevo esto es lo mismo, solo que lo que se
    * adopta está vacío.
    *
    * <p>Lo único que falta, si nunca eligió clase, es elegirla: y eso no toca nada de lo que lleva.
    */
   private static void adopt(ServerPlayer player) {
      PlayerSlots slots = SlotStore.get(player.getUUID());
      CharacterSlot slot = slots.slot(0);
      slot.sealed = true;
      slot.body = Body.capture(player);
      slot.warmod = WarModBridge.export(player);
      slot.lastPlayed = System.currentTimeMillis();
      slots.active = 0;
      slots.swapping = false;
      CHOOSING.remove(player.getUUID());
      SlotStore.save(player.getUUID());
      syncHardcore(player, false);

      if (slot.hasClass()) {
         tell(player, Component.translatable("personajes.adopted").withStyle(ChatFormatting.GREEN));
         return;
      }

      // Sin clase todavía: se elige en espectador, como siempre, pero sin perder nada.
      tell(player, Component.translatable("personajes.adopted_choose").withStyle(ChatFormatting.GOLD));
      askForClass(player, 0);
   }

   /** Abre la pantalla directamente en la elección de clase para ese hueco. */
   public static void askForClass(ServerPlayer player, int index) {
      CHOOSING.add(player.getUUID());
      player.setGameMode(GameType.SPECTATOR);
      REOPENED.put(player.getUUID(), (long)player.server.getTickCount());
      com.personajes.menu.CharacterMenu.open(player, index);
   }

   public static void onLogout(ServerPlayer player) {
      saveActive(player);
      CHOOSING.remove(player.getUUID());
      PENDING_SELECTION.remove(player.getUUID());
      REOPENED.remove(player.getUUID());
      SlotStore.save(player.getUUID());
   }

   /** Guarda en su slot lo que el jugador lleva encima ahora mismo. */
   public static void saveActive(ServerPlayer player) {
      PlayerSlots slots = SlotStore.get(player.getUUID());
      CharacterSlot slot = slots.activeSlot();
      // Muerto, su cuerpo ya lo guardó onDeath; el de ahora está vacío.
      if (slot == null || isChoosing(player) || player.isDeadOrDying()) {
         return;
      }

      slot.body = Body.capture(player);
      slot.warmod = WarModBridge.export(player);
      slot.lastPlayed = System.currentTimeMillis();
      SlotStore.save(player.getUUID());
   }

   // --- la pantalla de selección ------------------------------------------------------------------

   /**
    * Deja al jugador eligiendo: en espectador, sin cuerpo y sin poder morirse.
    *
    * <p>Espectador y no aventura porque en aventura seguiría estando ahí para los mobs, y un
    * personaje a medio elegir que muere es justo el estado que no sabe arreglarse solo.
    */
   public static void openSelection(ServerPlayer player) {
      openSelection(player, true);
   }

   /**
    * @param immediately en false la pantalla la abre el repaso un segundo después. Hace falta al
    *     reaparecer: en ese instante el cliente está recargando el mundo y una pantalla enviada
    *     justo ahí se le cae por el camino, y el jugador se queda de espectador sin nada delante.
    */
   public static void openSelection(ServerPlayer player, boolean immediately) {
      saveActive(player);
      PlayerSlots slots = SlotStore.get(player.getUUID());
      slots.active = -1;
      CHOOSING.add(player.getUUID());
      player.setGameMode(GameType.SPECTATOR);
      SlotStore.save(player.getUUID());
      syncHardcore(player, false);
      tell(player, Component.translatable("personajes.selection.open").withStyle(ChatFormatting.GOLD));

      long now = (long)player.server.getTickCount();
      if (immediately) {
         REOPENED.put(player.getUUID(), now);
         com.personajes.menu.CharacterMenu.open(player);
      } else {
         REOPENED.put(player.getUUID(), now - REOPEN_TICKS + 20L);
      }
   }

   /**
    * Vuelve a abrir la pantalla al que la cierra sin elegir.
    *
    * <p>Sin esto, cerrar con Escape te deja de espectador y sin forma de volver salvo el comando, que
    * es justo el agujero por el que se cuela la gente que no sabe qué ha pasado.
    *
    * <p>Con dos cuidados, aprendidos a base de dejar a alguien sin poder jugar: no se reabre encima
    * de <b>ningún</b> otro menú —si otro mod tiene su pantalla abierta, manda la suya— y entre un
    * intento y el siguiente pasan unos segundos. Dos pantallas reabriéndose cada segundo se pelean
    * entre ellas y el jugador solo ve un parpadeo en el que no le da tiempo ni a pulsar.
    */
   public static void sweep(net.minecraft.server.MinecraftServer server) {
      if (CHOOSING.isEmpty()) {
         return;
      }

      long now = (long)server.getTickCount();
      for (ServerPlayer player : server.getPlayerList().getPlayers()) {
         if (!CHOOSING.contains(player.getUUID()) || player.containerMenu instanceof com.personajes.menu.CharacterMenu) {
            continue;
         }

         // Cualquier otro menú abierto: es de otro, y se le deja.
         if (player.containerMenu != player.inventoryMenu) {
            continue;
         }

         Long last = REOPENED.get(player.getUUID());
         if (last != null && now - last < REOPEN_TICKS) {
            continue;
         }

         REOPENED.put(player.getUUID(), now);
         com.personajes.menu.CharacterMenu.open(player);
      }
   }

   /** Lista los personajes por el chat. La pantalla de verdad se monta encima de esto. */
   public static void describe(ServerPlayer player) {
      PlayerSlots slots = SlotStore.get(player.getUUID());
      int limit = SlotLimits.limit(player);
      tell(player, Component.translatable("personajes.selection.title", limit).withStyle(ChatFormatting.WHITE));
      for (int i = 0; i < limit; i++) {
         CharacterSlot slot = slots.slot(i);
         Component line;
         if (!slot.sealed) {
            line = Component.translatable("personajes.selection.empty", i + 1, i + 1).withStyle(ChatFormatting.GRAY);
         } else {
            String classId = slot.warmod.getString("warmod_class");
            String name = slot.name.isEmpty()
               ? com.personajes.compat.WarModBridge.classLabel(classId).map(l -> l.replaceAll("§.", "")).orElse(classId)
               : slot.name;
            // La traducción lleva el número dos veces (hueco y comando): sin los tres valores sale «%s».
            line = Component.translatable("personajes.selection.slot", i + 1, name, i + 1)
               .withStyle(slot.lastLife ? ChatFormatting.RED : ChatFormatting.GREEN);
         }

         tell(player, line);
      }
   }

   // --- crear, entrar y borrar ---------------------------------------------------------------------

   /**
    * La elección que llega de {@code /clase elegir}: la pantalla de clase de FancyMenu tapa la página
    * de clases de {@link com.personajes.menu.CharacterMenu}, así que el hueco es el de esa página. Sin
    * ella abierta no hay hueco que crear.
    */
   public static boolean chooseFromScreen(ServerPlayer player, String classId, String weapon, List<String> spells) {
      int target = player.containerMenu instanceof com.personajes.menu.CharacterMenu menu ? menu.classTarget() : -1;
      if (target < 0) {
         tell(player, Component.translatable("personajes.err.not_choosing").withStyle(ChatFormatting.RED));
         return false;
      }

      player.closeContainer();
      return create(player, target, classId, weapon, spells);
   }

   /**
    * Lo que hace la pantalla de FancyMenu al pulsar un hueco libre: ir directo a elegir clase para él,
    * sin la página de aviso del cofre (la pantalla ya enseña que está vacío).
    */
   public static boolean startNew(ServerPlayer player, int index) {
      if (index < 0 || index >= SlotLimits.limit(player)) {
         tell(player, Component.translatable("personajes.err.no_slot", index + 1).withStyle(ChatFormatting.RED));
         return false;
      }

      CharacterSlot slot = SlotStore.get(player.getUUID()).slot(index);
      if (slot.sealed && slot.hasClass()) {
         tell(player, Component.translatable("personajes.err.taken", index + 1).withStyle(ChatFormatting.RED));
         return false;
      }

      com.personajes.menu.CharacterMenu.open(player, index);
      return true;
   }

   /** Crea un personaje en un slot vacío y lo sella con la clase elegida. */
   public static boolean create(ServerPlayer player, int index, String classId) {
      return create(player, index, classId, null, List.of());
   }

   /** Lo mismo, con el arma y los hechizos de salida que eligió (null y vacía para los de siempre). */
   public static boolean create(ServerPlayer player, int index, String classId, String weapon, List<String> spells) {
      PlayerSlots slots = SlotStore.get(player.getUUID());
      if (index < 0 || index >= SlotLimits.limit(player)) {
         tell(player, Component.translatable("personajes.err.no_slot", index + 1).withStyle(ChatFormatting.RED));
         return false;
      }

      CharacterSlot slot = slots.slot(index);
      // Un hueco con personaje al que solo le falta la clase (el jugador de siempre): se le pone la
      // clase sin tocar nada de lo que lleva. Cualquier otro hueco ocupado no se puede reutilizar.
      boolean choosingForCurrent = slot.sealed && !slot.hasClass();
      if (slot.sealed && !choosingForCurrent) {
         tell(player, Component.translatable("personajes.err.taken", index + 1).withStyle(ChatFormatting.RED));
         return false;
      }

      if (!WarModBridge.classIds().contains(classId)) {
         tell(player, Component.translatable("personajes.err.no_class", classId).withStyle(ChatFormatting.RED));
         return false;
      }

      // Desde la pantalla de selección no hay ningún hueco activo (active = -1): antes de ponerle la
      // clase hay que meterse en ese personaje, o se le pondría al cuerpo vacío del espectador.
      if (choosingForCurrent && slots.active != index && !enter(player, index, false)) {
         return false;
      }

      CHOOSING.remove(player.getUUID());

      if (!choosingForCurrent) {
         saveActive(player);
         slots.active = index;
         slots.swapping = true;
         SlotStore.save(player.getUUID());
         // Personaje nuevo: empieza de cero, ni objetos ni progreso del anterior. Lo que llevara
         // puesto va a la papelera antes de nada, por si esto no debía haber pasado.
         discard(player, slots);
         WarModBridge.wipe(player);
         Body.clear(player);
      }

      leaveSpectator(player);
      WarModBridge.chooseClass(player, classId, Personajes.config().giveClassKit, weapon, spells);

      slot.sealed = true;
      slot.name = "";
      slot.lastLife = false;
      slot.lastPlayed = System.currentTimeMillis();
      if (!choosingForCurrent) {
         slot.pvpProtectionTicks = (long)(Personajes.config().newCharacterProtectionHours * 72000.0);
         toOrigin(player);
      } else if (!Body.teleportToStored(player, slot.body)) {
         // El de siempre vuelve a donde estaba antes de la pantalla, no a donde movió la cámara.
         toOrigin(player);
      }

      slot.body = Body.capture(player);
      slot.warmod = WarModBridge.export(player);
      slots.swapping = false;
      SlotStore.save(player.getUUID());
      syncHardcore(player, false);
      tell(player, Component.translatable("personajes.created", index + 1, com.personajes.compat.WarModBridge.classLabel(classId).map(l -> l.replaceAll("§.", "")).orElse(classId)).withStyle(ChatFormatting.GREEN));
      if (slot.pvpProtectionTicks > 0) {
         tell(player, Component.translatable("personajes.protection.granted", formatTicks(slot.pvpProtectionTicks))
            .withStyle(ChatFormatting.AQUA));
      }
      return true;
   }

   /** Se mete en la piel de un personaje ya creado. */
   public static boolean enter(ServerPlayer player, int index, boolean login) {
      PlayerSlots slots = SlotStore.get(player.getUUID());
      if (index < 0 || index >= SlotLimits.limit(player)) {
         tell(player, Component.translatable("personajes.err.no_slot", index + 1).withStyle(ChatFormatting.RED));
         return false;
      }

      CharacterSlot slot = slots.slot(index);
      if (!slot.sealed) {
         tell(player, Component.translatable("personajes.err.empty", index + 1).withStyle(ChatFormatting.RED));
         return false;
      }

      if (!login) {
         saveActive(player);
      }

      CHOOSING.remove(player.getUUID());
      slots.active = index;
      // A partir de aquí el cuerpo que lleva puesto deja de ser de nadie hasta que termine el
      // cambio: si el servidor se cae en medio, al volver se restaura el guardado. Ver PlayerSlots.
      slots.swapping = true;
      SlotStore.save(player.getUUID());
      leaveSpectator(player);
      // Primero warMod —que fija la vida máxima de la clase— y después el cuerpo, que la rellena.
      WarModBridge.restore(player, slot.warmod);

      // Un hueco sellado con el cuerpo vacío es basura de una versión anterior o de un guardado que
      // se perdió. Restaurarlo encima de alguien que llega con cosas sería borrárselas: en ese caso
      // manda lo que lleva encima y el hueco se queda con ello.
      if (!Body.hasItems(slot.body) && Body.carrying(player)) {
         Personajes.LOGGER.warn(
            "El hueco {} de {} estaba vacío y el jugador llegó con objetos: se conserva lo que lleva",
            index + 1, player.getGameProfile().getName()
         );
         toOrigin(player);
         slot.body = Body.capture(player);
         tell(player, Component.translatable("personajes.kept").withStyle(ChatFormatting.YELLOW));
      } else {
         Body.restore(player, slot.body);
         // Sin posición guardada se quedaría donde movió la cámara de espectador.
         if (!slot.body.contains("X")) {
            toOrigin(player);
         }
      }
      slot.lastPlayed = System.currentTimeMillis();
      slots.swapping = false;
      SlotStore.save(player.getUUID());
      syncHardcore(player, slot.lastLife);
      tell(player, Component.translatable("personajes.entered", index + 1).withStyle(ChatFormatting.GREEN));
      tellProtection(player, slot);
      return true;
   }

   /** Borra un personaje: se pierden sus objetos y su progreso, que es de lo que va esto. */
   public static boolean delete(ServerPlayer player, int index) {
      PlayerSlots slots = SlotStore.get(player.getUUID());
      if (index < 0 || index >= SlotLimits.limit(player)) {
         return false;
      }

      CharacterSlot slot = slots.slot(index);
      if (!slot.sealed) {
         tell(player, Component.translatable("personajes.err.empty", index + 1).withStyle(ChatFormatting.RED));
         return false;
      }

      if (slots.active == index) {
         slots.swapping = true;
         SlotStore.save(player.getUUID());
         discard(player, slots);
         WarModBridge.wipe(player);
         Body.clear(player);
         slots.active = -1;
         CHOOSING.add(player.getUUID());
         player.setGameMode(GameType.SPECTATOR);
      }

      slot.wipe();
      slots.swapping = false;
      SlotStore.save(player.getUUID());
      syncHardcore(player, false);
      tell(player, Component.translatable("personajes.deleted", index + 1).withStyle(ChatFormatting.YELLOW));
      describe(player);
      return true;
   }

   // --- vidas ---------------------------------------------------------------------------------

   /**
    * La primera muerte no cuesta nada salvo el susto: se le guarda todo y se le deja con una vida.
    * La segunda borra el personaje.
    *
    * <p>El inventario se captura y se vacía <b>antes</b> de que Minecraft suelte nada, porque una vez
    * que los objetos salen del inventario ya no hay forma limpia de recuperarlos.
    */
   public static void onDeath(ServerPlayer player) {
      PlayerSlots slots = SlotStore.get(player.getUUID());
      CharacterSlot slot = slots.activeSlot();
      if (slot == null) {
         return;
      }

      CompoundTag body = Body.capture(player);
      // Lo que lleva fuera del inventario —anillos y disfraz— lo sueltan sus mods por su cuenta al
      // morir, cada uno con su enganche. Se guarda aquí y se le quita del cuerpo antes de que les
      // toque el turno: así el que decide si algo cae al suelo es este mod y solo este mod. Sin
      // esto, la cosmética caía al suelo Y volvía al reaparecer, que es duplicarla.
      List<ItemStack> curios = com.personajes.compat.CuriosBridge.items(player);
      List<ItemStack> cosmetic = com.personajes.compat.CosmeticBridge.items(player);

      if (!slot.lastLife) {
         slot.lastLife = true;
         // Sin esto se guardaría la vida a cero y los efectos que lo mataron, y al reaparecer se
         // moriría otra vez en el sitio: la segunda muerte borra el personaje.
         Body.reviveReady(body);
         // La cama o el ancla se conservan: reaparece en ella. Solo se pierden con la última vida,
         // cuando el personaje se acaba.
         slot.body = body;
         player.getInventory().clearContent();
         com.personajes.compat.CuriosBridge.clear(player);
         com.personajes.compat.CosmeticBridge.clear(player);
         SlotStore.save(player.getUUID());
         tell(player, Component.translatable("personajes.death.first").withStyle(ChatFormatting.RED));
         return;
      }

      // Segunda muerte: el personaje se acaba aquí.
      Body.forgetRespawn(player);
      player.getInventory().clearContent();
      com.personajes.compat.CuriosBridge.clear(player);
      com.personajes.compat.CosmeticBridge.clear(player);
      if (Personajes.config().dropOnFinalDeath && player.level() instanceof ServerLevel level) {
         List<ItemStack> items = Body.items(body, level.registryAccess());
         items.addAll(curios);
         items.addAll(cosmetic);
         for (ItemStack stack : items) {
            net.minecraft.world.entity.item.ItemEntity entity =
               new net.minecraft.world.entity.item.ItemEntity(level, player.getX(), player.getY(), player.getZ(), stack);
            entity.setDefaultPickUpDelay();
            level.addFreshEntity(entity);
         }
      }

      slot.wipe();
      slots.active = -1;
      PENDING_SELECTION.add(player.getUUID());
      WarModBridge.wipe(player);
      SlotStore.save(player.getUUID());
      tell(player, Component.translatable("personajes.death.final").withStyle(ChatFormatting.DARK_RED));
   }

   /** Tras reaparecer: o vuelve a la pantalla porque se quedó sin personaje, o sigue con el suyo. */
   public static void onRespawn(ServerPlayer player) {
      if (PENDING_SELECTION.remove(player.getUUID())) {
         Body.clear(player);
         openSelection(player, false);
         return;
      }

      PlayerSlots slots = SlotStore.get(player.getUUID());
      CharacterSlot slot = slots.activeSlot();
      if (slot == null) {
         return;
      }

      // Al reaparecer la entidad es otra: hay que devolverle lo que llevaba y volver a avisar al
      // cliente de que sigue a una vida. Sin teletransporte: reaparece en su cama, no donde cayó.
      Body.restore(player, slot.body, false);
      syncHardcore(player, slot.lastLife);
   }

   /** Ganar un punto de habilidad devuelve el corazón perdido. El punto no se gasta. */
   public static void onPointGained(ServerPlayer player) {
      PlayerSlots slots = SlotStore.get(player.getUUID());
      CharacterSlot slot = slots.activeSlot();
      if (slot == null || !slot.lastLife) {
         return;
      }

      slot.lastLife = false;
      SlotStore.save(player.getUUID());
      syncHardcore(player, false);
      tell(player, Component.translatable("personajes.life.recovered").withStyle(ChatFormatting.AQUA));
   }

   // --- utilidades ------------------------------------------------------------------------------

   /**
    * Saca al jugador del espectador en el que lo dejó la pantalla.
    *
    * <p>Solo si estaba en espectador: a un administrador que entre a su personaje desde creativo no
    * hay por qué tirarlo a supervivencia.
    */
   /** Guarda en la papelera lo que el jugador lleva encima, si es que lleva algo. */
   private static void discard(ServerPlayer player, PlayerSlots slots) {
      if (Body.carrying(player)) {
         slots.trash = Body.capture(player);
      }
   }

   /**
    * Le devuelve a un jugador lo último que se le quitó.
    *
    * @return false si no había nada guardado.
    */
   public static boolean recover(ServerPlayer player) {
      PlayerSlots slots = SlotStore.get(player.getUUID());
      if (!Body.hasItems(slots.trash)) {
         return false;
      }

      // Solo los objetos: ni la posición, ni la vida, ni la experiencia del cuerpo desechado.
      for (net.minecraft.world.item.ItemStack stack : Body.items(slots.trash, player.level().registryAccess())) {
         if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
         }
      }

      slots.trash = new net.minecraft.nbt.CompoundTag();
      SlotStore.save(player.getUUID());
      saveActive(player);
      return true;
   }

   private static void leaveSpectator(ServerPlayer player) {
      if (player.isSpectator()) {
         player.setGameMode(GameType.SURVIVAL);
      }

      player.resetFallDistance();
      player.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
   }

   /**
    * Al bloque 0,0 del mundo normal, de pie sobre el suelo (bajo las hojas si cae en un árbol). Es donde
    * empieza todo personaje nuevo, esté donde esté la cámara del espectador: si no, bastaba con volar
    * a donde quisieras antes de elegir. Reaparece en el spawn del mundo hasta que duerma en una cama.
    */
   private static void toOrigin(ServerPlayer player) {
      ServerLevel level = player.server.overworld();
      level.getChunk(0, 0);
      int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 0);
      player.teleportTo(level, 0.5, y, 0.5, 0.0F, 0.0F);
      player.resetFallDistance();
      player.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
      Body.forgetRespawn(player);
   }

   // --- protección contra jugadores ----------------------------------------------------------------

   /** Si el personaje que lleva ahora no puede herir ni ser herido por otros jugadores. */
   public static boolean isProtected(ServerPlayer player) {
      return isProtected(player.getUUID());
   }

   /** Lo mismo por UUID, esté conectado o no: se lee del personaje con el que jugó por última vez. */
   public static boolean isProtected(UUID player) {
      CharacterSlot slot = SlotStore.get(player).activeSlot();
      return slot != null && !CHOOSING.contains(player) && slot.pvpProtectionTicks > 0;
   }

   /** Cuenta el tiempo jugado. Se llama una vez por segundo. */
   public static void tickProtection(net.minecraft.server.MinecraftServer server) {
      for (ServerPlayer player : server.getPlayerList().getPlayers()) {
         if (!isProtected(player)) {
            continue;
         }

         CharacterSlot slot = SlotStore.get(player.getUUID()).activeSlot();
         slot.pvpProtectionTicks = Math.max(0L, slot.pvpProtectionTicks - 20L);
         if (slot.pvpProtectionTicks == 0L) {
            SlotStore.save(player.getUUID());
            tell(player, Component.translatable("personajes.protection.ended").withStyle(ChatFormatting.GOLD));
         }
      }
   }

   /** Renuncia a la protección para siempre. @return false si no tenía. */
   public static boolean dropProtection(ServerPlayer player) {
      if (!isProtected(player)) {
         return false;
      }

      SlotStore.get(player.getUUID()).activeSlot().pvpProtectionTicks = 0L;
      SlotStore.save(player.getUUID());
      return true;
   }

   public static long protectionTicks(ServerPlayer player) {
      return isProtected(player) ? SlotStore.get(player.getUUID()).activeSlot().pvpProtectionTicks : 0L;
   }

   private static void tellProtection(ServerPlayer player, CharacterSlot slot) {
      if (slot.pvpProtectionTicks > 0) {
         tell(player, Component.translatable("personajes.protection.left", formatTicks(slot.pvpProtectionTicks))
            .withStyle(ChatFormatting.AQUA));
      }
   }

   public static String formatTicks(long ticks) {
      long minutes = (ticks / 20L + 59L) / 60L;
      return String.format("%d h %02d min", minutes / 60L, minutes % 60L);
   }

   public static void syncHardcore(ServerPlayer player, boolean lastLife) {
      if (NetworkRegistry.hasChannel(player.connection, HardcorePayload.TYPE.id())) {
         PacketDistributor.sendToPlayer(player, new HardcorePayload(lastLife));
      }
   }

   private static void tell(ServerPlayer player, Component text) {
      player.sendSystemMessage(text);
   }
}
