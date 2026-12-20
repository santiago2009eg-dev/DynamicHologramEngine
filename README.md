# DynamicHologramEngine

**Creado por DynamicMC.** Motor de hologramas de texto e items animados para servidores Practice. Sin dependencias (no usa Citizens, DecentHolograms ni HolographicDisplays).

- **Requiere:** Paper (o fork) 1.20.4+ y Java 17+ (usa `TextDisplay`, `ItemDisplay` y Adventure).
- **Texto fijo:** billboard `FIXED`, nunca gira hacia el jugador.
- **Items:** cualquier item del juego, con movimientos animados combinables.

## Compilar el .jar con GitHub

1. Sube el contenido de esta carpeta a la raiz de un repositorio de GitHub (incluida `.github`).
2. **Actions → Build DynamicHologramEngine** (corre solo al hacer push, o con *Run workflow*).
3. Descarga el artefacto **DynamicHologramEngine** (`DynamicHologramEngine-1.0.0.jar`) y copialo a `plugins/`.

Local: `mvn clean package`.

## Comandos (`/dhe`, alias `/dynamichologram`, `/hologramengine`, `/dynamichologramengine`)

| Comando | Descripcion |
|---|---|
| `/dhe create <id> [texto]` | Crea un holograma en tu posicion |
| `/dhe delete <id>` | Elimina |
| `/dhe list [pagina]` | Lista |
| `/dhe setline <id> <linea> <texto>` | Edita una linea (convierte un item en texto) |
| `/dhe addline <id> <texto>` | Anade una linea de texto |
| `/dhe removeline <id> <linea>` | Quita una linea |
| `/dhe moveline <id> <de> <a>` | Cambia el orden |
| `/dhe additem <id> <material\|hand>` | Anade un item (cualquiera, o el de tu mano con sus encantamientos/NBT) |
| `/dhe setitem <id> <linea> <material\|hand>` | Cambia el item de una linea |
| `/dhe anim <id> <linea> <anim+anim\|none> [velocidad] [amplitud]` | Movimientos del item |
| `/dhe itemscale <id> <linea> <valor>` | Tamano del item |
| `/dhe itemmode <id> <linea> <modo>` | Modo de render (fixed, ground, gui, head...) |
| `/dhe move <id>` | Mueve el holograma a tu posicion |
| `/dhe scale <id> <small\|medium\|large\|huge\|numero>` | Tamano del holograma (inmediato) |
| `/dhe font <id> <default\|uniform\|alt\|illageralt\|namespace:clave>` | Fuente |
| `/dhe color <id> <all\|linea> <color...\|reset>` | Color / degradado |
| `/dhe distance <id> <32\|64\|128\|256\|512\|numero>` | Distancia de visualizacion |
| `/dhe spacing`, `/dhe align`, `/dhe rotate` | Espaciado, alineacion, orientacion fija |
| `/dhe tp <id>`, `/dhe info <id>`, `/dhe gui`, `/dhe reload`, `/dhe about` | Utilidades |

## Items y movimientos

Se puede usar **cualquier item** del juego por nombre (`diamond_sword`, `spawner`, `player_head`, `netherite_block`...) o con `hand` para copiar el de tu mano tal cual (encantamientos, nombre, modelo personalizado, cabezas con skin, pociones...).

Animaciones (se combinan con `+`, ej. `/dhe anim lobby 2 spin+bob`):

`spin` (gira en Y), `spinx`, `spinz`, `tumble` (voltereta), `bob` (sube y baja), `float` (bob + giro lento), `orbit` (circulo horizontal), `orbitv` (circulo vertical), `pulse` (late), `swing` (balanceo), `bounce` (rebote), `wobble` (tambaleo), `wave` (ola lateral), `figure8` (ocho), `shake` (vibracion).

`velocidad` (por defecto 1) y `amplitud` (por defecto 1) escalan el movimiento. Por defecto un item nuevo gira (`animation.default-animation` en config.yml, `none` para que no se mueva).

Las animaciones usan interpolacion del cliente: el servidor solo actualiza cada `animation.interval-ticks` (2 por defecto) y solo para hologramas con algun jugador dentro de su distancia.

## Formato de texto

- Colores `&0`-`&f`; formatos `&l &o &n &m &k &r`.
- Hex: `&#FF0000C&#FF5500r&#FFAA00a&#FFFF00f&#AAFF00t`
- Degradado: `<gradient:#FF0000:#0000FF>Texto</gradient>`.

## Permisos

| Permiso | Por defecto | Descripcion |
|---|---|---|
| `dynamichologramengine.admin` | op | Acceso completo (incluye `use`) |
| `dynamichologramengine.use` | nadie | `help`, `list`, `info`, `tp`, `about` |

## Distancia de visualizacion

El plugin fija el `viewRange` (distancia / 64). El servidor solo envia la entidad dentro de su rango de seguimiento: sube `entity-tracking-range.display` en `spigot.yml` (por defecto 128) para 256/512. El cliente tambien multiplica por su ajuste "Distancia de entidades".

## Datos

`plugins/DynamicHologramEngine/holograms.yml`, guardado automatico en segundo plano y al apagar. Las entidades no son persistentes: no se duplican tras un crash.

---
DynamicHologramEngine - Creado por DynamicMC
