package com.personajes.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.personajes.compat.WarModBridge;
import com.personajes.perm.SlotLimits;
import com.personajes.slot.SlotManager;
import com.personajes.slot.SlotStore;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * {@code /personaje} para el jugador y {@code /personajes} para quien manda.
 *
 * <p>Los comandos son la base: la pantalla con botones que viene después no hace otra cosa que
 * llamar aquí. Así todo lo que decide se comprueba en el servidor y se puede probar sin cliente.
 */
public final class PersonajeCommand {
   private static final SuggestionProvider<CommandSourceStack> CLASSES =
      (context, builder) -> SharedSuggestionProvider.suggest(WarModBridge.classIds(), builder);

   private PersonajeCommand() {
   }

   public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
      dispatcher.register(Commands.literal("personaje")
         .executes(context -> selection(context))
         .then(Commands.literal("lista").executes(PersonajeCommand::list))
         .then(Commands.literal("usar")
            .then(Commands.argument("slot", IntegerArgumentType.integer(1, 32)).executes(PersonajeCommand::use)))
         .then(Commands.literal("nuevo")
            .then(Commands.argument("slot", IntegerArgumentType.integer(1, 32)).executes(PersonajeCommand::startNew)))
         .then(Commands.literal("crear")
            .then(Commands.argument("slot", IntegerArgumentType.integer(1, 32))
               .then(Commands.argument("clase", StringArgumentType.word()).suggests(CLASSES)
                  .executes(PersonajeCommand::create))))
         .then(Commands.literal("proteccion")
            .executes(PersonajeCommand::protection)
            .then(Commands.literal("quitar")
               .executes(PersonajeCommand::protectionWarn)
               .then(Commands.literal("confirmar").executes(PersonajeCommand::protectionDrop))))
         .then(Commands.literal("borrar")
            .then(Commands.argument("slot", IntegerArgumentType.integer(1, 32))
               .then(Commands.literal("confirmar").executes(PersonajeCommand::delete)))));

      dispatcher.register(Commands.literal("personajes")
         .requires(source -> source.hasPermission(2))
         .then(Commands.literal("recuperar")
            .then(Commands.argument("jugador", EntityArgument.player()).executes(PersonajeCommand::recover)))
         .then(Commands.literal("slots")
            .then(Commands.argument("jugador", EntityArgument.player())
               .executes(PersonajeCommand::showSlots)
               .then(Commands.argument("cantidad", IntegerArgumentType.integer(0, 32))
                  .executes(PersonajeCommand::grantSlots)))));
   }

   private static int selection(CommandContext<CommandSourceStack> context) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
      ServerPlayer player = context.getSource().getPlayerOrException();
      SlotManager.openSelection(player);
      return 1;
   }

   private static int list(CommandContext<CommandSourceStack> context) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
      SlotManager.describe(context.getSource().getPlayerOrException());
      return 1;
   }

   private static int use(CommandContext<CommandSourceStack> context) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
      ServerPlayer player = context.getSource().getPlayerOrException();
      // Desde la pantalla de FancyMenu llega con el menú de huecos abierto; desde el cofre, ya cerrado.
      if (player.containerMenu instanceof com.personajes.menu.CharacterMenu) {
         player.closeContainer();
      }

      return SlotManager.enter(player, IntegerArgumentType.getInteger(context, "slot") - 1, false) ? 1 : 0;
   }

   private static int startNew(CommandContext<CommandSourceStack> context) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
      ServerPlayer player = context.getSource().getPlayerOrException();
      return SlotManager.startNew(player, IntegerArgumentType.getInteger(context, "slot") - 1) ? 1 : 0;
   }

   private static int create(CommandContext<CommandSourceStack> context) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
      ServerPlayer player = context.getSource().getPlayerOrException();
      return SlotManager.create(
         player,
         IntegerArgumentType.getInteger(context, "slot") - 1,
         StringArgumentType.getString(context, "clase")
      ) ? 1 : 0;
   }

   private static int delete(CommandContext<CommandSourceStack> context) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
      ServerPlayer player = context.getSource().getPlayerOrException();
      return SlotManager.delete(player, IntegerArgumentType.getInteger(context, "slot") - 1) ? 1 : 0;
   }

   private static int protection(CommandContext<CommandSourceStack> context) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
      ServerPlayer player = context.getSource().getPlayerOrException();
      long ticks = SlotManager.protectionTicks(player);
      context.getSource().sendSuccess(() -> ticks > 0
         ? Component.translatable("personajes.protection.left", SlotManager.formatTicks(ticks))
         : Component.translatable("personajes.protection.none"), false);
      return ticks > 0 ? 1 : 0;
   }

   private static int protectionWarn(CommandContext<CommandSourceStack> context) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
      ServerPlayer player = context.getSource().getPlayerOrException();
      if (!SlotManager.isProtected(player)) {
         context.getSource().sendFailure(Component.translatable("personajes.protection.none"));
         return 0;
      }

      context.getSource().sendSuccess(() -> Component.translatable("personajes.protection.confirm"), false);
      return 1;
   }

   private static int protectionDrop(CommandContext<CommandSourceStack> context) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
      ServerPlayer player = context.getSource().getPlayerOrException();
      if (!SlotManager.dropProtection(player)) {
         context.getSource().sendFailure(Component.translatable("personajes.protection.none"));
         return 0;
      }

      context.getSource().sendSuccess(() -> Component.translatable("personajes.protection.dropped"), false);
      return 1;
   }

   /** Le devuelve a alguien lo último que el mod le quitó: la red por si algo salió mal. */
   private static int recover(CommandContext<CommandSourceStack> context) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
      ServerPlayer target = EntityArgument.getPlayer(context, "jugador");
      boolean done = SlotManager.recover(target);
      context.getSource().sendSuccess(
         () -> Component.translatable(done ? "personajes.admin.recovered" : "personajes.admin.nothing", target.getGameProfile().getName()),
         true
      );
      return done ? 1 : 0;
   }

   private static int showSlots(CommandContext<CommandSourceStack> context) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
      ServerPlayer target = EntityArgument.getPlayer(context, "jugador");
      int limit = SlotLimits.limit(target);
      int granted = SlotStore.get(target.getUUID()).granted;
      context.getSource().sendSuccess(
         () -> Component.translatable("personajes.admin.slots", target.getGameProfile().getName(), limit, granted), false
      );
      return limit;
   }

   private static int grantSlots(CommandContext<CommandSourceStack> context) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
      ServerPlayer target = EntityArgument.getPlayer(context, "jugador");
      int amount = IntegerArgumentType.getInteger(context, "cantidad");
      SlotStore.get(target.getUUID()).granted = amount;
      SlotStore.save(target.getUUID());
      int limit = SlotLimits.limit(target);
      context.getSource().sendSuccess(
         () -> Component.translatable("personajes.admin.granted", target.getGameProfile().getName(), amount, limit), true
      );
      return limit;
   }
}
