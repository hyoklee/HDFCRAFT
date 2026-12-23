package hdfcraft.glowstone;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import hdfcraft.HdfMap;

import java.util.Arrays;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;

class HdfChunkGeneratorTest {

    private static float[][] grid(int rows, int cols, float value) {
        float[][] grid = new float[rows][cols];
        for (float[] row : grid) {
            Arrays.fill(row, value);
        }
        return grid;
    }

    @Test
    void aquariusIsCentredAndSaltierWaterIsHigher() {
        float[][] sss = grid(180, 360, 0);
        sss[0][0] = 35.0f;    // north west corner: (35 - 30) / 10 * 128 = 64
        sss[90][180] = 37.5f; // centre: 96
        HdfMap map = HdfMap.fromAquarius(sss);

        assertEquals(Material.BEDROCK, HdfChunkGenerator.blockAt(map, 0, 0, 0));
        assertEquals(Material.STONE, HdfChunkGenerator.blockAt(map, 0, 95, 0));
        assertEquals(HdfChunkGenerator.GRASS, HdfChunkGenerator.blockAt(map, 0, 96, 0));
        assertEquals(Material.AIR, HdfChunkGenerator.blockAt(map, 0, 97, 0));
        assertEquals(HdfChunkGenerator.GRASS, HdfChunkGenerator.blockAt(map, -180, 64, -90));
        assertEquals(96, HdfChunkGenerator.topY(map, 0, 0));

        // No data: flat at the water level of 30.
        assertEquals(HdfChunkGenerator.GRASS, HdfChunkGenerator.blockAt(map, 10, 30, 10));
        assertEquals(Material.AIR, HdfChunkGenerator.blockAt(map, 10, 31, 10));
    }

    @Test
    void outsideOfTheMapIsBedrockUpToTheWaterLevel() {
        HdfMap map = HdfMap.fromOmiL2G(grid(720, 1440, -32767));
        assertEquals(Material.BEDROCK, HdfChunkGenerator.blockAt(map, 720, HdfMap.SEA_LEVEL, 0));
        assertEquals(Material.AIR, HdfChunkGenerator.blockAt(map, 720, HdfMap.SEA_LEVEL + 1, 0));
        assertEquals(Material.BEDROCK, HdfChunkGenerator.blockAt(map, 0, HdfMap.SEA_LEVEL, -361));
        assertEquals(HdfMap.SEA_LEVEL, HdfChunkGenerator.topY(map, 5000, 5000));
        assertEquals(Material.AIR, HdfChunkGenerator.blockAt(map, 0, -1, 0));
    }

    @Test
    void omiL2GHasSeaLandAndElevatedSnow() {
        float[][] metres = grid(720, 1440, -32767); // fill value: ocean
        metres[719][0] = 500;   // north west corner
        metres[719][1] = 1500;
        metres[719][2] = 2500;
        metres[719][3] = 3500;
        HdfMap map = HdfMap.fromOmiL2G(metres);
        int sea = HdfMap.SEA_LEVEL;

        // Ocean: sand covered by water.
        assertEquals(Material.SAND, HdfChunkGenerator.blockAt(map, 0, HdfMap.SEA_FLOOR, 0));
        assertEquals(HdfChunkGenerator.WATER, HdfChunkGenerator.blockAt(map, 0, sea, 0));
        assertEquals(Material.AIR, HdfChunkGenerator.blockAt(map, 0, sea + 1, 0));

        assertEquals(HdfChunkGenerator.GRASS, HdfChunkGenerator.blockAt(map, -720, sea, -360));
        assertEquals(Material.STONE, HdfChunkGenerator.blockAt(map, -720, sea - 1, -360));
        assertEquals(HdfChunkGenerator.DIRT, HdfChunkGenerator.blockAt(map, -719, sea, -360));
        assertEquals(Material.STONE, HdfChunkGenerator.blockAt(map, -718, sea, -360));
        assertEquals(Material.SNOW_BLOCK, HdfChunkGenerator.blockAt(map, -717, sea + 2, -360));
        assertEquals(sea + 2, HdfChunkGenerator.topY(map, -717, -360));
    }

    @Test
    void niseShowsIceSnowAndCoast() {
        float[][] north = grid(721, 721, 255); // ocean
        float[][] south = grid(721, 721, 255);
        north[0][0] = 254;  // undefined corner
        north[0][1] = 80;   // sea ice
        north[0][2] = 101;  // permanent ice
        north[0][3] = 103;  // dry snow
        north[0][4] = 252;  // coast
        north[0][5] = 0;    // snow free land
        south[0][0] = 101;
        HdfMap map = HdfMap.fromNise(north, south);
        int sea = HdfMap.SEA_LEVEL;
        int west = -(map.width / 2);
        int northZ = -(map.height / 2);

        assertEquals(Material.BEDROCK, HdfChunkGenerator.blockAt(map, west, sea, northZ));
        // Sea ice floats.
        assertEquals(HdfChunkGenerator.SEA_ICE, HdfChunkGenerator.blockAt(map, west + 1, sea, northZ));
        assertEquals(HdfChunkGenerator.WATER, HdfChunkGenerator.blockAt(map, west + 1, sea - 1, northZ));
        assertEquals(Material.SAND, HdfChunkGenerator.blockAt(map, west + 1, HdfMap.SEA_FLOOR, northZ));
        // Permanent ice is one block higher.
        assertEquals(Material.ICE, HdfChunkGenerator.blockAt(map, west + 2, sea + 1, northZ));
        assertEquals(Material.SNOW_BLOCK, HdfChunkGenerator.blockAt(map, west + 3, sea, northZ));
        assertEquals(Material.GLOWSTONE, HdfChunkGenerator.blockAt(map, west + 4, sea, northZ));
        assertEquals(HdfChunkGenerator.GRASS, HdfChunkGenerator.blockAt(map, west + 5, sea, northZ));
        assertEquals(HdfChunkGenerator.WATER, HdfChunkGenerator.blockAt(map, west + 6, sea, northZ));

        // The southern hemisphere is to the right of the gap.
        int southX = west + 721 + HdfMap.NISE_GAP;
        assertEquals(Material.BEDROCK, HdfChunkGenerator.blockAt(map, southX - 1, sea, northZ));
        assertEquals(Material.ICE, HdfChunkGenerator.blockAt(map, southX, sea + 1, northZ));
    }

    @Test
    void blocksExistInThisVersionOfTheApi() {
        for (HdfMap.Surface surface : HdfMap.Surface.values()) {
            assertNotNull(HdfChunkGenerator.material(surface), surface.name());
        }
        assertNotNull(HdfChunkGenerator.WATER);
    }
}
