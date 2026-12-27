package mystic;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.InputEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

@Mod(modid = "mysticmenu", name = "Mystic Client", version = "1.2", clientSideOnly = true)
public class MysticClient {

    static final String[] NAMES = {"FPS", "Coordenadas", "CPS", "Teclas WASD", "Toggle Sprint"};
    static final boolean[] ON = {true, true, false, false, false};

    // Posicoes de: FPS, Coordenadas, CPS, Teclas
    static final int[][] DEFAULT = {{4, 4}, {4, 26}, {4, 48}, {4, 72}};
    static final int[][] POS = {{4, 4}, {4, 26}, {4, 48}, {4, 72}};
    static final int[][] SIZE = {{60, 16}, {120, 16}, {86, 16}, {64, 62}};

    static final List<Long> left = new ArrayList<Long>();
    static final List<Long> right = new ArrayList<Long>();
    static Configuration config;
    private Float normalFov;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        config = new Configuration(event.getSuggestedConfigurationFile());
        config.load();
        for (int i = 0; i < ON.length; i++) {
            ON[i] = config.get("ligado", "mod" + i, ON[i]).getBoolean();
        }
        for (int i = 0; i < POS.length; i++) {
            POS[i][0] = config.get("posicao", "x" + i, DEFAULT[i][0]).getInt();
            POS[i][1] = config.get("posicao", "y" + i, DEFAULT[i][1]).getInt();
        }
        config.save();
    }

    static void save() {
        for (int i = 0; i < ON.length; i++) {
            config.get("ligado", "mod" + i, false).set(ON[i]);
        }
        for (int i = 0; i < POS.length; i++) {
            config.get("posicao", "x" + i, 0).set(POS[i][0]);
            config.get("posicao", "y" + i, 0).set(POS[i][1]);
        }
        config.save();
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        MinecraftForge.EVENT_BUS.register(this);
    }

    // Abre o menu com X ou Shift direito
    @SubscribeEvent
    public void onKey(InputEvent.KeyInputEvent event) {
        int key = Keyboard.getEventKey();
        Minecraft mc = Minecraft.getMinecraft();
        if (Keyboard.getEventKeyState() && mc.currentScreen == null
                && (key == Keyboard.KEY_X || key == Keyboard.KEY_RSHIFT)) {
            mc.displayGuiScreen(new ModMenu());
        }
    }

    @SubscribeEvent
    public void onMouse(MouseEvent event) {
        if (!event.buttonstate) return;
        if (event.button == 0) left.add(System.currentTimeMillis());
        if (event.button == 1) right.add(System.currentTimeMillis());
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (ON[4] && mc.thePlayer != null) {
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindSprint.getKeyCode(), true);
        }

        // Zoom segurando C
        boolean zoom = mc.currentScreen == null && Keyboard.isKeyDown(Keyboard.KEY_C);
        if (zoom && normalFov == null) {
            normalFov = mc.gameSettings.fovSetting;
            mc.gameSettings.fovSetting = 25F;
        } else if (!zoom && normalFov != null) {
            mc.gameSettings.fovSetting = normalFov;
            normalFov = null;
        }
    }

    @SubscribeEvent
    public void onRender(RenderGameOverlayEvent.Text event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.gameSettings.showDebugInfo || mc.thePlayer == null) return;
        if (mc.currentScreen instanceof Editor) return;
        for (int i = 0; i < POS.length; i++) {
            if (ON[i]) draw(mc, i);
        }
    }

    static int count(List<Long> clicks) {
        long now = System.currentTimeMillis();
        while (!clicks.isEmpty() && now - clicks.get(0) > 1000) clicks.remove(0);
        return clicks.size();
    }

    // Mantem o item dentro da tela
    static int[] place(Minecraft mc, int i) {
        ScaledResolution res = new ScaledResolution(mc);
        int x = Math.max(0, Math.min(POS[i][0], res.getScaledWidth() - SIZE[i][0] - 3));
        int y = Math.max(0, Math.min(POS[i][1], res.getScaledHeight() - SIZE[i][1] - 3));
        return new int[] {x, y};
    }

    static void draw(Minecraft mc, int i) {
        int[] p = place(mc, i);
        int x = p[0], y = p[1];
        int cps = count(left);
        int cpsRight = count(right);
        if (i == 0) box(mc, x, y, 60, 16, Minecraft.getDebugFPS() + " FPS", false);
        if (i == 1 && mc.thePlayer != null) {
            box(mc, x, y, 120, 16, (int) Math.floor(mc.thePlayer.posX) + " "
                    + (int) Math.floor(mc.thePlayer.posY) + " "
                    + (int) Math.floor(mc.thePlayer.posZ), false);
        }
        if (i == 2) box(mc, x, y, 86, 16, cps + " | " + cpsRight + " CPS", false);
        if (i == 3) {
            box(mc, x + 22, y, 20, 20, "W", mc.gameSettings.keyBindForward.isKeyDown());
            box(mc, x, y + 22, 20, 20, "A", mc.gameSettings.keyBindLeft.isKeyDown());
            box(mc, x + 22, y + 22, 20, 20, "S", mc.gameSettings.keyBindBack.isKeyDown());
            box(mc, x + 44, y + 22, 20, 20, "D", mc.gameSettings.keyBindRight.isKeyDown());
            box(mc, x, y + 44, 31, 18, "LMB", Mouse.isButtonDown(0));
            box(mc, x + 33, y + 44, 31, 18, "RMB", Mouse.isButtonDown(1));
        }
    }

    // Caixa com sombra roxa e borda azul
    static void box(Minecraft mc, int x, int y, int w, int h, String text, boolean pressed) {
        Gui.drawRect(x + 3, y + 3, x + w + 3, y + h + 3, 0xCC2A1A55);
        Gui.drawRect(x, y, x + w, y + h, 0xFF66DDEE);
        Gui.drawRect(x + 1, y + 1, x + w - 1, y + h - 1, pressed ? 0xEE101810 : 0xEE7A6E50);
        mc.fontRendererObj.drawStringWithShadow(text,
                x + (w - mc.fontRendererObj.getStringWidth(text)) / 2, y + (h - 8) / 2,
                pressed ? 0x33FF44 : 0xFFAA22);
    }

    public static class PencilButton extends GuiButton {
        public PencilButton(int id, int x, int y) {
            super(id, x, y, 18, 18, "");
        }

        @Override
        public void drawButton(Minecraft mc, int mouseX, int mouseY) {
            boolean over = mouseX >= xPosition && mouseY >= yPosition
                    && mouseX < xPosition + 18 && mouseY < yPosition + 18;
            drawRect(xPosition, yPosition, xPosition + 18, yPosition + 18,
                    over ? 0xFF6A2FB5 : 0xFF33205A);
            for (int i = 0; i < 12; i++) {
                int color = i < 2 ? 0xFF222222 : i < 4 ? 0xFFE8C090
                        : i < 10 ? 0xFFFFCC22 : 0xFFFF6688;
                int px = xPosition + 2 + i;
                int py = yPosition + 13 - i;
                drawRect(px, py, px + 3, py + 3, color);
            }
        }
    }

    // Tela para arrastar cada item
    public static class Editor extends GuiScreen {
        private int dragging = -1;
        private int offsetX, offsetY;

        @Override
        public void initGui() {
            buttonList.clear();
            buttonList.add(new GuiButton(0, width / 2 - 102, height - 28, 100, 20, "Pronto"));
            buttonList.add(new GuiButton(1, width / 2 + 2, height - 28, 100, 20, "Resetar"));
        }

        @Override
        protected void actionPerformed(GuiButton button) throws IOException {
            if (button.id == 0) mc.displayGuiScreen(new ModMenu());
            if (button.id == 1) {
                for (int i = 0; i < POS.length; i++) {
                    POS[i][0] = DEFAULT[i][0];
                    POS[i][1] = DEFAULT[i][1];
                }
            }
        }

        @Override
        protected void mouseClicked(int mouseX, int mouseY, int button) throws IOException {
            for (int i = POS.length - 1; i >= 0; i--) {
                int[] p = place(mc, i);
                if (ON[i] && mouseX >= p[0] && mouseX < p[0] + SIZE[i][0]
                        && mouseY >= p[1] && mouseY < p[1] + SIZE[i][1]) {
                    dragging = i;
                    offsetX = mouseX - p[0];
                    offsetY = mouseY - p[1];
                    return;
                }
            }
            super.mouseClicked(mouseX, mouseY, button);
        }

        @Override
        protected void mouseClickMove(int mouseX, int mouseY, int button, long time) {
            if (dragging < 0) return;
            POS[dragging][0] = mouseX - offsetX;
            POS[dragging][1] = mouseY - offsetY;
            POS[dragging] = place(mc, dragging);
        }

        @Override
        protected void mouseReleased(int mouseX, int mouseY, int button) {
            dragging = -1;
            super.mouseReleased(mouseX, mouseY, button);
        }

        @Override
        public void onGuiClosed() {
            save();
        }

        @Override
        public void drawScreen(int mouseX, int mouseY, float partialTicks) {
            drawRect(0, 0, width, height, 0x66000000);
            drawCenteredString(fontRendererObj, "Arraste para mover (ligue o item no menu)",
                    width / 2, height / 2, 0xC99BFF);
            for (int i = 0; i < POS.length; i++) {
                if (ON[i]) draw(mc, i);
            }
            super.drawScreen(mouseX, mouseY, partialTicks);
        }

        @Override
        public boolean doesGuiPauseGame() {
            return false;
        }
    }

    public static class ModMenu extends GuiScreen {
        @Override
        public void initGui() {
            buttonList.clear();
            for (int i = 0; i < NAMES.length; i++) {
                buttonList.add(new GuiButton(i, width / 2 - 80, height / 2 - 60 + i * 24,
                        160, 20, label(i)));
            }
            buttonList.add(new PencilButton(99, width / 2 + 73, height / 2 - 87));
        }

        private String label(int i) {
            return NAMES[i] + ": " + (ON[i] ? "\u00a7aLIGADO" : "\u00a7cDESLIGADO");
        }

        @Override
        protected void actionPerformed(GuiButton button) throws IOException {
            if (button.id == 99) {
                mc.displayGuiScreen(new Editor());
                return;
            }
            int i = button.id;
            ON[i] = !ON[i];
            button.displayString = label(i);
            save();
            if (i == 4 && !ON[i]) {
                KeyBinding.setKeyBindState(mc.gameSettings.keyBindSprint.getKeyCode(), false);
            }
        }

        @Override
        protected void keyTyped(char typed, int key) throws IOException {
            if (key == Keyboard.KEY_X || key == Keyboard.KEY_RSHIFT) {
                mc.displayGuiScreen(null);
            } else {
                super.keyTyped(typed, key);
            }
        }

        @Override
        public void drawScreen(int mouseX, int mouseY, float partialTicks) {
            drawRect(width / 2 - 95, height / 2 - 90, width / 2 + 95, height / 2 + 68, 0xDD1B0B33);
            drawCenteredString(fontRendererObj, "MYSTIC CLIENT", width / 2, height / 2 - 78, 0xB57BFF);
            super.drawScreen(mouseX, mouseY, partialTicks);
        }

        @Override
        public boolean doesGuiPauseGame() {
            return false;
        }
    }
}
     
