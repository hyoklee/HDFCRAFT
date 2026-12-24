HDFCRAFT
========

Project that creates MINECRAFT maps from NASA Earth Science Data

Overview
========

HDFCRAFT is a world generator plugin for the
[Glowstone](https://github.com/GlowstoneMC/Glowstone) Minecraft server that
converts NASA HDF and netCDF data into MINECRAFT maps on the fly. It needs no
fork of Glowstone.

Files are read with [netCDF-Java](https://www.unidata.ucar.edu/software/netcdf-java/)
5.11.1 (`netcdfAll-5.11.1.jar`), which is bundled in the plugin.

Installation
============

Build with Gradle; it needs Java 17 or later to build:

    ./gradlew build

1. Download Glowstone 2021.8.0 and start it once with Java 8 or later, so
   that it creates its `config` and `plugins` directories. Then stop it.
2. Copy `build/libs/hdfcraft-0.0.1.jar` into the `plugins` directory of the
   server.
3. Copy the data file into the directory that the server is started from.
4. Start and stop the server once more, so that the plugin creates
   `plugins/HDFCRAFT/config.yml`, and set the file in it:

        file: ATM_SURFACE_TEMP_HUM_WIND_PRES_day_mean_2017-12-31_ECCO_V4r4_latlon_0p50deg.nc
        product: ""
        variable: ""

   `product` is guessed from the file name when it is empty. `variable`
   selects the variable of an ECCO file; it is `EXFatemp` when empty.
5. Select the generator in `config/glowstone.yml`:

        worlds:
          world:
            generator: HDFCRAFT

6. Delete the `worlds` directory, if there is one, and start the server. The
   log shows the world that was built:

        World world: ECCO 720 x 360 from ATM_SURFACE_TEMP_HUM_WIND_PRES_day_mean_2017-12-31_ECCO_V4r4_latlon_0p50deg.nc

7. Connect with a Minecraft 1.12.2 client.

The plugin is built for the latest Glowstone release, 2021.8.0 (Minecraft
1.12.2). The `dev` branch of Glowstone (Minecraft 1.19) cannot load any
plugin yet, because its `GlowUnsafeValues.processClass()` is still a stub.

Examples
========

The map is centered on the origin of the Minecraft world, with north at the
top.

| Product   | Example file                                                                     | Variable                                                 | Map        |
|-----------|----------------------------------------------------------------------------------|----------------------------------------------------------|------------|
| `ecco`    | `ATM_SURFACE_TEMP_HUM_WIND_PRES_day_mean_2017-12-31_ECCO_V4r4_latlon_0p50deg.nc` | `EXFatemp`, or the `variable` set in `config.yml`        | 720 x 360  |
| `omi_l2g` | `OMI-Aura_L2G-OMDOAO3G_2014m1229_v003-2014m1230t062208.he5`                      | `/HDFEOS/GRIDS/ColumnAmountO3/Data Fields/TerrainHeight` | 1440 x 720 |
| `nise`    | `NISE_SSMISF17_20110424.hdf`                                                     | `/{Northern,Southern} Hemisphere/Data Fields/Extent`     | 1474 x 721 |

ECCO fields have data over the ocean only. The ocean becomes terrain that
rises with the value, in five bands from the lowest to the highest values:
snow, ice, grass, dirt and sand. The land is a rock plateau.

Testing
=======

The steps below run a test server on one machine and look at the world
without a Minecraft account.

Test server
-----------

1. Install the plugin as described in Installation.
2. In `config/glowstone.yml`, set `online-mode: false` so that clients can
   join without an account, and set `ip: 127.0.0.1` so that only this machine
   can connect. Pick a free `port`; the examples use `25599`.
3. Start the server and wait for `Ready for connections.`:

        java -Xmx1G -jar glowstone.jar

Do not open a server in offline mode to the internet: anyone can join it
under any name.

Capturing images with prismarine-viewer
---------------------------------------

[prismarine-viewer](https://github.com/PrismarineJS/prismarine-viewer) shows
the world that a [mineflayer](https://github.com/PrismarineJS/mineflayer) bot
sees in a web browser. It needs [Node.js](https://nodejs.org) 18 or later.

1. Install the packages in an empty directory. `canvas` is needed by the
   viewer but is not installed with it:

        npm init -y
        npm install mineflayer prismarine-viewer canvas

2. Save this as `view.js`:

        const mineflayer = require('mineflayer')
        const { mineflayer: viewer } = require('prismarine-viewer')

        const bot = mineflayer.createBot({
          host: '127.0.0.1',
          port: 25599,
          username: 'hdfview',
          auth: 'offline',
          version: '1.12.2',
          // Glowstone's keep-alives do not satisfy the default check, which
          // disconnects the bot after about 30 seconds.
          checkTimeoutInterval: 24 * 60 * 60 * 1000
        })
        bot.once('spawn', async () => {
          await bot.waitForChunksToLoad()
          viewer(bot, { port: 3007, firstPerson: false, viewDistance: 10 })
          console.log('Open http://localhost:3007')
        })

3. Run `node view.js` and open http://localhost:3007 in a browser. Drag with
   the mouse to turn the camera, and capture the image with the screen
   capture of the browser or of the operating system.

The viewer shows the chunks around the bot only. To look at another part of
the map, move the bot before the viewer starts: list it in `config/ops.json`
of the server, and send `bot.chat('/teleport hdfview 100 60 50')` followed by
a pause of a few seconds before `bot.waitForChunksToLoad()`. Glowstone does
not support `/tp` with coordinates.

Capturing images with Minosoft
------------------------------

[Minosoft](https://github.com/Bixilon/Minosoft) is an open source Minecraft
client that supports Minecraft 1.7 to 1.20.4, so it can join the 1.12.2 test
server. It needs Java 11 or later and a graphics card with OpenGL 3.3.

1. Download a build from the
   [GitHub Actions of Minosoft](https://github.com/Bixilon/Minosoft/actions/workflows/build.yml?query=branch%3Amaster+event%3Apush+is%3Asuccess),
   or build and run it from source:

        git clone --depth=1 https://gitlab.bixilon.de/bixilon/minosoft.git
        cd minosoft
        ./gradlew run

2. In its main window, add an offline account and add the server
   `127.0.0.1:25599`.
3. Connect to the server, walk or fly to the view that you want, and capture
   the image with the screenshot function of Minosoft or with the screen
   capture of the operating system.

Documentation
=============

For documentation, see http://hyoklee.github.io/HDFCRAFT
