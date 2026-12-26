package pureneko.conveyor_belt_plus.config;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.ConfigSpec.CorrectionListener;
import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import com.electronwill.nightconfig.core.utils.UnmodifiableConfigWrapper;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.config.ConfigFileTypeHandler;
import net.minecraftforge.fml.config.IConfigSpec;
import pureneko.conveyor_belt_plus.registry.ConveyorBeltPlus;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.Map;

/** Run before Forge's schema correction removes legacy keys. Forge 47 autosaves every write. */
public final class BatchMigration extends UnmodifiableConfigWrapper<ForgeConfigSpec> implements IConfigSpec<BatchMigration> {
    private static final Map<String, Integer> OLD_DEFAULTS = Map.of("standard", 1, "advanced", 4, "ultimate", 8);
    private volatile boolean migrating;

    BatchMigration(ForgeConfigSpec spec) { super(spec); }

    public boolean isLoaded() { return config.isLoaded(); }
    public void save() { config.save(); }
    @Override public boolean isCorrecting() { return migrating || config.isCorrecting(); }
    @Override public boolean isCorrect(CommentedConfig data) { return config.isCorrect(data); }
    @Override public void afterReload() { config.afterReload(); }

    @Override public synchronized void acceptConfig(CommentedConfig data) {
        if (data != null) migrate(data);
        config.acceptConfig(data);
    }

    @Override public synchronized int correct(CommentedConfig data) {
        return migrate(data) + config.correct(data);
    }

    public synchronized int correct(CommentedConfig data, CorrectionListener listener) {
        return migrate(data) + config.correct(data, listener);
    }

    private int migrate(CommentedConfig data) {
        int changed = 0;
        migrating = true;
        try {
            for (var entry : OLD_DEFAULTS.entrySet()) {
                String prefix = "chute." + entry.getKey() + ".";
                String oldKey = prefix + "stacks", key = prefix + "items";
                if (!data.contains(oldKey)) continue;
                if (changed == 0 && data instanceof CommentedFileConfig file) backup(file);
                Object old = data.get(oldKey);
                if (!data.contains(key) && old instanceof Number count) {
                    int stacks = (int) Math.max(1, Math.min(ConveyorConfig.MAX_BATCH_ITEMS / 64, count.longValue()));
                    int items = stacks == entry.getValue() ? 64 : stacks * 64;
                    data.set(key, items);
                    ConveyorBeltPlus.LOGGER.info("Migrating {} = {} to {} = {}", oldKey, count, key, items);
                }
                data.remove(oldKey);
                changed++;
            }
            return changed;
        } finally {
            migrating = false;
        }
    }

    private static void backup(CommentedFileConfig file) {
        var original = file.getNioPath();
        String fileName = original.getFileName().toString();
        var backup = original.resolveSibling(fileName.substring(0, fileName.lastIndexOf('.')) + "-1.toml.bak");
        try {
            // Forge's file watcher already performs a backup on reload but not on first startup.
            if (!Files.isRegularFile(backup) || Files.mismatch(original, backup) != -1)
                ConfigFileTypeHandler.backUpConfig(file);
            if (Files.mismatch(original, backup) != -1)
                throw new IOException("Backup verification failed: " + backup);
        } catch (IOException ex) {
            throw new UncheckedIOException("Cannot migrate without a backup of " + original, ex);
        }
    }
}
