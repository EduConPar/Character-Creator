# Dependencias para compilar

`warmod-0.3.4.jar` no está en git: sale de compilar warMod al lado.

```bash
(cd ../warmod && ./gradlew build)
cp ../warmod/build/libs/warmod-neoforge-1.21.1-0.3.4.jar libs/warmod-0.3.4.jar
```

Solo hace falta para compilar contra `com.warmod.api.CharacterApi`. En el juego lo pone el propio
warMod, que es dependencia obligatoria de este mod.
