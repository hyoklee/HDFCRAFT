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

    /** Write an Aquarius-like (lat, lon) grid whose value is 30 + lat / 18, i.e. 30.0 - 40.0. */
    private File writeAquarius() throws Exception {
        File file = tmp.resolve("Q2014.L3m_SSS_1deg.nc").toFile();
        NetcdfFormatWriter.Builder builder = NetcdfFormatWriter.createNewNetcdf3(file.getPath());
        Dimension lat = builder.addDimension("lat", 180);
        Dimension lon = builder.addDimension("lon", 360);
        builder.addVariable("l3m_data", DataType.FLOAT, Arrays.asList(lat, lon));
        ArrayFloat.D2 values = new ArrayFloat.D2(180, 360);
        for (int i = 0; i < 180; i++) {
            for (int j = 0; j < 360; j++) {
                values.set(i, j, 30.0f + i / 18.0f);
            }
        }
        try (NetcdfFormatWriter writer = builder.build()) {
            writer.write("l3m_data", values);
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
        assertEquals(Product.AQUARIUS, Product.fromFilename("Q20141722014263.L3m_SNSU_SCID_V3.0_SSS_1deg.h5"));
        assertEquals(Product.OMI_L2G, Product.fromFilename("C:\\Downloads\\OMI-Aura_L2G-OMDOAO3G_2014m1229_v003.he5"));
        assertEquals(Product.NISE, Product.fromFilename("/data/NISE_SSMISF17_20110424.hdf"));
    }

    @Test
    void readsAquarius() throws Exception {
        File file = writeAquarius();
        HdfMap map = HdfMap.read(file.getPath(), Product.AQUARIUS);
        assertEquals(360, map.width);
        assertEquals(180, map.height);
        assertEquals(30, map.waterLevel);
        assertEquals(new Point(-85, 54), map.spawnPoint);
        // 30 or less stays at the floor of 30.
        assertEquals(30.0f, map.level[0][0], 1e-4f);
        // (35 - 30) / 10 * 128 = 64
        assertEquals(64.0f, map.level[359][90], 1e-3f);
        assertEquals(Surface.GRASS, map.surface[10][179]);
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
        File file = writeAquarius();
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
        assertEquals(Product.ECCO, Product.fromFilename(
                "ATM_SURFACE_TEMP_HUM_WIND_PRES_day_mean_2017-12-31_ECCO_V4r4_latlon_0p50deg.nc"));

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
