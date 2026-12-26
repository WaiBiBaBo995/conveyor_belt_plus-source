package pureneko.conveyor_belt_plus.config;

import com.electronwill.nightconfig.core.file.FileWatcher;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.fml.ModList;
import net.neoforged.fml.config.ConfigTracker;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLConfig;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import pureneko.conveyor_belt_plus.registry.ConveyorBeltPlus;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Use separate native loader instances and throwaway TOML files. Never edit the running world's config. */
@GameTestHolder(ConveyorBeltPlus.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BatchMigrationTests {
    @GameTest(template = "empty", templateNamespace = ConveyorBeltPlus.MOD_ID)
    public static void nativeBackupAndSecondStartup(GameTestHelper test) throws IOException {
        check(test, "stacks = 1", "stacks = 4", "stacks = 8", new int[]{64, 64, 64});
        check(test, "stacks = 3", "stacks = 10", "stacks = 8\nitems = 37", new int[]{192, 640, 37});
        check(test, "items = 10\nstacks = 3", "stacks = 4", "stacks = 64", new int[]{10, 64, 4096});
        test.succeed();
    }

    private static void check(GameTestHelper test, String standard, String advanced, String ultimate, int[] expected) throws IOException {
        Path dir = Files.createTempDirectory("conveyor-batch-test-");
        Path file = dir.resolve(ConveyorConfig.FILE_NAME);
        Path backup = dir.resolve("conveyor_belt_plus-1.toml.bak");
        String original = "[chute.standard]\n" + standard + "\n[chute.advanced]\n" + advanced + "\n[chute.ultimate]\n" + ultimate + "\n";
        var mod = ModList.get().getModContainerById(ConveyorBeltPlus.MOD_ID).orElseThrow();
        var builder = new ModConfigSpec.Builder();
        var entries = new ModConfigSpec.IntValue[3];
        for (int i = 0; i < 3; i++) {
            String prefix = "chute." + new String[]{"standard", "advanced", "ultimate"}[i] + ".";
            int old = new int[]{1, 4, 8}[i];
            entries[i] = builder.defineInRange(prefix + "items",
                    () -> BatchMigration.readLegacy(file, prefix, old), 1, ConveyorConfig.MAX_BATCH_ITEMS);
        }
        var spec = builder.build();
        Files.writeString(file, original);
        String first = null;
        for (int run = 0; run < 2; run++) {
            var tracker = new ConfigTracker();
            tracker.registerConfig(ModConfig.Type.SERVER, spec, mod, ConveyorConfig.FILE_NAME);
            try {
                tracker.loadConfigs(ModConfig.Type.SERVER, dir);
                for (int i = 0; i < 3; i++)
                    test.assertTrue(entries[i].get() == expected[i], "batch tier " + i + " on load " + run);
                String migrated = Files.readString(file);
                test.assertTrue(Files.readString(backup).equals(original), "original TOML backed up byte for byte");
                test.assertFalse(migrated.contains("stacks"), "old keys removed");
                if (run == 0) first = migrated;
                else test.assertTrue(first.equals(migrated), "second startup leaves values and file unchanged");
            } finally {
                tracker.unloadConfigs(ModConfig.Type.SERVER);
            }
        }
        // ConfigTracker enqueues both watch registration and removal asynchronously on Windows.
        // Wait for its work queue before deleting the directory the OS is about to register.
        if (!FMLConfig.getBoolConfigValue(FMLConfig.ConfigValue.DISABLE_CONFIG_WATCHER))
            FileWatcher.defaultInstance().removeWatchFuture(file).orTimeout(5, java.util.concurrent.TimeUnit.SECONDS).join();
        Files.delete(backup);
        Files.delete(file);
        Files.delete(dir);
    }
}
