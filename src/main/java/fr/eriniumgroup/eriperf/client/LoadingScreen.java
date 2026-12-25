package fr.eriniumgroup.eriperf.client;

import fr.eriniumgroup.eriperf.base.LoadingPace;
import fr.eriniumgroup.eriperf.base.LoadingPreset;
import fr.eriniumgroup.eriperf.base.Settings;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.fml.ModLoadingContext;

import java.util.Arrays;

/**
 * The mod's screen, behind the "Config" button of the mod list: the pace of chunk loading. It works with or without a
 * rendering mod, which replaces the video settings.
 */
public final class LoadingScreen extends Screen {
    private static final String KEY = "eriperf.loading.";

    private final Screen parent;

    private LoadingScreen(Screen parent) {
        super(Component.translatable(KEY + "title"));
        this.parent = parent;
    }

    public static void register() {
        ModLoadingContext.get().registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new ConfigScreenHandler.ConfigScreenFactory((minecraft, parent) -> new LoadingScreen(parent)));
    }

    @Override
    protected void init() {
        LoadingPreset current = LoadingPreset.of(LoadingPace.players().chunksPerSecond());
        addRenderableWidget(CycleButton.<LoadingPreset>builder(LoadingScreen::name)
                // A number set by hand shows as the first choice, and stays until the button is used.
                .withValues(Arrays.asList(LoadingPreset.values()))
                .withInitialValue(current == null ? LoadingPreset.FAST : current)
                .withTooltip(preset -> Tooltip.create(Component.translatable(KEY + preset.word() + ".tooltip")))
                .create(this.width / 2 - 150, this.height / 2 - 30, 300, 20, Component.translatable(KEY + "button"),
                        (button, preset) -> Settings.chooseChunksPerSecond(preset.chunksPerSecond())));
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose())
                .bounds(this.width / 2 - 100, this.height / 2 + 40, 200, 20).build());
    }

    private static Component name(LoadingPreset preset) {
        return Component.translatable(KEY + preset.word());
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(this.parent);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        graphics.drawCenteredString(this.font, this.title, this.width / 2, this.height / 2 - 70, 0xFFFFFF);
        // On several lines where the window is narrow.
        int line = this.height / 2 + 2;
        for (FormattedCharSequence part : this.font.split(Component.translatable(KEY + "note"),
                Math.min(300, this.width - 20))) {
            graphics.drawCenteredString(this.font, part, this.width / 2, line, 0xA0A0A0);
            line += this.font.lineHeight + 1;
        }
        super.render(graphics, mouseX, mouseY, partialTick);
    }
}
