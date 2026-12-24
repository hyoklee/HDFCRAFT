package hdfcraft;



import java.awt.Point;
import java.io.IOException;
import java.util.Locale;

import ucar.ma2.Array;
import ucar.ma2.Index;
import ucar.ma2.InvalidRangeException;
import ucar.nc2.NetcdfFile;
import ucar.nc2.NetcdfFiles;
import ucar.nc2.Variable;

/**
 * A grid of NASA Earth data translated into Minecraft terrain: one height, one
 * surface type and a shared water level for every (x, y) block column. It does
 * not depend on any Minecraft library.
 *
 * <p>The products and their block mappings follow the examples of the
 * HDFCRAFT Glowstone server (https://github.com/hyoklee/Glowstone).
 */
public class HdfMap {

    /** The supported data products. */
    public enum Product {
        /** Aquarius L3 sea surface salinity, 360 x 180 (HDF5). */
        AQUARIUS,
        /** OMI L2G terrain height, 1440 x 720 (HDF-EOS5). */
        OMI_L2G,
        /** NISE snow and sea ice extent, two 721 x 721 hemispheres (HDF-EOS2). */
        NISE,
        /** ECCO V4r4 0.5 degree latitude-longitude grid, 720 x 360 (netCDF-4). */
        ECCO;

        /** Guess the product from the conventional NASA file name. */
        public static Product fromFilename(String filename) {
            // Accept both kinds of path separator on every platform.
            String name = filename.substring(Math.max(filename.lastIndexOf('/'), filename.lastIndexOf('\\')) + 1)
                    .toUpperCase(Locale.ROOT);
            if (name.contains("ECCO")) {
                return ECCO;
            } else if (name.startsWith("OMI")) {
                return OMI_L2G;
            } else if (name.startsWith("NISE")) {
                return NISE;
            }
            return AQUARIUS;
        }
    }

    // Variable names. Use toolsUI to open an HDF file and determine which
    // variable you want to use.
    static final String VAR_AQUARIUS = "l3m_data";
    static final String VAR_OMI_L2G = "/HDFEOS/GRIDS/ColumnAmountO3/Data Fields/TerrainHeight";
    static final String VAR_ECCO = "EXFatemp";
    static final String VAR_NISE_NORTH = "/Northern Hemisphere/Data Fields/Extent";
    static final String VAR_NISE_SOUTH = "/Southern Hemisphere/Data Fields/Extent";

    // The OMI L2G and NISE maps are flat: sea at SEA_FLOOR covered by water up
    // to SEA_LEVEL, land flush with the water surface.
    public static final int SEA_FLOOR = 1;
    public static final int SEA_LEVEL = 4;

    // The ECCO map shows the ocean as terrain between ECCO_BASE and
    // ECCO_BASE + ECCO_RANGE, and the land as a plateau above it.
    public static final int ECCO_BASE = 4;
    public static final int ECCO_RANGE = 32;
    public static final int ECCO_LAND = 40;

    /** Values above this are netCDF fill values, i.e. no data. */
    static final float MAX_VALID = 1.0e30f;

    /** Blocks between the two NISE hemispheres, which are laid out side by side. */
    public static final int NISE_GAP = 32;

    // NISE Extent values (unsigned bytes).
    static final int NISE_SNOW_FREE_LAND = 0;
    static final int NISE_MAX_SEA_ICE = 100; // 1 - 100: sea ice concentration in %
    static final int NISE_PERMANENT_ICE = 101;
    static final int NISE_DRY_SNOW = 103;
    static final int NISE_WET_SNOW = 104;
    static final int NISE_COAST = 252;
    static final int NISE_OCEAN = 255;

    /** What the top of a block column is made of. */
    public enum Surface {
        GRASS, DIRT, ROCK, SAND, SNOW,
        /** Permanent ice. */
        ICE,
        /** Sea ice, shown as glass. */
        SEA_ICE,
        /** Mixed land and water pixels on coastlines, shown as glowstone. */
        COAST,
        /** No data. */
        BEDROCK
    }

    public final int width;
    public final int height;
    public final int waterLevel;
    /** Spawn point in world coordinates; the centre of the map is (0, 0). */
    public final Point spawnPoint;
    /** Terrain height indexed as [x][y]. */
    public final float[][] level;
    /** What the top of the column is made of, indexed as [x][y]. */
    public final Surface[][] surface;

    HdfMap(int width, int height, int waterLevel, Point spawnPoint) {
        this.width = width;
        this.height = height;
        this.waterLevel = waterLevel;
        this.spawnPoint = spawnPoint;
        level = new float[width][height];
        surface = new Surface[width][height];
    }

    /** Read the file as the given product. */
    public static HdfMap read(String filename, Product product) throws IOException {
        return read(filename, product, null);
    }

    /**
     * Read the file as the given product.
     *
     * @param variable the variable to read instead of the product's default
     *     one; null or empty for the default. Only ECCO files use it.
     */
    public static HdfMap read(String filename, Product product, String variable) throws IOException {
        // netCDF-Java finds its compression filters through the context class
        // loader, which inside a server is not the one that loaded this plugin.
        Thread thread = Thread.currentThread();
        ClassLoader contextLoader = thread.getContextClassLoader();
        thread.setContextClassLoader(HdfMap.class.getClassLoader());
        try (NetcdfFile nc = NetcdfFiles.open(filename)) {
            switch (product) {
                case ECCO:
                    return fromEcco(readGrid(nc, (variable == null || variable.isEmpty()) ? VAR_ECCO : variable));
                case OMI_L2G:
                    return fromOmiL2G(readGrid(nc, VAR_OMI_L2G));
                case NISE:
                    return fromNise(readGrid(nc, VAR_NISE_NORTH), readGrid(nc, VAR_NISE_SOUTH));
                default:
                    return fromAquarius(readGrid(nc, VAR_AQUARIUS));
            }
        } finally {
            thread.setContextClassLoader(contextLoader);
        }
    }

    /**
     * Sea surface salinity varies from 30.0 to 40.0; stretch that range over
     * half of the world height so that saltier water stands out as hills.
     *
     * @param sss salinity indexed as [row][column], north at row 0.
     */
    public static HdfMap fromAquarius(float[][] sss) {
        HdfMap map = new HdfMap(sss[0].length, sss.length, 30, new Point(-85, 54));
        for (int x = 0; x < map.width; x++) {
            for (int y = 0; y < map.height; y++) {
                float val = sss[y][x];
                map.level[x][y] = (val > 30.0f) ? (float) ((val - 30.0) / 10.0 * 128.0) : 30.0f;
                map.surface[x][y] = Surface.GRASS;
            }
        }
        return map;
    }

    /**
     * Colour the land by elevation band and raise everything above 3000 m,
     * which elevates Greenland, Antarctica and Tibet.
     *
     * @param terrainHeight elevation in metres indexed as [row][column],
     *     south at row 0.
     */
    public static HdfMap fromOmiL2G(float[][] terrainHeight) {
        HdfMap map = new HdfMap(terrainHeight[0].length, terrainHeight.length, SEA_LEVEL, new Point(397, -80));
        for (int x = 0; x < map.width; x++) {
            for (int y = 0; y < map.height; y++) {
                // Flip so that north is up.
                float metres = terrainHeight[map.height - 1 - y][x];
                if (metres >= 3000) {
                    map.set(x, y, SEA_LEVEL + 2, Surface.SNOW);
                } else if (metres >= 2000) {
                    map.set(x, y, SEA_LEVEL, Surface.ROCK);
                } else if (metres >= 1000) {
                    map.set(x, y, SEA_LEVEL, Surface.DIRT);
                } else if (metres > 0) {
                    map.set(x, y, SEA_LEVEL, Surface.GRASS);
                } else {
                    map.set(x, y, SEA_FLOOR, Surface.SAND);
                }
            }
        }
        return map;
    }

    /**
     * ECCO fields are only defined over the ocean. Stretch the values over
     * ECCO_RANGE blocks and band them in five steps from snow (lowest) to
     * sand (highest); the land, which has no data, is a rock plateau.
     *
     * @param field values indexed as [row][column], south at row 0.
     */
    public static HdfMap fromEcco(float[][] field) {
        float min = Float.MAX_VALUE;
        float max = -Float.MAX_VALUE;
        for (float[] row : field) {
            for (float val : row) {
                if (isValid(val)) {
                    min = Math.min(min, val);
                    max = Math.max(max, val);
                }
            }
        }
        float range = (max > min) ? max - min : 1.0f;
        Surface[] bands = {Surface.SNOW, Surface.ICE, Surface.GRASS, Surface.DIRT, Surface.SAND};
        HdfMap map = new HdfMap(field[0].length, field.length, 0, new Point(0, 0));
        for (int x = 0; x < map.width; x++) {
            for (int y = 0; y < map.height; y++) {
                // Flip so that north is up.
                float val = field[map.height - 1 - y][x];
                if (isValid(val)) {
                    float fraction = (val - min) / range;
                    int band = Math.min((int) (fraction * bands.length), bands.length - 1);
                    map.set(x, y, ECCO_BASE + Math.round(fraction * ECCO_RANGE), bands[band]);
                } else {
                    map.set(x, y, ECCO_LAND, Surface.ROCK);
                }
            }
        }
        return map;
    }

    private static boolean isValid(float val) {
        return !Float.isNaN(val) && Math.abs(val) < MAX_VALID;
    }

    /**
     * Lay out the northern hemisphere on the left and the southern one on the
     * right.
     *
     * @param north northern Extent indexed as [row][column].
     * @param south southern Extent indexed as [row][column].
     */
    public static HdfMap fromNise(float[][] north, float[][] south) {
        int size = north.length;
        HdfMap map = new HdfMap(size * 2 + NISE_GAP, size, SEA_LEVEL, new Point(-(size + NISE_GAP) / 2, 0));
        for (int x = 0; x < map.width; x++) {
            for (int y = 0; y < map.height; y++) {
                map.set(x, y, SEA_LEVEL, Surface.BEDROCK);
            }
        }
        map.setNise(north, 0);
        map.setNise(south, size + NISE_GAP);
        return map;
    }

    private void setNise(float[][] extent, int offsetX) {
        for (int row = 0; row < extent.length; row++) {
            for (int col = 0; col < extent[row].length; col++) {
                int x = offsetX + col;
                // The values are unsigned bytes, whichever way they were read.
                int value = ((int) extent[row][col]) & 0xFF;
                if (value == NISE_SNOW_FREE_LAND) {
                    set(x, row, SEA_LEVEL, Surface.GRASS);
                } else if (value <= NISE_MAX_SEA_ICE) {
                    set(x, row, SEA_LEVEL, Surface.SEA_ICE);
                } else if (value == NISE_PERMANENT_ICE) {
                    set(x, row, SEA_LEVEL + 1, Surface.ICE);
                } else if (value == NISE_DRY_SNOW || value == NISE_WET_SNOW) {
                    set(x, row, SEA_LEVEL, Surface.SNOW);
                } else if (value == NISE_COAST) {
                    set(x, row, SEA_LEVEL, Surface.COAST);
                } else if (value == NISE_OCEAN) {
                    set(x, row, SEA_FLOOR, Surface.SAND);
                }
                // Anything else (suspect ice, undefined corners) stays bedrock.
            }
        }
    }

    private void set(int x, int y, float level, Surface surface) {
        this.level[x][y] = level;
        this.surface[x][y] = surface;
    }

    /**
     * Read a variable as a [row][column] grid. Of a 3D variable, such as the
     * OMI L2G candidates, only the first 2D slice is read.
     */
    static float[][] readGrid(NetcdfFile nc, String path) throws IOException {
        Variable v = findVariable(nc, path);
        if (v == null) {
            throw new IOException("No variable " + path + " in " + nc.getLocation());
        }
        int[] shape = v.getShape();
        if (shape.length < 2 || shape.length > 3) {
            throw new IOException("Variable " + path + " is not 2D or 3D");
        }
        Array array;
        if (shape.length == 3) {
            try {
                array = v.read(new int[] {0, 0, 0}, new int[] {1, shape[1], shape[2]}).reduce(0);
            } catch (InvalidRangeException e) {
                throw new IOException(e);
            }
        } else {
            array = v.read();
        }
        int rows = shape[shape.length - 2];
        int cols = shape[shape.length - 1];
        System.out.println(path + ": " + rows + " x " + cols);
        float[][] grid = new float[rows][cols];
        Index index = array.getIndex();
        for (int i = 0; i < rows; i++) {
            for (int j = 0; j < cols; j++) {
                grid[i][j] = array.getFloat(index.set(i, j));
            }
        }
        return grid;
    }

    /**
     * Find a variable by its HDF path. HDF-EOS names contain spaces
     * ("Data Fields"), which netCDF-Java may keep, escape or replace with
     * underscores depending on the file format, so compare them loosely.
     */
    static Variable findVariable(NetcdfFile nc, String path) {
        String wanted = normalise(path);
        for (Variable v : nc.getVariables()) {
            if (normalise(v.getFullName()).equals(wanted)) {
                return v;
            }
        }
        return null;
    }

    private static String normalise(String path) {
        String name = path.replace("\\", "").replace(' ', '_');
        return name.startsWith("/") ? name.substring(1) : name;
    }
}
