package com.personajes.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Los pocos números que tiene sentido tocar sin recompilar. */
public final class PersonajesConfig {
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

   /** Personajes que tiene cualquiera sin pagar nada. */
   public int freeSlots = 2;
   /** Tope duro, por mucho permiso que tenga. Evita que un error de permisos abra mil personajes. */
   public int maxSlots = 10;
   /** Dar el equipo inicial de la clase al crear un personaje. */
   public boolean giveClassKit = true;
   /** Si al segundo fallecimiento los objetos se tiran al suelo. En false, se pierden. */
   public boolean dropOnFinalDeath = true;
   /** Horas de juego (no de reloj) que un personaje recién creado no puede herir ni ser herido por jugadores. */
   public double newCharacterProtectionHours = 24.0;
   /**
    * La pantalla de selección que pinta el mod, para los clientes que la traen. En false se les deja el
    * cofre (o la pantalla de FancyMenu que warMod tenga puesta para {@code personajes:slots}).
    */
   public boolean nativeSelectionScreen = true;

   public static PersonajesConfig load(Path path) {
      if (Files.exists(path)) {
         try {
            PersonajesConfig config = GSON.fromJson(Files.readString(path, StandardCharsets.UTF_8), PersonajesConfig.class);
            if (config != null) {
               return config;
            }
         } catch (IOException | RuntimeException e) {
            com.personajes.Personajes.LOGGER.error("No se pudo leer {}, se usan los valores por defecto", path, e);
         }
      }

      PersonajesConfig config = new PersonajesConfig();
      config.save(path);
      return config;
   }

   public void save(Path path) {
      try {
         Files.createDirectories(path.getParent());
         Files.writeString(path, GSON.toJson(this), StandardCharsets.UTF_8);
      } catch (IOException e) {
         com.personajes.Personajes.LOGGER.error("No se pudo escribir {}", path, e);
      }
   }
}
