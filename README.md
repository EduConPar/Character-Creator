# Character Creator

Cada carpeta es un proyecto de Gradle independiente para un loader y una versión de Minecraft.

| Carpeta | Versión del mod |
|---|---|
| `neoforge-1.21.1/` | 0.2.4 |

Compilar una versión:

    cd <carpeta>
    ./gradlew build

El jar queda en `<carpeta>/build/libs/`. Los jars publicados están en las Releases.
Los jars de `libs/` (dependencias de otros autores, solo para compilar) no están en git.
