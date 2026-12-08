package xiabis.modpack.toolbox;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import io.netty.buffer.Unpooled;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import xiabis.modpack.toolbox.client.NuclearFuelScreen;
import xiabis.modpack.toolbox.compat.mekanism.FuelBenchmark;
import xiabis.modpack.toolbox.compat.mekanism.NuclearFuelJei;
import xiabis.modpack.toolbox.fuel.FuelBatchCosts;
import xiabis.modpack.toolbox.fuel.FuelFeed;
import xiabis.modpack.toolbox.fuel.FuelMode;
import xiabis.modpack.toolbox.menu.NuclearFuelMenu;

/** Development-only render probe: no OS input; captures real Minecraft/JEI render targets. */
@JeiPlugin
public final class ClientFuelProbe implements IModPlugin {
    private static IJeiRuntime runtime;
    private static int stage;
    private static int frames;
    private static boolean ready;
    private static int layouts;
    private static int waitingFrames;
    @Override public ResourceLocation getPluginUid() { return XmtMod.id("fuel_probe"); }
    @Override public void onRuntimeAvailable(IJeiRuntime available) { runtime = available; }
    public static void frame(RenderFrameEvent.Post event) {
        if (!Boolean.getBoolean("xmt.fuelProbe")) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || runtime == null) {
            if (mc.screen instanceof net.minecraft.client.gui.screens.BackupConfirmScreen) {
                // FuelProbe is a copy of the development GameTest world; accept its experimental-dimension prompt.
                String proceed = Component.translatable("selectWorld.backupJoinSkipButton").getString();
                mc.screen.children().stream().filter(child -> child instanceof net.minecraft.client.gui.components.Button button
                        && button.getMessage().getString().equals(proceed)).findFirst()
                        .ifPresent(child -> ((net.minecraft.client.gui.components.Button) child).onPress());
                return;
            }
            if (++waitingFrames % 600 == 0 && mc.screen != null) {
                XmtMod.LOGGER.info("FUEL_PROBE_WAIT: {} / {}", mc.screen.getClass().getName(), mc.screen.getTitle().getString());
                try { capture("waiting.png"); } catch (Exception ignored) { }
            }
            return;
        }
        try {
            if (stage == 0) {
                mc.options.guiScale().set(2); mc.resizeDisplay();
                mc.options.languageCode = "zh_cn"; mc.getLanguageManager().setSelected("zh_cn");
                stage = 1;
                mc.reloadResourcePacks().thenRun(() -> mc.execute(() -> ready = true));
                return;
            }
            if (!ready || ++frames < 60 || mc.getOverlay() != null) return;
            frames = 0;
            switch (stage) {
                case 1 -> {
                    validateJei(); show(FuelMode.NAQUADAH_URANIUM, FuelFeed.RAW, 0, false); stage = 2;
                }
                case 2 -> { capture("raw-naquadah-uranium.png"); show(FuelMode.NAQUADAH_URANIUM, FuelFeed.CHEMICAL, 0, false); stage = 3; }
                case 3 -> { capture("chemical-naquadah-uranium.png"); show(FuelMode.RICH_URANIUM, FuelFeed.RAW, 8, true); stage = 4; }
                case 4 -> {
                    capture("rich-uranium-liquid.png");
                    showJei(FuelMode.NAQUADAH_URANIUM, FuelFeed.RAW); stage = 5;
                }
                case 5 -> {
                    capture("jei-raw-naquadah-uranium.png");
                    showJei(FuelMode.NAQUADAH_URANIUM, FuelFeed.CHEMICAL); stage = 6;
                }
                case 6 -> {
                    capture("jei-chemical-naquadah-uranium.png");
                    showJei(FuelMode.RICH_URANIUM, FuelFeed.RAW); stage = 7;
                }
                case 7 -> {
                    capture("jei-rich-uranium.png");
                    Path path = output();
                    Files.writeString(path.resolve("result.txt"), "PASS\nJEI layouts: " + layouts + "\nMachine renders: 3\nJEI screens: 3\n");
                    XmtMod.LOGGER.info("FUEL_PROBE_PASS: {} JEI layouts, 3 machine screens, 3 JEI screens", layouts);
                    stage = 8; mc.stop();
                }
                default -> { }
            }
        } catch (Exception error) {
            XmtMod.LOGGER.error("FUEL_PROBE_FAILED", error);
            try { Files.writeString(output().resolve("result.txt"), "FAIL\n" + error); } catch (Exception ignored) { }
            stage = 8; mc.stop();
        }
    }
    private static void showJei(FuelMode mode, FuelFeed feed) {
        var manager = runtime.getRecipeManager();
        var type = manager.getRecipeType(XmtMod.id("nuclear_fuel"), NuclearFuelJei.Display.class).orElseThrow();
        var examples = manager.createRecipeLookup(type).get().filter(display -> display.recipe().mode() == mode && display.recipe().feed() == feed).toList();
        runtime.getRecipesGui().showRecipes(manager.getRecipeCategory(type), examples, List.of());
    }
    @SuppressWarnings({ "rawtypes", "unchecked" }) private static void validateJei() {
        var manager = runtime.getRecipeManager();
        RecipeType type = manager.getRecipeType(XmtMod.id("nuclear_fuel")).orElseThrow();
        var category = manager.getRecipeCategory(type);
        var recipes = manager.createRecipeLookup(type).get().toList();
        if (recipes.size() != 24) throw new IllegalStateException("Expected 24 JEI examples, got " + recipes.size());
        for (var recipe : recipes) {
            manager.createRecipeLayoutDrawable(category, recipe, runtime.getJeiHelpers().getFocusFactory().getEmptyFocusGroup()).orElseThrow();
            layouts++;
        }
    }
    private static void show(FuelMode mode, FuelFeed feed, int upgrades, boolean liquid) {
        Minecraft mc = Minecraft.getInstance();
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer()); buffer.writeBlockPos(BlockPos.ZERO);
        NuclearFuelMenu menu = new NuclearFuelMenu(991, mc.player.getInventory(), buffer); buffer.release();
        int u = mode == FuelMode.NAQUADAH_URANIUM ? 1 : 2; int n = mode == FuelMode.NAQUADAH_URANIUM ? 10 : 0;
        var plan = FuelBatchCosts.calculate(mode, feed, u, n, 2000, upgrades, liquid, 1, 1, FuelBenchmark.read());
        long[] state = new long[45];
        state[0] = mode.ordinal(); state[1] = feed.ordinal(); state[2] = liquid ? 1 : 0;
        state[3] = plan.ticks() / 2; state[4] = plan.ticks(); state[5] = 0;
        state[6] = 1_234_567_890; state[7] = 3_000_000_000L; state[8] = 200000;
        state[9] = plan.water(); state[10] = plan.energy(); state[11] = 2000; state[12] = upgrades;
        state[13] = 1; state[14] = 1; state[15] = 1; state[16] = 500000;
        String[] ids = { "mekanism:ingot_uranium", "mekanism_extras:ingot_naquadah", "mekanism:dust_sulfur", "mekanism:fluorite_gem", "mekanism:dust_osmium" };
        for (int index = 0; index < 5; index++) {
            state[17 + index] = 4096; state[22 + index] = plan.material(index);
            menu.getSlot(index).set(new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(ids[index])), 64));
        }
        if (upgrades > 0) menu.getSlot(5).set(new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("mekanism:upgrade_chemical")), upgrades));
        if (mode.supportsLiquid()) menu.getSlot(6).set(new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("mekanism_extras:upgrade_ionic_membrane"))));
        for (int index = 0; index < 3; index++) { state[27 + index] = 100000; state[30 + index] = plan.chemical(index); }
        for (int index = 0; index < 6; index++) state[33 + index] = index + 1;
        state[39 + mode.ordinal()] = liquid ? 0 : state[16]; if (liquid) state[44] = state[16];
        menu.updateState(state);
        mc.setScreen(new NuclearFuelScreen(menu, mc.player.getInventory(), Component.translatable("block.xiabis_modpack_toolbox.nuclear_fuel_synthesizer")));
    }
    private static Path output() throws java.io.IOException {
        Path path = Path.of(System.getProperty("xmt.fuelProbeOutput")); Files.createDirectories(path); return path;
    }
    private static void capture(String name) throws java.io.IOException {
        try (var image = Screenshot.takeScreenshot(Minecraft.getInstance().getMainRenderTarget())) { image.writeToFile(output().resolve(name)); }
    }
}
