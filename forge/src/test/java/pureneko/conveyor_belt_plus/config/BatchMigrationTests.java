package pureneko.conveyor_belt_plus.config;

import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import pureneko.conveyor_belt_plus.registry.ConveyorBeltPlus;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Use a separate native file config in autosave mode, as used by Forge 47. */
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
        Path dir = Files.createTempDirectory("conveyor-forge-batch-");
        Path file = dir.resolve(ConveyorConfig.FILE_NAME);
        Path backup = dir.resolve("conveyor_belt_plus-1.toml.bak");
        String original = "[chute.standard]\n" + standard + "\n[chute.advanced]\n" + advanced + "\n[chute.ultimate]\n" + ultimate + "\n";
        Files.writeString(file, original);
        var builder = new ForgeConfigSpec.Builder();
        var entries = new ForgeConfigSpec.IntValue[3];
        for (int i = 0; i < 3; i++)
            entries[i] = builder.defineInRange("chute." + new String[]{"standard", "advanced", "ultimate"}[i]
                    + ".items", 64, 1, ConveyorConfig.MAX_BATCH_ITEMS);
        var spec = new BatchMigration(builder.build());
        String first = null;
        for (int run = 0; run < 2; run++) {
            try (var config = CommentedFileConfig.builder(file).sync().preserveInsertionOrder().autosave().build()) {
                config.load();
                spec.acceptConfig(config);
                config.save();
                for (int i = 0; i < 3; i++)
                    test.assertTrue(entries[i].get() == expected[i], "batch tier " + i + " on load " + run);
                String migrated = Files.readString(file);
                test.assertTrue(Files.readString(backup).equals(original), "original TOML backed up byte for byte");
                test.assertFalse(migrated.contains("stacks"), "old keys removed");
                if (run == 0) first = migrated;
                else test.assertTrue(first.equals(migrated), "second startup leaves values and file unchanged");
            } finally {
                spec.acceptConfig(null);
            }
        }
        Files.delete(backup);
        Files.delete(file);
        Files.delete(dir);
    }
}
