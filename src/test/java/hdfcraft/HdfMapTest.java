package hdfcraft;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import hdfcraft.HdfMap.Product;
import hdfcraft.HdfMap.Surface;

import java.awt.Point;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import ucar.ma2.ArrayFloat;
import ucar.ma2.ArrayShort;
import ucar.ma2.DataType;
import ucar.nc2.Dimension;
import ucar.nc2.NetcdfFile;
import ucar.nc2.NetcdfFiles;
import ucar.nc2.write.NetcdfFormatWriter;

class HdfMapTest {

    @TempDir
    Path tmp;

    /**
     * Write an ECCO-like file with two (time, latitude, longitude) variables:
     * EXFatemp rises from 240 in the south to 300 in the north, EXFpress from
     * 95000 in the west to 103000 in the east. The first column is land.
     */
    private File writeEcco() throws Exception {
        File file = tmp.resolve("ATM_day_mean_ECCO_V4r4_latlon_0p50deg.nc").toFile();
        NetcdfFormatWriter.Builder builder = NetcdfFormatWriter.createNewNetcdf3(file.getPath());
        Dimension time = builder.addDimension("time", 1);
        Dimension lat = builder.addDimension("latitude", 7);
        Dimension lon = builder.addDimension("longitude", 10);
        builder.addVariable("EXFatemp", DataType.FLOAT, Arrays.asList(time, lat, lon));
        builder.addVariable("EXFpress", DataType.FLOAT, Arrays.asList(time, lat, lon));
        ArrayFloat.D3 temperature = new ArrayFloat.D3(1, 7, 10);
        ArrayFloat.D3 pressure = new ArrayFloat.D3(1, 7, 10);
        for (int i = 0; i < 7; i++) {
            for (int j = 0; j < 10; j++) {
                temperature.set(0, i, j, (j == 0) ? 9.96921e36f : 240.0f + i * 10.0f);
                pressure.set(0, i, j, (j == 0) ? 9.96921e36f : 94000.0f + j * 1000.0f);
            }
        }
        try (NetcdfFormatWriter writer = builder.build()) {
            writer.write("EXFatemp", temperature);
            writer.write("EXFpress", pressure);
        }
        return file;
    }

    private static float[][] grid(int rows, int cols, float value) {
        float[][] grid = new float[rows][cols];
        for (float[] row : grid) {
            Arrays.fill(row, value);
        }
        return grid;
    }

    @Test
    void guessesProductFromFilename() {
        assertEquals(Product.ECCO, Product.fromFilename(
                "ATM_SURFACE_TEMP_HUM_WIND_PRES_day_mean_2017-12-31_ECCO_V4r4_latlon_0p50deg.nc"));
        assertEquals(Product.OMI_L2G, Product.fromFilename("C:\\Downloads\\OMI-Aura_L2G-OMDOAO3G_2014m1229_v003.he5"));
        assertEquals(Product.NISE, Product.fromFilename("/data/NISE_SSMISF17_20110424.hdf"));
        assertThrows(IllegalArgumentException.class, () -> Product.fromFilename("unknown.h5"));
    }

    @Test
    void readsEcco() throws Exception {
        File file = writeEcco();
        HdfMap map = HdfMap.read(file.getPath(), Product.fromFilename(file.getPath()));
        assertEquals(10, map.width);
        assertEquals(7, map.height);
        assertEquals(0, map.waterLevel);
        assertEquals(new Point(0, 0), map.spawnPoint);
        // The default variable is the temperature: warmest in the north, at the top.
        assertEquals(HdfMap.ECCO_BASE + HdfMap.ECCO_RANGE, map.level[5][0]);
        assertEquals(Surface.SAND, map.surface[5][0]);
        assertEquals(HdfMap.ECCO_BASE, map.level[5][6]);
        assertEquals(Surface.SNOW, map.surface[5][6]);
        assertEquals(Surface.ROCK, map.surface[0][3]);

        // The pressure rises to the east instead.
        HdfMap pressure = HdfMap.read(file.getPath(), Product.ECCO, "EXFpress");
        assertEquals(HdfMap.ECCO_BASE, pressure.level[1][0]);
        assertEquals(HdfMap.ECCO_BASE, pressure.level[1][6]);
        assertEquals(HdfMap.ECCO_BASE + HdfMap.ECCO_RANGE, pressure.level[9][3]);
        assertEquals(Surface.ROCK, pressure.surface[0][3]);
    }

    @Test
    void readsFirstSliceOf3DVariableAndMatchesNamesLoosely() throws Exception {
        File file = tmp.resolve("candidates.nc").toFile();
        NetcdfFormatWriter.Builder builder = NetcdfFormatWriter.createNewNetcdf3(file.getPath());
        Dimension n = builder.addDimension("nCandidate", 2);
        Dimension lat = builder.addDimension("lat", 3);
        Dimension lon = builder.addDimension("lon", 4);
        builder.addVariable("Terrain_Height", DataType.SHORT, Arrays.asList(n, lat, lon));
        ArrayShort.D3 values = new ArrayShort.D3(2, 3, 4, false);
        for (int k = 0; k < 2; k++) {
            for (int i = 0; i < 3; i++) {
                for (int j = 0; j < 4; j++) {
                    values.set(k, i, j, (short) (k * 1000 + i * 10 + j));
                }
            }
        }
        try (NetcdfFormatWriter writer = builder.build()) {
            writer.write("Terrain_Height", values);
        }
        try (NetcdfFile nc = NetcdfFiles.open(file.getPath())) {
            float[][] grid = HdfMap.readGrid(nc, "/Terrain Height");
            assertEquals(3, grid.length);
            assertEquals(4, grid[0].length);
            assertEquals(0.0f, grid[0][0]);
            assertEquals(23.0f, grid[2][3]);
            assertNull(HdfMap.findVariable(nc, "/Data Fields/Terrain Height"));
        }
    }

    @Test
    void missingVariableIsAnError() throws Exception {
        File file = writeEcco();
        IOException e = assertThrows(IOException.class, () -> HdfMap.read(file.getPath(), Product.NISE));
        assertTrue(e.getMessage().contains("Extent"), e.getMessage());
    }

    @Test
    void omiL2GIsFlippedAndBandedByElevation() {
        float[][] metres = grid(720, 1440, -32767); // fill value: ocean
        metres[0][0] = 3200;      // south west corner
        metres[719][1439] = 500;  // north east corner
        metres[719][0] = 1500;
        metres[719][1] = 2500;
        metres[719][2] = 3000;
        HdfMap map = HdfMap.fromOmiL2G(metres);
        assertEquals(1440, map.width);
        assertEquals(720, map.height);
        assertEquals(HdfMap.SEA_LEVEL, map.waterLevel);

        // Row 0 of the data is the south, which is the bottom of the map.
        assertEquals(Surface.SNOW, map.surface[0][719]);
        assertEquals(HdfMap.SEA_LEVEL + 2, map.level[0][719]);
        assertEquals(Surface.GRASS, map.surface[1439][0]);
        assertEquals(HdfMap.SEA_LEVEL, map.level[1439][0]);
        assertEquals(Surface.DIRT, map.surface[0][0]);
        assertEquals(Surface.ROCK, map.surface[1][0]);
        assertEquals(Surface.SNOW, map.surface[2][0]);
        // Ocean is below the water level.
        assertEquals(HdfMap.SEA_FLOOR, map.level[700][300]);
        assertTrue(map.level[700][300] < map.waterLevel);
    }

    @Test
    void niseHemispheresAreSideBySide() {
        float[][] north = grid(721, 721, 255); // ocean
        float[][] south = grid(721, 721, -1);  // ocean, read as a signed byte
        north[0][0] = 254;    // undefined corner
        north[360][360] = 80; // sea ice
        north[100][200] = 0;  // snow free land
        north[100][201] = 103;
        north[100][202] = 104;
        north[100][203] = 252;
        south[360][360] = 101; // permanent ice
        south[10][20] = -4;    // coast (252), read as a signed byte
        HdfMap map = HdfMap.fromNise(north, south);
        int southX = 721 + HdfMap.NISE_GAP;
        assertEquals(721 * 2 + HdfMap.NISE_GAP, map.width);
        assertEquals(721, map.height);

        assertEquals(Surface.BEDROCK, map.surface[0][0]);
        assertEquals(Surface.SEA_ICE, map.surface[360][360]);
        assertEquals(Surface.GRASS, map.surface[200][100]);
        assertEquals(Surface.SNOW, map.surface[201][100]);
        assertEquals(Surface.SNOW, map.surface[202][100]);
        assertEquals(Surface.COAST, map.surface[203][100]);
        assertEquals(HdfMap.SEA_FLOOR, map.level[5][300]);

        // The gap between the hemispheres.
        assertEquals(Surface.BEDROCK, map.surface[721 + 5][300]);
        assertEquals(HdfMap.SEA_LEVEL, map.level[721 + 5][300]);

        assertEquals(Surface.ICE, map.surface[southX + 360][360]);
        assertEquals(HdfMap.SEA_LEVEL + 1, map.level[southX + 360][360]);
        assertEquals(Surface.COAST, map.surface[southX + 20][10]);
        assertEquals(HdfMap.SEA_FLOOR, map.level[southX + 5][300]);
    }

    @Test
    void eccoOceanIsBandedByValueAndLandIsAPlateau() {
        // Row 0 is the south: coldest in the south-west, warmest in the north-west.
        float[][] field = grid(4, 8, 280.0f);
        field[0][0] = 240.0f;
        field[3][0] = 300.0f;
        field[1][5] = 9.96921e36f; // fill value: land
        field[2][5] = Float.NaN;
        HdfMap map = HdfMap.fromEcco(field);

        assertEquals(8, map.width);
        assertEquals(4, map.height);
        assertEquals(0, map.waterLevel);
        // North is up, so the southern row is the last one.
        assertEquals(HdfMap.ECCO_BASE, map.level[0][3]);
        assertEquals(Surface.SNOW, map.surface[0][3]);
        assertEquals(HdfMap.ECCO_BASE + HdfMap.ECCO_RANGE, map.level[0][0]);
        assertEquals(Surface.SAND, map.surface[0][0]);
        assertEquals(Surface.DIRT, map.surface[3][1]);
        assertEquals(HdfMap.ECCO_LAND, map.level[5][2]);
        assertEquals(Surface.ROCK, map.surface[5][2]);
        assertEquals(Surface.ROCK, map.surface[5][1]);
    }
}
