src/main/java/mystic/MysticClient.java.
  package mystic;

import java.io.IOException;
import java.util.Random;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.*;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

@Mod(modid = "mysticclient", name = "Mystic Client", version = "1.0", clientSideOnly = true)
public class MysticClient {

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        MinecraftForge.EVENT_BUS.register(this);
    }

    // Troca o menu original pelo nosso
    @SubscribeEvent
    public void onGuiOpen(GuiOpenEvent event) {
        if (event.gui instanceof GuiMainMenu) {
            event.gui = new Menu();
        }
    }

    public static class Menu extends GuiScreen {
        private final float[][] stars = new float[80][3];

        public Menu() {
            Random random = new Random();
            for (float[] s : stars) {
                s[0] = random.nextFloat();
                s[1] = random.nextFloat();
                s[2] = 0.2F + random.nextFloat();
            }
        }

        @Override
        public void initGui() {
            buttonList.clear();
            int x = width / 2 - 90;
            int y = height / 2 - 30;
            buttonList.add(new MysticButton(0, x, y, 180, "Um jogador"));
            buttonList.add(new MysticButton(1, x, y + 25, 180, "Multijogador"));
            buttonList.add(new MysticButton(2, x, y + 50, 88, "Opcoes"));
            buttonList.add(new MysticButton(3, x + 92, y + 50, 88, "Sair"));
        }

        @Override
        protected void actionPerformed(GuiButton button) throws IOException {
            if (button.id == 0) mc.displayGuiScreen(new GuiSelectWorld(this));
            if (button.id == 1) mc.displayGuiScreen(new GuiMultiplayer(this));
            if (button.id == 2) mc.displayGuiScreen(new GuiOptions(this, mc.gameSettings));
            if (button.id == 3) mc.shutdown();
        }

        @Override
        public void drawScreen(int mouseX, int mouseY, float partialTicks) {
            // Fundo roxo escuro
            drawGradientRect(0, 0, width, height, 0xFF1B0B33, 0xFF05030D);

            // Estrelas subindo
            float time = (Minecraft.getSystemTime() % 100000L) / 100000F;
            for (float[] s : stars) {
                float pos = (s[1] - time * (int) (s[2] * 8 + 1)) % 1F;
                if (pos < 0) pos += 1F;
                int x = (int) (s[0] * width);
                int y = (int) (pos * height);
                drawRect(x, y, x + 1, y + 1, 0xAAC9A6FF);
            }

            // Titulo grande
            GlStateManager.pushMatrix();
            GlStateManager.translate(width / 2F, height / 2F - 75, 0);
            GlStateManager.scale(3F, 3F, 1F);
            drawCenteredString(fontRendererObj, "MYSTIC", 0, 0, 0xFFB57BFF);
            GlStateManager.popMatrix();
            drawCenteredString(fontRendererObj, "C L I E N T", width / 2, height / 2 - 47, 0xFFFFFFFF);

            drawString(fontRendererObj, "Mystic Client 1.0 | 1.8.9", 4, height - 12, 0xFF8877AA);

            super.drawScreen(mouseX, mouseY, partialTicks);
        }
    }

    public static class MysticButton extends GuiButton {
        public MysticButton(int id, int x, int y, int w, String text) {
            super(id, x, y, w, 21, text);
        }

        @Override
        public void drawButton(Minecraft mc, int mouseX, int mouseY) {
            if (!visible) return;
            hovered = mouseX >= xPosition && mouseY >= yPosition
                    && mouseX < xPosition + width && mouseY < yPosition + height;
            drawRect(xPosition, yPosition, xPosition + width, yPosition + height,
                    hovered ? 0xCC6A2FB5 : 0x88000000);
            drawRect(xPosition, yPosition + height - 1, xPosition + width, yPosition + height, 0xFFB57BFF);
            drawCenteredString(mc.fontRendererObj, displayString,
                    xPosition + width / 2, yPosition + 6, 0xFFFFFFFF);
        }
    }
}
