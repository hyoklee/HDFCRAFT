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

Documentation
=============

For documentation, see http://hyoklee.github.io/HDFCRAFT
