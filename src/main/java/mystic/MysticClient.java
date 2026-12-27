package mystic;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.InputEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.lwjgl.input.Keyboard;

@Mod(modid = "mysticclient", name = "Mystic Client", version = "1.1", clientSideOnly = true)
public class MysticClient {

    static final String[] NAMES = {"FPS", "Coordenadas", "CPS", "Teclas WASD", "Toggle Sprint"};
    static final boolean[] ON = {true, true, false, false, false};

    private final List<Long> clicks = new ArrayList<Long>();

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
        if (event.button == 0 && event.buttonstate) {
            clicks.add(System.currentTimeMillis());
        }
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (event.phase == TickEvent.Phase.START && ON[4] && mc.thePlayer != null) {
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindSprint.getKeyCode(), true);
        }
    }

    // Desenha as informacoes na tela
    @SubscribeEvent
    public void onRender(RenderGameOverlayEvent.Text event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.gameSettings.showDebugInfo || mc.thePlayer == null) return;

        long now = System.currentTimeMillis();
        while (!clicks.isEmpty() && now - clicks.get(0) > 1000) clicks.remove(0);

        List<String> lines = new ArrayList<String>();
        if (ON[0]) lines.add("FPS: " + Minecraft.getDebugFPS());
        if (ON[1]) lines.add("XYZ: " + (int) Math.floor(mc.thePlayer.posX) + " "
                + (int) Math.floor(mc.thePlayer.posY) + " " + (int) Math.floor(mc.thePlayer.posZ));
        if (ON[2]) lines.add("CPS: " + clicks.size());
        if (ON[3]) {
            String keys = "";
            if (mc.gameSettings.keyBindForward.isKeyDown()) keys += "W ";
            if (mc.gameSettings.keyBindLeft.isKeyDown()) keys += "A ";
            if (mc.gameSettings.keyBindBack.isKeyDown()) keys += "S ";
            if (mc.gameSettings.keyBindRight.isKeyDown()) keys += "D ";
            lines.add("Teclas: " + keys);
        }

        int y = 4;
        for (String line : lines) {
            mc.fontRendererObj.drawStringWithShadow(line, 4, y, 0xC99BFF);
            y += 11;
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
        }

        private String label(int i) {
            return NAMES[i] + ": " + (ON[i] ? "\u00a7aLIGADO" : "\u00a7cDESLIGADO");
        }

        @Override
        protected void actionPerformed(GuiButton button) throws IOException {
            int i = button.id;
            ON[i] = !ON[i];
            button.displayString = label(i);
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
