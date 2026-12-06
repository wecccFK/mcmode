package hk.arena.blockworks.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Screen.render invokes renderBackground before its widgets. Never blur already drawn custom text. */
public abstract class CrispScreen extends Screen {
    protected CrispScreen(Component title) { super(title); }
    @Override public final void renderBackground(GuiGraphics graphics, int x, int y, float delta) {
        // Our subclasses draw opaque panels explicitly. Do not run the vanilla blur pass here.
    }
    @Override protected final void renderBlurredBackground(float delta) { }
    @Override public boolean isPauseScreen() { return false; }
}
