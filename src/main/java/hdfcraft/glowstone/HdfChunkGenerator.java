package hdfcraft.glowstone;

import hdfcraft.HdfMap;
import hdfcraft.HdfMap.Surface;

import java.util.Collections;
import java.util.List;
import java.util.Random;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.generator.BlockPopulator;
import org.bukkit.generator.ChunkGenerator;

/**
 * Generates the chunks of a world from an {@link HdfMap}. The centre of the
 * map is at x = 0, z = 0 and north is up, so x is the column and z the row.
 */
public class HdfChunkGenerator extends ChunkGenerator {

    static final Material GRASS = material("GRASS_BLOCK", "GRASS");
    static final Material DIRT = material("COARSE_DIRT", "DIRT");
    static final Material WATER = material("WATER", "STATIONARY_WATER");
    static final Material SEA_ICE = material("WHITE_STAINED_GLASS", "STAINED_GLASS");

    private final HdfMap map;

    public HdfChunkGenerator(HdfMap map) {
        this.map = map;
    }

    @Override
    public ChunkData generateChunkData(World world, Random random, int chunkX, int chunkZ, BiomeGrid biome) {
        ChunkData chunk = createChunkData(world);
        int maxY = Math.min(world.getMaxHeight() - 1, highestBlockY(map));
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                for (int y = 0; y <= maxY; y++) {
                    Material material = blockAt(map, (chunkX << 4) + x, y, (chunkZ << 4) + z);
                    if (material != Material.AIR) {
                        chunk.setBlock(x, y, z, material);
                    }
                }
            }
        }
        return chunk;
    }

    @Override
    public Location getFixedSpawnLocation(World world, Random random) {
        int x = map.spawnPoint.x;
        int z = map.spawnPoint.y;
        return new Location(world, x, topY(map, x, z) + 2, z);
    }

    @Override
    public List<BlockPopulator> getDefaultPopulators(World world) {
        // No trees, ores or lakes: only the data.
        return Collections.emptyList();
    }

    /** The block at the given world coordinates. */
    static Material blockAt(HdfMap map, int x, int y, int z) {
        if (y < 0) {
            return Material.AIR;
        } else if (y == 0) {
            return Material.BEDROCK;
        }
        int col = x + map.width / 2;
        int row = z + map.height / 2;
        if (col < 0 || col >= map.width || row < 0 || row >= map.height) {
            // Outside of the map: flat and flush with the water.
            return (y <= map.waterLevel) ? Material.BEDROCK : Material.AIR;
        }
        Surface surface = map.surface[col][row];
        int top = top(map, col, row);
        if (y > top) {
            return (y <= map.waterLevel) ? WATER : Material.AIR;
        } else if (y == top) {
            return material(surface);
        } else if (surface == Surface.BEDROCK) {
            return Material.BEDROCK;
        } else if (surface == Surface.SEA_ICE) {
            // Sea ice floats on the sea.
            return (y <= HdfMap.SEA_FLOOR) ? Material.SAND : WATER;
        }
        return Material.STONE;
    }

    /** The y of the highest solid or water block at the given world coordinates. */
    static int topY(HdfMap map, int x, int z) {
        int col = x + map.width / 2;
        int row = z + map.height / 2;
        if (col < 0 || col >= map.width || row < 0 || row >= map.height) {
            return map.waterLevel;
        }
        return Math.max(top(map, col, row), map.waterLevel);
    }

    private static int top(HdfMap map, int col, int row) {
        return Math.max(1, (int) (map.level[col][row] + 0.5f));
    }

    private static int highestBlockY(HdfMap map) {
        float highest = map.waterLevel;
        for (float[] column : map.level) {
            for (float level : column) {
                highest = Math.max(highest, level);
            }
        }
        return (int) (highest + 0.5f);
    }

    /** The Minecraft block for a surface type. */
    static Material material(Surface surface) {
        switch (surface) {
            case GRASS:   return GRASS;
            case DIRT:    return DIRT;
            case ROCK:    return Material.STONE;
            case SAND:    return Material.SAND;
            case SNOW:    return Material.SNOW_BLOCK;
            case ICE:     return Material.ICE;
            case SEA_ICE: return SEA_ICE;
            case COAST:   return Material.GLOWSTONE;
            default:      return Material.BEDROCK;
        }
    }

    /**
     * Find a block whose name changed in Minecraft 1.13, so that the plugin
     * works on Glowstone for 1.12.2 and for later versions.
     */
    private static Material material(String name, String legacyName) {
        Material material = Material.getMaterial(name);
        return (material != null) ? material : Material.getMaterial(legacyName);
    }
}
