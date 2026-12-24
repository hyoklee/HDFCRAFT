HDFCRAFT
========

Project that creates MINECRAFT maps from NASA Earth Science Data

Overview
========

HDFCRAFT is a world generator plugin for the
[Glowstone](https://github.com/GlowstoneMC/Glowstone) Minecraft server that
converts NASA HDF-EOS data into MINECRAFT maps on the fly. It needs no fork
of Glowstone.

HDF files are read with [netCDF-Java](https://www.unidata.ucar.edu/software/netcdf-java/)
5.11.1 (`netcdfAll-5.11.1.jar`), which is bundled in the plugin.

Installation
============

Build with Gradle; it needs Java 17 or later to build:

    ./gradlew build

1. Copy `build/libs/hdfcraft-0.0.1.jar` into the `plugins` directory of the
   Glowstone server.
2. Start the server once and set the HDF file in
   `plugins/HDFCRAFT/config.yml`.
3. Select the generator in `config/glowstone.yml`:

        worlds:
          world:
            generator: HDFCRAFT

4. Delete the `worlds` directory, if there is one, and restart the server.

The plugin is built for the latest Glowstone release, 2021.8.0 (Minecraft
1.12.2). The `dev` branch of Glowstone (Minecraft 1.19) cannot load any
plugin yet, because its `GlowUnsafeValues.processClass()` is still a stub.

Examples
========

The product is guessed from the file name when it is not set in
`config.yml`. The map is centered on the origin of the Minecraft world.

| Product    | Example file                                                | Variable                                                 | Map        |
|------------|-------------------------------------------------------------|----------------------------------------------------------|------------|
| `aquarius` | `Q20141722014263.L3m_SNSU_SCID_V3.0_SSS_1deg.h5`            | `l3m_data`                                               | 360 x 180  |
| `omi_l2g`  | `OMI-Aura_L2G-OMDOAO3G_2014m1229_v003-2014m1230t062208.he5` | `/HDFEOS/GRIDS/ColumnAmountO3/Data Fields/TerrainHeight` | 1440 x 720 |
| `nise`     | `NISE_SSMISF17_20110424.hdf`                                | `/{Northern,Southern} Hemisphere/Data Fields/Extent`     | 1474 x 721 |
| `ecco`     | `ATM_SURFACE_TEMP_HUM_WIND_PRES_day_mean_2017-12-31_ECCO_V4r4_latlon_0p50deg.nc` | `EXFatemp`, or the `variable` set in `config.yml` | 720 x 360 |

Documentation
=============

For documentation, see http://hyoklee.github.io/HDFCRAFT
