package com.personajes.slot;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.level.Level;

/**
 * El cuerpo de un personaje: todo lo que un jugador lleva encima y dónde está.
 *
 * <p>Se guarda y se devuelve entero al cambiar de personaje. Lo que <b>no</b> entra aquí es lo que es
 * de la cuenta y no del personaje —logros, estadísticas, rangos—, y lo que lleva warMod, que se
 * guarda aparte porque solo él sabe interpretarlo.
 */
public final class Body {
   private Body() {
   }

   /** ¿El cuerpo guardado tiene algún objeto? Un cuerpo sin objetos puede ser basura de una versión vieja. */
   public static boolean hasItems(CompoundTag tag) {
      return !tag.getList("Inventory", Tag.TAG_COMPOUND).isEmpty()
         || !tag.getList("EnderItems", Tag.TAG_COMPOUND).isEmpty()
         || !tag.getList("Curios", Tag.TAG_COMPOUND).isEmpty();
   }

   /** ¿El jugador lleva algo encima ahora mismo? */
   public static boolean carrying(ServerPlayer player) {
      for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
         if (!player.getInventory().getItem(i).isEmpty()) {
            return true;
         }
      }

      for (int i = 0; i < player.getEnderChestInventory().getContainerSize(); i++) {
         if (!player.getEnderChestInventory().getItem(i).isEmpty()) {
            return true;
         }
      }

      return false;
   }

   /** Vacía el cuerpo del jugador: es lo que ve un personaje recién creado. */
   public static void clear(ServerPlayer player) {
      player.getInventory().clearContent();
      player.getEnderChestInventory().clearContent();
      com.personajes.compat.CuriosBridge.clear(player);
      com.personajes.compat.CosmeticBridge.clear(player);
      player.removeAllEffects();
      player.setExperienceLevels(0);
      player.setExperiencePoints(0);
      player.setHealth(player.getMaxHealth());
      player.getFoodData().setFoodLevel(20);
      player.getFoodData().setSaturation(5.0F);
      player.setRemainingFireTicks(0);
      player.setAirSupply(player.getMaxAirSupply());
      forgetRespawn(player);
   }

   /** Sin cama ni ancla: reaparece en el spawn del mundo. */
   public static void forgetRespawn(ServerPlayer player) {
      player.setRespawnPosition(Level.OVERWORLD, null, 0.0F, false, false);
   }

   /** Lo mismo en un cuerpo guardado. */
   public static void forgetRespawn(CompoundTag tag) {
      tag.remove("RespawnX");
      tag.remove("RespawnY");
      tag.remove("RespawnZ");
      tag.remove("RespawnAngle");
      tag.remove("RespawnForced");
      tag.remove("RespawnDimension");
   }

   public static CompoundTag capture(ServerPlayer player) {
      HolderLookup.Provider registries = player.level().registryAccess();
      CompoundTag tag = new CompoundTag();

      tag.put("Inventory", player.getInventory().save(new ListTag()));
      tag.put("EnderItems", player.getEnderChestInventory().createTag(registries));
      // Los anillos y el disfraz también son del personaje, y cada mod los guarda por su cuenta.
      tag.put("Curios", com.personajes.compat.CuriosBridge.save(player));
      tag.put("Cosmetic", com.personajes.compat.CosmeticBridge.save(player));
      tag.putInt("SelectedSlot", player.getInventory().selected);

      tag.putInt("XpLevel", player.experienceLevel);
      tag.putFloat("XpProgress", player.experienceProgress);
      tag.putInt("XpTotal", player.totalExperience);

      tag.putFloat("Health", player.getHealth());
      CompoundTag food = new CompoundTag();
      player.getFoodData().addAdditionalSaveData(food);
      tag.put("Food", food);
      tag.putShort("Air", (short)player.getAirSupply());
      tag.putShort("Fire", (short)player.getRemainingFireTicks());

      ListTag effects = new ListTag();
      for (MobEffectInstance effect : player.getActiveEffects()) {
         effects.add(effect.save());
      }

      tag.put("Effects", effects);

      // Dónde estaba y dónde reaparece. Sin esto, cambiar de personaje te dejaría en el sitio del
      // anterior, que es justo lo que no se quiere: cada uno vive donde lo dejaste.
      tag.putString("Dimension", player.level().dimension().location().toString());
      tag.putDouble("X", player.getX());
      tag.putDouble("Y", player.getY());
      tag.putDouble("Z", player.getZ());
      tag.putFloat("Yaw", player.getYRot());
      tag.putFloat("Pitch", player.getXRot());

      BlockPos respawn = player.getRespawnPosition();
      if (respawn != null) {
         tag.putInt("RespawnX", respawn.getX());
         tag.putInt("RespawnY", respawn.getY());
         tag.putInt("RespawnZ", respawn.getZ());
         tag.putFloat("RespawnAngle", player.getRespawnAngle());
         tag.putBoolean("RespawnForced", player.isRespawnForced());
         tag.putString("RespawnDimension", player.getRespawnDimension().location().toString());
      }

      return tag;
   }

   /** Devuelve el cuerpo guardado y lleva al jugador a donde estaba ese personaje. */
   public static void restore(ServerPlayer player, CompoundTag tag) {
      restore(player, tag, true);
   }

   /**
    * Devuelve el cuerpo guardado.
    *
    * <p>Con {@code teleport} en false se queda donde esté, que es lo que hace falta al reaparecer:
    * la posición guardada es la del sitio donde murió, y devolverlo ahí sería soltarlo justo encima
    * de lo que lo mató.
    */
   public static void restore(ServerPlayer player, CompoundTag tag, boolean teleport) {
      HolderLookup.Provider registries = player.level().registryAccess();

      player.getInventory().clearContent();
      if (tag.contains("Inventory", Tag.TAG_LIST)) {
         player.getInventory().load(tag.getList("Inventory", Tag.TAG_COMPOUND));
      }

      player.getEnderChestInventory().clearContent();
      if (tag.contains("EnderItems", Tag.TAG_LIST)) {
         player.getEnderChestInventory().fromTag(tag.getList("EnderItems", Tag.TAG_COMPOUND), registries);
      }

      player.getInventory().selected = Math.max(0, Math.min(8, tag.getInt("SelectedSlot")));

      com.personajes.compat.CuriosBridge.load(player, tag.getList("Curios", Tag.TAG_COMPOUND));
      com.personajes.compat.CosmeticBridge.load(player, tag.getCompound("Cosmetic"));

      player.setExperienceLevels(0);
      player.setExperiencePoints(0);
      player.experienceLevel = tag.getInt("XpLevel");
      player.experienceProgress = tag.getFloat("XpProgress");
      player.totalExperience = tag.getInt("XpTotal");

      player.removeAllEffects();
      for (Tag raw : tag.getList("Effects", Tag.TAG_COMPOUND)) {
         MobEffectInstance effect = MobEffectInstance.load((CompoundTag)raw);
         if (effect != null) {
            player.addEffect(effect);
         }
      }

      if (tag.contains("Food")) {
         player.getFoodData().readAdditionalSaveData(tag.getCompound("Food"));
      }

      player.setAirSupply(tag.contains("Air") ? tag.getShort("Air") : player.getMaxAirSupply());
      player.setRemainingFireTicks(tag.getShort("Fire"));
      // La vida va después de los atributos de la clase, que es quien fija el máximo. Y nunca por
      // debajo de medio corazón: un cuerpo guardado en el momento de morir trae la vida a cero, y
      // devolvérsela tal cual al reaparecer es matarlo otra vez en el acto.
      float health = tag.contains("Health") ? tag.getFloat("Health") : player.getMaxHealth();
      if (!(health > 0.0F)) {
         health = player.getMaxHealth();
      }

      player.setHealth(Math.min(health, player.getMaxHealth()));

      if (tag.contains("RespawnX")) {
         ResourceKey<Level> dimension = dimensionOf(tag.getString("RespawnDimension"));
         player.setRespawnPosition(
            dimension,
            new BlockPos(tag.getInt("RespawnX"), tag.getInt("RespawnY"), tag.getInt("RespawnZ")),
            tag.getFloat("RespawnAngle"),
            tag.getBoolean("RespawnForced"),
            false
         );
      } else {
         // Si no, se quedaba el punto del personaje anterior: al morir reaparecías en su cama.
         forgetRespawn(player);
      }

      if (teleport) {
         teleportToStored(player, tag);
      }

      player.containerMenu.broadcastChanges();
      player.inventoryMenu.broadcastChanges();
   }

   /**
    * Deja un cuerpo capturado en el momento de morir en condiciones de volver a la vida.
    *
    * <p>Lo que se guarda al morir trae la vida a cero, el hambre por los suelos y —lo peor— los
    * efectos que lo mataron: veneno, marchitamiento, lo que fuera. Devolver eso al reaparecer es
    * matarlo otra vez, y a la segunda muerte el personaje se borra. Los objetos y la experiencia se
    * conservan, que es de lo que iba la primera vida.
    */
   public static void reviveReady(CompoundTag tag) {
      tag.remove("Health");
      tag.remove("Effects");
      tag.remove("Fire");
      tag.remove("Air");
      CompoundTag food = new CompoundTag();
      food.putInt("foodLevel", 20);
      food.putFloat("foodSaturationLevel", 5.0F);
      food.putFloat("foodExhaustionLevel", 0.0F);
      food.putInt("foodTickTimer", 0);
      tag.put("Food", food);
   }

   /** Lleva al jugador a donde estaba ese personaje, si es que se guardó. */
   public static boolean teleportToStored(ServerPlayer player, CompoundTag tag) {
      if (!tag.contains("X")) {
         return false;
      }

      ServerLevel level = player.server.getLevel(dimensionOf(tag.getString("Dimension")));
      if (level == null) {
         return false;
      }

      player.teleportTo(level, tag.getDouble("X"), tag.getDouble("Y"), tag.getDouble("Z"), tag.getFloat("Yaw"), tag.getFloat("Pitch"));
      player.resetFallDistance();
      return true;
   }

   /**
    * Lo que llevaba encima, para tirarlo al suelo cuando el personaje muere del todo.
    *
    * <p>Se leen las pilas una a una y no montando un {@code Inventory}: ese necesita un jugador para
    * llegar a los registros, y aquí el jugador ya no tiene ese inventario.
    */
   public static List<net.minecraft.world.item.ItemStack> items(CompoundTag tag, HolderLookup.Provider registries) {
      List<net.minecraft.world.item.ItemStack> items = new ArrayList<>();
      for (Tag raw : tag.getList("Inventory", Tag.TAG_COMPOUND)) {
         net.minecraft.world.item.ItemStack.parse(registries, raw)
            .filter(stack -> !stack.isEmpty())
            .ifPresent(items::add);
      }

      return items;
   }

   private static ResourceKey<Level> dimensionOf(String id) {
      ResourceLocation location = ResourceLocation.tryParse(id);
      return location == null ? Level.OVERWORLD : ResourceKey.create(Registries.DIMENSION, location);
   }
}
