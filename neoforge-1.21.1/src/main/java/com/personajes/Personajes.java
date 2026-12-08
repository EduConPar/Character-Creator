package com.personajes;

import com.personajes.command.PersonajeCommand;
import com.personajes.compat.WarModBridge;
import com.personajes.config.PersonajesConfig;
import com.personajes.net.HardcorePayload;
import com.personajes.perm.SlotLimits;
import com.personajes.slot.SlotManager;
import com.personajes.slot.SlotStore;
import java.nio.file.Path;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.server.permission.events.PermissionGatherEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Slots de personaje: cada jugador lleva varios personajes, cada uno con su clase, sus cosas y sus
 * vidas, y elige con cuál juega.
 *
 * <p>Las clases y los árboles de habilidades siguen siendo de warMod; aquí solo se guarda y se
 * restaura lo que él dice a través de {@code com.warmod.api.CharacterApi}. Ver
 * {@link com.personajes.compat.WarModBridge}.
 */
@Mod(Personajes.MOD_ID)
public class Personajes {
   public static final String MOD_ID = "personajes";
   public static final Logger LOGGER = LoggerFactory.getLogger("Personajes");

   private static PersonajesConfig config;

   public Personajes(IEventBus modBus) {
      Path path = FMLPaths.CONFIGDIR.get().resolve("personajes.json");
      config = PersonajesConfig.load(path);

      modBus.addListener(RegisterPayloadHandlersEvent.class, event -> {
         event.registrar("1").playToClient(
            HardcorePayload.TYPE,
            HardcorePayload.CODEC,
            (payload, context) -> context.enqueueWork(() -> com.personajes.client.LastLifeState.set(payload.lastLife()))
         );
         // Opcional: un cliente con una versión anterior del mod entra igual y se queda con el cofre.
         event.registrar("1").optional().playToClient(
            com.personajes.net.SlotsPayload.TYPE,
            com.personajes.net.SlotsPayload.CODEC,
            (payload, context) -> context.enqueueWork(() -> com.personajes.client.SelectionScreen.open(payload))
         );
      });

      IEventBus gameBus = NeoForge.EVENT_BUS;

      gameBus.addListener(PermissionGatherEvent.Nodes.class, event -> event.addNodes(SlotLimits.SLOTS));

      gameBus.addListener(ServerStartingEvent.class, event -> {
         SlotStore.open(event.getServer());
         WarModBridge.onPointGained(SlotManager::onPointGained);
         WarModBridge.onClassChosen(SlotManager::chooseFromScreen);
         if (!WarModBridge.available()) {
            LOGGER.warn("warMod no está instalado: los personajes no tendrán clase ni árbol de habilidades");
         }
      });

      // El apagado, en dos tiempos y por este orden: primero se guarda lo que lleva puesto cada uno
      // —Minecraft todavía no ha desconectado a nadie— y el almacén se cierra al final del todo,
      // cuando ya no puede llegar ningún guardado más. Cerrarlo al principio tiraba a la basura
      // justamente los guardados de la desconexión de cada jugador.
      gameBus.addListener(ServerStoppingEvent.class, event -> SlotManager.saveAll(event.getServer()));
      gameBus.addListener(net.neoforged.neoforge.event.server.ServerStoppedEvent.class, event -> SlotStore.close());

      // Y con cada guardado del jugador que hace Minecraft por su cuenta —el automático cada pocos
      // minutos, el /save-all y el del apagado— se guarda también su personaje. Así lo que se pierde
      // en un corte de luz es como mucho lo mismo que pierde el juego, ni un minuto más.
      gameBus.addListener(PlayerEvent.SaveToFile.class, event -> {
         if (event.getEntity() instanceof ServerPlayer player) {
            SlotManager.saveActive(player);
         }
      });

      // Protección de personaje nuevo: ni recibe ni hace daño a otros jugadores. Va pronto para que
      // el golpe no llegue a contar para nada más (marca de combate de warMod, cazas de bounty…).
      gameBus.addListener(net.neoforged.bus.api.EventPriority.HIGH, net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent.class, event -> {
         if (!(event.getEntity() instanceof ServerPlayer victim)
            || !(event.getSource().getEntity() instanceof ServerPlayer attacker) || attacker == victim) {
            return;
         }

         if (SlotManager.isProtected(victim)) {
            event.setCanceled(true);
            attacker.displayClientMessage(net.minecraft.network.chat.Component.translatable(
               "personajes.protection.target", victim.getGameProfile().getName()).withStyle(net.minecraft.ChatFormatting.AQUA), true);
         } else if (SlotManager.isProtected(attacker)) {
            event.setCanceled(true);
            attacker.displayClientMessage(net.minecraft.network.chat.Component.translatable(
               "personajes.protection.self").withStyle(net.minecraft.ChatFormatting.AQUA), true);
         }
      });

      gameBus.addListener(RegisterCommandsEvent.class, event -> PersonajeCommand.register(event.getDispatcher()));

      // Una vez por segundo basta para reponer la pantalla a quien la cierre: hacerlo cada tick
      // sería mirar veinte veces por segundo una lista que casi siempre está vacía.
      gameBus.addListener(net.neoforged.neoforge.event.tick.ServerTickEvent.Post.class, event -> {
         if (event.getServer().getTickCount() % 20 == 0) {
            SlotManager.sweep(event.getServer());
            SlotManager.tickProtection(event.getServer());
         }
      });

      gameBus.addListener(PlayerEvent.PlayerLoggedInEvent.class, event -> {
         if (event.getEntity() instanceof ServerPlayer player) {
            try {
               SlotManager.onLogin(player);
            } catch (RuntimeException | LinkageError e) {
               LOGGER.error("Falló la entrada del personaje de {}", player.getGameProfile().getName(), e);
            }
         }
      });

      gameBus.addListener(PlayerEvent.PlayerLoggedOutEvent.class, event -> {
         if (event.getEntity() instanceof ServerPlayer player) {
            SlotManager.onLogout(player);
         }
      });

      // La muerte se atiende antes de que Minecraft suelte nada: ver SlotManager.onDeath. Va con la
      // prioridad más baja y comprobando la cancelación porque un tótem u otro mod puede impedir la
      // muerte: gastar una vida por una muerte que no llegó a ocurrir no tendría arreglo.
      gameBus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, LivingDeathEvent.class, event -> {
         if (!event.isCanceled() && event.getEntity() instanceof ServerPlayer player) {
            // Pase lo que pase aquí dentro, la muerte tiene que seguir su curso: si esto revienta a
            // medias, Minecraft no llega a mandar la pantalla de muerte y el jugador se queda tirado
            // en el suelo sin poder reaparecer ni hacer nada. Mejor un personaje mal guardado —que
            // se ve en el log— que alguien atrapado.
            try {
               SlotManager.onDeath(player);
            } catch (RuntimeException | LinkageError e) {
               LOGGER.error("Falló la muerte del personaje de {}", player.getGameProfile().getName(), e);
            }
         }
      });

      // La experiencia viaja dentro del personaje, así que no puede además caer en orbes: eso la
      // duplicaría en la primera muerte y la regalaría en la última.
      gameBus.addListener(net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent.class, event -> {
         if (event.getEntity() instanceof ServerPlayer player && !SlotManager.isChoosing(player)
            && SlotStore.get(player.getUUID()).activeSlot() != null) {
            event.setCanceled(true);
         }
      });

      gameBus.addListener(PlayerEvent.PlayerRespawnEvent.class, event -> {
         if (event.getEntity() instanceof ServerPlayer player) {
            // Igual que en la muerte: un fallo aquí dejaría la reaparición a medio hacer, y el
            // jugador clavado en la pantalla de muerte dándole al botón sin que pase nada.
            try {
               SlotManager.onRespawn(player);
            } catch (RuntimeException | LinkageError e) {
               LOGGER.error("Falló la vuelta a la vida de {}", player.getGameProfile().getName(), e);
            }
         }
      });

      LOGGER.info("Personajes cargado: {} slots gratis, tope {}", config.freeSlots, config.maxSlots);
   }

   public static PersonajesConfig config() {
      return config;
   }
}
