package hdfcraft.glowstone;

import hdfcraft.HdfMap;
import hdfcraft.HdfMap.Product;

import java.io.IOException;
import java.util.Locale;
import java.util.logging.Level;

import org.bukkit.generator.ChunkGenerator;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Makes the HDFCRAFT world generator available to a Glowstone server. Select
 * it for a world in config/glowstone.yml:
 *
 * <pre>
 * worlds:
 *   world:
 *     generator: HDFCRAFT
 * </pre>
 *
 * <p>The HDF file comes from plugins/HDFCRAFT/config.yml, or from the
 * generator id: {@code generator: HDFCRAFT:NISE_SSMISF17_20110424.hdf}.
 */
public class HdfcraftPlugin extends JavaPlugin {

    @Override
    public void onLoad() {
        saveDefaultConfig();
    }

    @Override
    public ChunkGenerator getDefaultWorldGenerator(String worldName, String id) {
        saveDefaultConfig();
        boolean fromId = (id != null) && !id.isEmpty();
        String filename = fromId ? id : getConfig().getString("file", "");
        String productName = fromId ? "" : getConfig().getString("product", "");
        try {
            Product product = (productName == null || productName.isEmpty())
                    ? Product.fromFilename(filename)
                    : Product.valueOf(productName.toUpperCase(Locale.ROOT));
            String variable = fromId ? "" : getConfig().getString("variable", "");
            HdfMap map = HdfMap.read(filename, product, variable);
            getLogger().info("World " + worldName + ": " + product + " " + map.width + " x " + map.height
                    + " from " + filename);
            return new HdfChunkGenerator(map);
        } catch (IOException | IllegalArgumentException e) {
            getLogger().log(Level.SEVERE, "Cannot build world " + worldName + " from " + filename
                    + "; the server will use its own generator", e);
            return null;
        }
    }
}
