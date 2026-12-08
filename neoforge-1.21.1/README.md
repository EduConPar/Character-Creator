# Personajes

Slots de personaje para el servidor: cada jugador lleva varios personajes, cada uno con su clase, su
inventario, su punto de reaparición y sus vidas.

NeoForge · Minecraft 1.21.1 · Java 21 · Requiere **warMod**

## Cómo funciona

- **La primera vez que alguien entra con el mod puesto, lo que ya tenía se conserva.** Su personaje
  de siempre —inventario, experiencia, cama, clase de warMod si la tenía— pasa a ser el del primer
  hueco, tal cual. Si nunca eligió clase, se le pide, y elegirla tampoco le quita nada.
- Después, al conectarse se entra directamente al **último personaje jugado**.
- En la pantalla de selección se está en **espectador**: nadie puede matarte mientras eliges, que es
  el estado que peor se arregla solo si algo sale mal.
- **Crear** un personaje es elegir clase. En ese momento el hueco queda **sellado**: a partir de ahí
  solo se puede jugar con él o borrarlo. Un personaje nuevo empieza siempre en el centro del mundo
  (0, 0), sobre el suelo, y no donde se hubiera quedado la cámara de espectador.
- **Borrar** un personaje pierde sus objetos y su progreso en los árboles de warMod. Es el precio de
  liberar el hueco.
- **Cambiar** de personaje guarda primero lo que llevas encima en el que estabas usando, y solo
  entonces carga el otro. Cada uno vuelve donde lo dejaste.
- Dos personajes gratis. Los demás salen de un permiso entero.

## Vidas

La primera muerte **no cuesta objetos**: se guarda todo y el personaje queda a una vida. El cliente
le pinta los corazones de hardcore aunque el mundo no lo sea.

Estando así, **ganar un punto de habilidad devuelve el corazón** y el punto no se gasta: sigue
disponible para el árbol.

La segunda muerte borra el personaje. Sus cosas se quedan tiradas donde cayó y el jugador vuelve a la
pantalla de selección.

Cualquier muerte **borra la cama o el ancla** del personaje: reaparece en el spawn del mundo.

## Protección de personaje nuevo

Un personaje recién creado tiene **24 horas jugadas** (`newCharacterProtectionHours`) en las que ni
recibe daño de otros jugadores ni puede hacérselo. Solo corren mientras se juega con ese personaje.
Mientras dura, bounty no deja ponerle una orden de captura. `/personaje proteccion` dice cuánto le
queda y `/personaje proteccion quitar confirmar` renuncia a ella para siempre. Los personajes que ya
existían antes de esto no la tienen.

## Slots por permiso

El número sale del permiso entero `personajes.slots`, que LuckPerms sirve como meta:

```
/lp user Capi meta set personajes.slots 4
```

Sin gestor de permisos, todo el mundo se queda con los gratuitos de la config. Aparte, un
administrador puede regalar huecos sueltos con `/personajes slots <jugador> <cantidad>`, que se
suman a los del permiso y se guardan con el jugador.

## Comandos

| Comando | Qué hace |
|---|---|
| `/personaje` | Abre la pantalla de selección (te deja en espectador) |
| `/personaje lista` | Enumera tus personajes |
| `/personaje usar <hueco>` | Juega con ese personaje |
| `/personaje crear <hueco> <clase>` | Crea uno nuevo y lo sella con esa clase |
| `/personaje borrar <hueco> confirmar` | Lo borra con todo lo que tenía |
| `/personaje proteccion` | Cuánta protección de personaje nuevo le queda |
| `/personaje proteccion quitar confirmar` | Renuncia a ella para siempre |
| `/personajes slots <jugador> [n]` | Consulta o regala huecos (permiso 2) |

## Reparto con warMod

Las clases y los árboles de habilidades **siguen siendo de warMod**: están soldados a sus atributos,
a Epic Fight, a la barra de maná y a media docena de mixins. Este mod no los mueve; le pide a warMod
que le dé el estado de un personaje y se lo guarda en el hueco, a través de
`com.warmod.api.CharacterApi`. Todo eso pasa por una sola clase, `compat/WarModBridge`.

Para que warMod deje de sacar él su menú de clase, en `config/warmod.json`:

```json
"enableClassSelection": false
```

## La pantalla

Es un cofre virtual de tres filas, como el menú de clases de warMod: funciona con clientes vanilla y
todo lo que decide se comprueba en el servidor. Tiene tres caras dentro del mismo contenedor, así
que al jugador no le parpadea la ventana al pasar de una a otra.

- **Los huecos.** Cada personaje sale con el icono de su clase, su vida, cuándo se jugó por última
  vez y un aviso rojo si le queda una sola vida. Clic izquierdo para jugar, derecho para borrar.
  Los huecos vacíos invitan a crear; los que aún no tienes salen como barrotes, para que se vea que
  existen y cómo se consiguen.
- **Elegir clase**, al crear. Avisa de que la clase no se cambia y de que para otra hay que crear
  otro personaje.
- **Confirmar el borrado**, en dos pasos y diciendo lo que se pierde.

### La pantalla propia

Quien lleve el mod en el cliente no ve el cofre de los huecos sino una pantalla pintada por el mod
(`client/SelectionScreen`): el tablón de madera con cuatro huecos por página —bloqueado, por crear o
el busto del personaje con lo que llevaba puesto, su clase y su nivel— y las flechas para pasar de
página. Es la que antes se montaba con FancyMenu, sin FancyMenu ni ningún diseño que repartir.

Va encima del mismo cofre, que sigue abierto en el servidor, y sus botones mandan `/personaje usar N`
y `/personaje nuevo N`: lo que decide se sigue comprobando allí. Al crear se pasa a la pantalla de
clase de warMod, como siempre. Borrar no está en esta pantalla: se hace con
`/personaje borrar N confirmar`.

Se apaga con `"nativeSelectionScreen": false` en `config/personajes.json`; entonces vuelve el cofre
(o la pantalla de FancyMenu que warMod tenga puesta para `personajes:slots`). Un cliente con una
versión anterior del mod, que no la trae, se queda igualmente con el cofre.

Quien cierre la pantalla con Escape mientras elige la recupera al segundo: si no, se quedaría de
espectador sin forma evidente de volver.

Hay un detalle que obliga a un mixin: Minecraft **descarta todos los clics sobre contenedores si el
jugador es espectador**, sin llegar siquiera a avisar al menú. Como aquí se elige precisamente en
espectador, la pantalla se veía pero no respondía. `mixin/ContainerClickMixin` toca esa única
pregunta, y solo cuando el menú abierto es el de personajes: cualquier otro contenedor sigue siendo
intocable para un espectador. El cliente no se entera de nada, así que los vanilla siguen valiendo.

## Estado

Compila, los tres tests del guardado pasan y el servidor arranca con warMod al lado sin excepciones,
con los comandos registrados.

**Sin probar con un cliente de verdad**, que es donde se juega casi todo: crear y cambiar de
personaje, las muertes, los corazones de hardcore y el espectador. Eso hay que mirarlo en el juego.

## Lo que viaja con cada personaje

Inventario, ender chest, experiencia, vida, hambre, efectos, posición y punto de reaparición, más la
clase y el árbol de warMod. Y además, porque no viven en el inventario y cada mod los guarda por su
cuenta:

- **Curios** — anillos, amuletos y reliquias, por su API (`saveInventory` / `loadInventory`).
- **Cosmetic Armor** — las piezas, lo oculto y las marcas de piel, con su `serializeNBT`.

Los dos son opcionales: si no están instalados, este mod ni los menciona.

Los logros y las estadísticas **no** viajan: son de la cuenta, no del personaje.

Los comandos siguen estando y hacen lo mismo que la pantalla: son los que permiten probar el mod sin
cliente.
