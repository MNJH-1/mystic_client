package mystic;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureUtil;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.MouseHelper;
import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.client.event.FOVUpdateEvent;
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

@Mod(modid = "mysticmenu", name = "Mystic Client", version = "1.9", clientSideOnly = true)
public class MysticClient {

    static final String[] NAMES = {"FPS", "Coordenadas", "CPS", "Teclas WASD", "Toggle Sprint",
            "Sem Chuva", "Arco-iris", "FOV Dinamico",
            "Armadura", "Pocoes", "Ping",
            "Servidor", "Nick Falso", "Visao Noturna"};
    static final boolean[] ON = {true, true, false, false, false, false, false, true,
            false, false, false, false, false, false};

    // Posicoes de: FPS, Coordenadas, CPS, Teclas, Armadura, Pocoes, Ping
    static final int[][] DEFAULT = {{4, 4}, {4, 26}, {4, 48}, {4, 72}, {200, 4}, {300, 40}, {100, 4}, {4, 160}};
    static final int[][] POS = {{4, 4}, {4, 26}, {4, 48}, {4, 72}, {200, 4}, {300, 40}, {100, 4}, {4, 160}};
    static final int[][] SIZE = {{60, 16}, {120, 16}, {86, 16}, {64, 78}, {52, 72}, {110, 46}, {60, 16}, {130, 20}};

    static final List<Long> left = new ArrayList<Long>();
    static final List<Long> right = new ArrayList<Long>();
    static Configuration config;
    static long lastLeft, lastRight;
    static int screenW = 427, screenH = 240;

    @SubscribeEvent
    public void onFov(FOVUpdateEvent event) {
        if (!ON[7]) event.newfov = 1.0F;
    }
    private Float normalFov;

    // Teclas escolhidas: zoom, freelook, menu
    static final String[] KEY_NAMES = {"Zoom", "Freelook", "Menu", "Gravar replay", "Parar/Sair replay"};
    static final int[] KEYS = {Keyboard.KEY_C, Keyboard.KEY_V, Keyboard.KEY_X,
            Keyboard.KEY_R, Keyboard.KEY_P};
    static boolean freelookToggle = false;
    static boolean looking, swapped;
    static float camYaw, camPitch;
    private float yaw, pitch, prevYaw, prevPitch;
    private int oldView;

    // Nick falso (so aparece na sua tela)
    static String nick = "&a[VIP] MNJH_";
    private NetworkPlayerInfo renamed;
    private IChatComponent oldName;

    // Icone do servidor
    static String iconData;
    static DynamicTexture icon;

    static String fakeName() {
        return nick.replace('&', '\u00a7') + "\u00a7r";
    }

    @SubscribeEvent
    public void onChat(ClientChatReceivedEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (!ON[12] || nick.isEmpty()) return;
        String me = mc.getSession().getUsername();
        String text = event.message.getFormattedText();
        if (text.contains(me)) {
            event.message = new ChatComponentText(text.replace(me, fakeName()));
        }
    }

    private void updateTab(Minecraft mc) {
        NetworkPlayerInfo me = mc.thePlayer == null || mc.getNetHandler() == null ? null
                : mc.getNetHandler().getPlayerInfo(mc.thePlayer.getUniqueID());
        if (ON[12] && !nick.isEmpty() && me != null) {
            if (renamed != me) {
                renamed = me;
                oldName = me.getDisplayName();
            }
            me.setDisplayName(new ChatComponentText(fakeName()));
        } else if (renamed != null) {
            renamed.setDisplayName(oldName);
            renamed = null;
        }
    }

    static void drawServer(Minecraft mc, int x, int y) {
        ServerData server = mc.getCurrentServerData();
        String address = server == null ? "Um jogador" : server.serverIP;
        String data = server == null ? null : server.getBase64EncodedIconData();
        if (data != null && !data.equals(iconData)) {
            iconData = data;
            if (icon != null) icon.deleteGlTexture();
            icon = null;
            try {
                byte[] bytes = java.util.Base64.getMimeDecoder().decode(data);
                icon = new DynamicTexture(TextureUtil.readBufferedImage(
                        new java.io.ByteArrayInputStream(bytes)));
            } catch (Exception e) {
                // icone invalido: usa o padrao
            }
        }
        int w = mc.fontRendererObj.getStringWidth(address) + 28;
        SIZE[7][0] = w;
        Gui.drawRect(x, y, x + w, y + 20, 0x99000000);
        GlStateManager.color(1F, 1F, 1F, 1F);
        if (data != null && icon != null) {
            GlStateManager.bindTexture(icon.getGlTextureId());
        } else {
            mc.getTextureManager().bindTexture(
                    new ResourceLocation("textures/misc/unknown_server.png"));
        }
        Gui.drawModalRectWithCustomSizedTexture(x + 2, y + 2, 0, 0, 16, 16, 16, 16);
        mc.fontRendererObj.drawStringWithShadow(address, x + 23, y + 6, 0xFFFFFF);
    }

    // Otimizacao de FPS
    static boolean boost = false;
    private boolean boostChecked = false;

    static boolean enabled(int hud) {
        return ON[hud < 4 ? hud : hud + 4];
    }

    // Com o freelook ligado o mouse move so a camera
    static class CamMouse extends MouseHelper {
        @Override
        public void mouseXYChange() {
            super.mouseXYChange();
            if (Replay.playing) {
                Minecraft game = Minecraft.getMinecraft();
                float g = game.gameSettings.mouseSensitivity * 0.6F + 0.2F;
                float turn = g * g * g * 8F * 0.15F;
                Replay.camYaw += deltaX * turn;
                Replay.camPitch -= deltaY * turn * (game.gameSettings.invertMouse ? -1 : 1);
                Replay.camPitch = Math.max(-90F, Math.min(90F, Replay.camPitch));
                deltaX = 0;
                deltaY = 0;
            }
            if (!looking) return;
            Minecraft mc = Minecraft.getMinecraft();
            float f = mc.gameSettings.mouseSensitivity * 0.6F + 0.2F;
            float speed = f * f * f * 8F * 0.15F;
            camYaw += deltaX * speed;
            camPitch -= deltaY * speed * (mc.gameSettings.invertMouse ? -1 : 1);
            camPitch = Math.max(-90F, Math.min(90F, camPitch));
            deltaX = 0;
            deltaY = 0;
        }
    }

    static void setBoost(Minecraft mc, boolean on) {
        if (on) {
            // Guarda os graficos de antes para poder voltar
            boolean alreadyLight = !mc.gameSettings.fancyGraphics
                    && mc.gameSettings.particleSetting == 2 && mc.gameSettings.clouds == 0;
            if (!boost && !alreadyLight) {
                config.get("antes", "fancy", true).set(mc.gameSettings.fancyGraphics);
                config.get("antes", "particulas", 0).set(mc.gameSettings.particleSetting);
                config.get("antes", "nuvens", 2).set(mc.gameSettings.clouds);
                config.get("antes", "sombras", true).set(mc.gameSettings.entityShadows);
                config.get("antes", "luz", 2).set(mc.gameSettings.ambientOcclusion);
            }
            if (!boost) {
                config.get("antes", "distancia", 8).set(mc.gameSettings.renderDistanceChunks);
            }
            mc.gameSettings.fancyGraphics = false;
            mc.gameSettings.particleSetting = 2;
            mc.gameSettings.clouds = 0;
            mc.gameSettings.entityShadows = false;
            mc.gameSettings.ambientOcclusion = 0;
            mc.gameSettings.renderDistanceChunks = Math.min(6, mc.gameSettings.renderDistanceChunks);
        } else {
            mc.gameSettings.fancyGraphics = config.get("antes", "fancy", true).getBoolean();
            mc.gameSettings.particleSetting = config.get("antes", "particulas", 0).getInt();
            mc.gameSettings.clouds = config.get("antes", "nuvens", 2).getInt();
            mc.gameSettings.entityShadows = config.get("antes", "sombras", true).getBoolean();
            mc.gameSettings.ambientOcclusion = config.get("antes", "luz", 2).getInt();
            mc.gameSettings.renderDistanceChunks = config.get("antes", "distancia", 8).getInt();
        }
        boost = on;
        mc.gameSettings.saveOptions();
        mc.renderGlobal.loadRenderers();
        save();
    }

    // Mira: ligada, formato, cor, tamanho, espessura, espaco, contorno
    static final int[] CH = {1, 0, 0, 5, 1, 2, 1};
    static final String[] SHAPES = {"Cruz", "Ponto", "Circulo", "Quadrado", "X"};
    static final String[] COLORS = {"Branco", "Verde", "Vermelho", "Roxo", "Azul", "Arco-iris"};
    static final int[] RGB = {0xFFFFFF, 0x33FF44, 0xFF3333, 0xB050FF, 0x33CCFF};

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
        for (int i = 0; i < CH.length; i++) {
            CH[i] = config.get("mira", "v" + i, CH[i]).getInt();
        }
        for (int i = 0; i < KEYS.length; i++) {
            KEYS[i] = config.get("teclas", "k" + i, KEYS[i]).getInt();
        }
        freelookToggle = config.get("teclas", "alternar", false).getBoolean();
        boost = config.get("fps", "otimizar", false).getBoolean();
        nick = config.get("nick", "texto", nick).getString();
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
        for (int i = 0; i < CH.length; i++) {
            config.get("mira", "v" + i, 0).set(CH[i]);
        }
        for (int i = 0; i < KEYS.length; i++) {
            config.get("teclas", "k" + i, 0).set(KEYS[i]);
        }
        config.get("teclas", "alternar", false).set(freelookToggle);
        config.get("fps", "otimizar", false).set(boost);
        config.get("nick", "texto", "").set(nick);
        config.save();
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        MinecraftForge.EVENT_BUS.register(this);
        Minecraft.getMinecraft().mouseHelper = new CamMouse();
        MinecraftForge.EVENT_BUS.register(new Replay());
    }

    // Abre o menu com X ou Shift direito
    @SubscribeEvent
    public void onKey(InputEvent.KeyInputEvent event) {
        int key = Keyboard.getEventKey();
        Minecraft mc = Minecraft.getMinecraft();
        if (!Keyboard.getEventKeyState() || mc.currentScreen != null) return;
        if (key == KEYS[2] || key == Keyboard.KEY_RSHIFT) {
            mc.displayGuiScreen(new ModMenu());
        } else if (key == KEYS[3]) {
            Replay.record(mc);
        } else if (key == KEYS[4]) {
            Replay.stop(mc);
        } else if (key == KEYS[1] && freelookToggle && !Keyboard.isRepeatEvent()) {
            setLooking(mc, !looking);
        }
    }

    private void setLooking(Minecraft mc, boolean on) {
        if (on == looking || mc.thePlayer == null) return;
        if (on) {
            camYaw = mc.thePlayer.rotationYaw;
            camPitch = mc.thePlayer.rotationPitch;
            oldView = mc.gameSettings.thirdPersonView;
            mc.gameSettings.thirdPersonView = 1;
        } else {
            mc.gameSettings.thirdPersonView = oldView;
        }
        looking = on;
    }

    @SubscribeEvent
    public void onMouse(MouseEvent event) {
        if (!event.buttonstate) return;
        long now = System.currentTimeMillis();
        if (event.button == 0) {
            left.add(now);
            lastLeft = now;
        }
        if (event.button == 1) {
            right.add(now);
            lastRight = now;
        }
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        Minecraft mc = Minecraft.getMinecraft();
        updateTab(mc);
        // Visao noturna: brilho no maximo
        if (ON[13]) {
            mc.gameSettings.gammaSetting = 100F;
        } else if (mc.gameSettings.gammaSetting > 1F) {
            mc.gameSettings.gammaSetting = 1F;
        }
        // Aplica a otimizacao sozinha ao entrar no mundo
        if (boost && !boostChecked && mc.theWorld != null) {
            setBoost(mc, true);
            boostChecked = true;
        }
        if (ON[4] && mc.thePlayer != null) {
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindSprint.getKeyCode(), true);
        }

        // Zoom segurando a tecla escolhida
        boolean zoom = mc.currentScreen == null && Keyboard.isKeyDown(KEYS[0]);
        if (zoom && normalFov == null) {
            normalFov = mc.gameSettings.fovSetting;
            mc.gameSettings.fovSetting = 25F;
        } else if (!zoom && normalFov != null) {
            mc.gameSettings.fovSetting = normalFov;
            normalFov = null;
        }
    }

    @SubscribeEvent
    public void onFrame(TickEvent.RenderTickEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (event.phase == TickEvent.Phase.START) {
            boolean can = mc.currentScreen == null && mc.thePlayer != null && !Replay.playing;
            if (!can) setLooking(mc, false);
            else if (!freelookToggle) setLooking(mc, Keyboard.isKeyDown(KEYS[1]));

            Entity view = mc.getRenderViewEntity();
            if (looking && view != null) {
                yaw = view.rotationYaw;
                pitch = view.rotationPitch;
                prevYaw = view.prevRotationYaw;
                prevPitch = view.prevRotationPitch;
                view.rotationYaw = view.prevRotationYaw = camYaw;
                view.rotationPitch = view.prevRotationPitch = camPitch;
                swapped = true;
            }
        } else if (swapped) {
            Entity view = mc.getRenderViewEntity();
            if (view != null) {
                view.rotationYaw = yaw;
                view.rotationPitch = pitch;
                view.prevRotationYaw = prevYaw;
                view.prevRotationPitch = prevPitch;
                // A mira volta a ser a do personagem, nao a da camera
                mc.entityRenderer.getMouseOver(event.renderTickTime);
            }
            swapped = false;
        }
        if (event.phase == TickEvent.Phase.START && ON[5] && mc.theWorld != null) {
            mc.theWorld.setRainStrength(0F);
            mc.theWorld.setThunderStrength(0F);
        }
    }

    @SubscribeEvent
    public void onRender(RenderGameOverlayEvent.Text event) {
        Minecraft mc = Minecraft.getMinecraft();
        screenW = event.resolution.getScaledWidth();
        screenH = event.resolution.getScaledHeight();
        if (mc.gameSettings.showDebugInfo || mc.thePlayer == null) return;
        if (mc.currentScreen instanceof Editor) return;
        for (int i = 0; i < POS.length; i++) {
            if (enabled(i)) draw(mc, i);
        }
    }

    // Troca a mira do jogo pela nossa
    @SubscribeEvent
    public void onCrosshair(RenderGameOverlayEvent.Pre event) {
        if (event.type != RenderGameOverlayEvent.ElementType.CROSSHAIRS || CH[0] == 0) return;
        event.setCanceled(true);
        crosshair(event.resolution.getScaledWidth() / 2, event.resolution.getScaledHeight() / 2);
    }

    static void crosshair(int cx, int cy) {
        int size = CH[3], t = CH[4], gap = CH[5];
        int x = cx - t / 2, y = cy - t / 2;
        List<int[]> parts = new ArrayList<int[]>();
        if (CH[1] == 0) {
            parts.add(new int[] {x, y - gap - size, t, size});
            parts.add(new int[] {x, y + t + gap, t, size});
            parts.add(new int[] {x - gap - size, y, size, t});
            parts.add(new int[] {x + t + gap, y, size, t});
            if (gap == 0) parts.add(new int[] {x, y, t, t});
        } else if (CH[1] == 1) {
            int d = t + size / 4;
            parts.add(new int[] {cx - d / 2, cy - d / 2, d, d});
        } else if (CH[1] == 2) {
            for (int a = 0; a < 360; a += 10) {
                double rad = Math.toRadians(a);
                parts.add(new int[] {x + (int) Math.round(Math.cos(rad) * (size + gap)),
                        y + (int) Math.round(Math.sin(rad) * (size + gap)), t, t});
            }
        } else if (CH[1] == 3) {
            int r = size + gap;
            parts.add(new int[] {x - r, y - r, r * 2 + t, t});
            parts.add(new int[] {x - r, y + r, r * 2 + t, t});
            parts.add(new int[] {x - r, y - r, t, r * 2 + t});
            parts.add(new int[] {x + r, y - r, t, r * 2 + t});
        } else {
            for (int i = gap; i < gap + size; i++) {
                parts.add(new int[] {x + i, y + i, t, t});
                parts.add(new int[] {x - i, y + i, t, t});
                parts.add(new int[] {x + i, y - i, t, t});
                parts.add(new int[] {x - i, y - i, t, t});
            }
        }
        if (CH[6] == 1) {
            for (int[] r : parts) {
                Gui.drawRect(r[0] - 1, r[1] - 1, r[0] + r[2] + 1, r[1] + r[3] + 1, 0xFF000000);
            }
        }
        int color = 0xFF000000 | (CH[2] == 5 ? rainbow(0) : RGB[CH[2]]);
        for (int[] r : parts) {
            Gui.drawRect(r[0], r[1], r[0] + r[2], r[1] + r[3], color);
        }
        GlStateManager.color(1F, 1F, 1F, 1F);
    }

    public static class CrosshairScreen extends GuiScreen {
        @Override
        public void initGui() {
            buttonList.clear();
            int l = width / 2 - 122, r = width / 2 + 2;
            buttonList.add(new GuiButton(0, l, 76, 120, 20, "Mira: " + (CH[0] == 1 ? "Minha" : "Normal")));
            buttonList.add(new GuiButton(1, r, 76, 120, 20, "Formato: " + SHAPES[CH[1]]));
            buttonList.add(new GuiButton(2, l, 98, 120, 20, "Cor: " + COLORS[CH[2]]));
            buttonList.add(new GuiButton(6, r, 98, 120, 20, "Contorno: " + (CH[6] == 1 ? "Sim" : "Nao")));
            for (int i = 3; i <= 5; i++) {
                int y = 120 + (i - 3) * 22;
                buttonList.add(new GuiButton(10 + i, l, y, 30, 20, "-"));
                buttonList.add(new GuiButton(20 + i, r + 90, y, 30, 20, "+"));
            }
            buttonList.add(new GuiButton(99, width / 2 - 60, 188, 120, 20, "Voltar"));
        }

        @Override
        protected void actionPerformed(GuiButton button) throws IOException {
            int id = button.id;
            if (id == 99) {
                mc.displayGuiScreen(new ModMenu());
                return;
            }
            if (id == 0) CH[0] = 1 - CH[0];
            if (id == 1) CH[1] = (CH[1] + 1) % SHAPES.length;
            if (id == 2) CH[2] = (CH[2] + 1) % COLORS.length;
            if (id == 6) CH[6] = 1 - CH[6];
            if (id >= 10) {
                int i = id % 10;
                int min = i == 5 ? 0 : 1;
                int max = i == 3 ? 15 : i == 4 ? 4 : 10;
                CH[i] = Math.max(min, Math.min(max, CH[i] + (id >= 20 ? 1 : -1)));
            }
            save();
            initGui();
        }

        @Override
        public void drawScreen(int mouseX, int mouseY, float partialTicks) {
            drawRect(0, 0, width, height, 0xAA000000);
            drawCenteredString(fontRendererObj, "MIRA", width / 2, 6, 0xB57BFF);
            drawRect(width / 2 - 40, 18, width / 2 + 40, 72, 0xFF556677);
            crosshair(width / 2, 45);
            String[] names = {"Tamanho", "Espessura", "Espaco"};
            for (int i = 0; i < 3; i++) {
                drawCenteredString(fontRendererObj, names[i] + ": " + CH[i + 3],
                        width / 2, 126 + i * 22, 0xFFFFFF);
            }
            super.drawScreen(mouseX, mouseY, partialTicks);
        }

        @Override
        public boolean doesGuiPauseGame() {
            return false;
        }
    }

    static int count(List<Long> clicks) {
        long now = System.currentTimeMillis();
        while (!clicks.isEmpty() && now - clicks.get(0) > 1000) clicks.remove(0);
        return clicks.size();
    }

    // Mantem o item dentro da tela
    static int[] place(Minecraft mc, int i) {
        int x = Math.max(0, Math.min(POS[i][0], screenW - SIZE[i][0] - 3));
        int y = Math.max(0, Math.min(POS[i][1], screenH - SIZE[i][1] - 3));
        return new int[] {x, y};
    }

    static void draw(Minecraft mc, int i) {
        int[] p = place(mc, i);
        int x = p[0], y = p[1];
        int cps = i == 2 ? count(left) : 0;
        int cpsRight = i == 2 ? count(right) : 0;
        if (i == 0) box(mc, x, y, 60, 16, Minecraft.getDebugFPS() + " FPS", false);
        if (i == 1 && mc.thePlayer != null) {
            box(mc, x, y, 120, 16, (int) Math.floor(mc.thePlayer.posX) + " "
                    + (int) Math.floor(mc.thePlayer.posY) + " "
                    + (int) Math.floor(mc.thePlayer.posZ), false);
        }
        if (i == 2) box(mc, x, y, 86, 16, cps + " | " + cpsRight + " CPS", false);
        if (i == 4) drawArmor(mc, x, y);
        if (i == 5) drawPotions(mc, x, y);
        if (i == 6 && mc.thePlayer != null && mc.getNetHandler() != null) {
            NetworkPlayerInfo info = mc.getNetHandler().getPlayerInfo(mc.thePlayer.getUniqueID());
            box(mc, x, y, 60, 16, (info == null ? 0 : info.getResponseTime()) + " ms", false);
        }
        if (i == 7) drawServer(mc, x, y);
        if (i == 3) {
            box(mc, x + 22, y, 20, 20, "W", mc.gameSettings.keyBindForward.isKeyDown());
            box(mc, x, y + 22, 20, 20, "A", mc.gameSettings.keyBindLeft.isKeyDown());
            box(mc, x + 22, y + 22, 20, 20, "S", mc.gameSettings.keyBindBack.isKeyDown());
            box(mc, x + 44, y + 22, 20, 20, "D", mc.gameSettings.keyBindRight.isKeyDown());
            // Fica aceso por um instante, para cliques muito rapidos aparecerem
            long now = System.currentTimeMillis();
            box(mc, x, y + 44, 31, 18, "LMB",
                    Mouse.isButtonDown(0) || now - lastLeft < 100);
            box(mc, x + 33, y + 44, 31, 18, "RMB",
                    Mouse.isButtonDown(1) || now - lastRight < 100);
            box(mc, x, y + 64, 64, 14, "----", mc.gameSettings.keyBindJump.isKeyDown());
        }
    }

    static void drawArmor(Minecraft mc, int x, int y) {
        if (mc.thePlayer == null) return;
        boolean empty = true;
        for (int slot = 0; slot < 4; slot++) {
            ItemStack item = mc.thePlayer.inventory.armorInventory[3 - slot];
            if (item == null) continue;
            empty = false;
            int row = y + slot * 18;
            RenderHelper.enableGUIStandardItemLighting();
            mc.getRenderItem().renderItemAndEffectIntoGUI(item, x, row);
            RenderHelper.disableStandardItemLighting();
            GlStateManager.color(1F, 1F, 1F, 1F);
            if (item.isItemStackDamageable()) {
                mc.fontRendererObj.drawStringWithShadow(
                        "" + (item.getMaxDamage() - item.getItemDamage()), x + 20, row + 4, 0xFFFFFF);
            }
        }
        if (empty && mc.currentScreen instanceof Editor) box(mc, x, y, 52, 72, "Armor", false);
    }

    static void drawPotions(Minecraft mc, int x, int y) {
        if (mc.thePlayer == null) return;
        int row = 0;
        for (PotionEffect effect : mc.thePlayer.getActivePotionEffects()) {
            String level = effect.getAmplifier() > 0 ? " " + (effect.getAmplifier() + 1) : "";
            mc.fontRendererObj.drawStringWithShadow(I18n.format(effect.getEffectName()) + level
                    + " " + Potion.getDurationString(effect), x, y + row * 11, 0xC99BFF);
            row++;
        }
        if (row == 0 && mc.currentScreen instanceof Editor) box(mc, x, y, 110, 46, "Pocoes", false);
    }

    static int rainbow(int shift) {
        float hue = (System.currentTimeMillis() + shift * 10L) % 3000L / 3000F;
        return java.awt.Color.HSBtoRGB(hue, 0.8F, 1F) & 0xFFFFFF;
    }

    // Caixa com sombra roxa e borda azul
    static void box(Minecraft mc, int x, int y, int w, int h, String text, boolean pressed) {
        Gui.drawRect(x + 3, y + 3, x + w + 3, y + h + 3, 0xCC2A1A55);
        Gui.drawRect(x, y, x + w, y + h, 0xFF66DDEE);
        Gui.drawRect(x + 1, y + 1, x + w - 1, y + h - 1, pressed ? 0xEE101810 : 0xEE7A6E50);
        mc.fontRendererObj.drawStringWithShadow(text,
                x + (w - mc.fontRendererObj.getStringWidth(text)) / 2, y + (h - 8) / 2,
                pressed ? 0x33FF44 : ON[6] ? rainbow(x + y) : 0xFFAA22);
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
                if (enabled(i) && mouseX >= p[0] && mouseX < p[0] + SIZE[i][0]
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
                if (enabled(i)) draw(mc, i);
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
                add(i, i, label(i));
            }
            add(97, 14, "Otimizar FPS: " + state(boost));
            add(98, 15, "Mira...");
            add(96, 16, "Teclas...");
            add(95, 17, "Mudar Nick...");
            add(94, 18, "Replay...");
            buttonList.add(new PencilButton(99, width / 2 + 116, height / 2 - 112));
        }

        private void add(int id, int slot, String text) {
            buttonList.add(new GuiButton(id, width / 2 - 132 + (slot % 2) * 134,
                    height / 2 - 90 + (slot / 2) * 20, 130, 19, text));
        }

        private String state(boolean on) {
            return on ? "\u00a7aLIGADO" : "\u00a7cDESLIGADO";
        }

        private String label(int i) {
            return NAMES[i] + ": " + state(ON[i]);
        }

        @Override
        protected void actionPerformed(GuiButton button) throws IOException {
            if (button.id == 94) {
                mc.displayGuiScreen(new Replay.Gallery());
                return;
            }
            if (button.id == 95) {
                mc.displayGuiScreen(new NickScreen());
                return;
            }
            if (button.id == 96) {
                mc.displayGuiScreen(new KeyScreen());
                return;
            }
            if (button.id == 97) {
                setBoost(mc, !boost);
                button.displayString = "Otimizar FPS: " + state(boost);
                return;
            }
            if (button.id == 98) {
                mc.displayGuiScreen(new CrosshairScreen());
                return;
            }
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
            if (key == KEYS[2] || key == Keyboard.KEY_RSHIFT) {
                mc.displayGuiScreen(null);
            } else {
                super.keyTyped(typed, key);
            }
        }

        @Override
        public void drawScreen(int mouseX, int mouseY, float partialTicks) {
            drawRect(width / 2 - 140, height / 2 - 116, width / 2 + 140, height / 2 + 114, 0xDD1B0B33);
            drawCenteredString(fontRendererObj, "MYSTIC CLIENT", width / 2, height / 2 - 104, 0xB57BFF);
            super.drawScreen(mouseX, mouseY, partialTicks);
        }

        @Override
        public boolean doesGuiPauseGame() {
            return false;
        }
    }

    public static class NickScreen extends GuiScreen {
        private GuiTextField field;

        @Override
        public void initGui() {
            Keyboard.enableRepeatEvents(true);
            buttonList.clear();
            field = new GuiTextField(0, fontRendererObj, width / 2 - 100, 50, 200, 20);
            field.setMaxStringLength(48);
            field.setText(nick);
            field.setFocused(true);
            buttonList.add(new GuiButton(1, width / 2 - 60, 120, 120, 20, "Salvar"));
        }

        @Override
        protected void actionPerformed(GuiButton button) throws IOException {
            nick = field.getText();
            ON[12] = !nick.isEmpty();
            save();
            mc.displayGuiScreen(new ModMenu());
        }

        @Override
        protected void keyTyped(char typed, int key) throws IOException {
            if (!field.textboxKeyTyped(typed, key)) super.keyTyped(typed, key);
        }

        @Override
        protected void mouseClicked(int mouseX, int mouseY, int button) throws IOException {
            field.mouseClicked(mouseX, mouseY, button);
            super.mouseClicked(mouseX, mouseY, button);
        }

        @Override
        public void updateScreen() {
            field.updateCursorCounter();
        }

        @Override
        public void onGuiClosed() {
            Keyboard.enableRepeatEvents(false);
        }

        @Override
        public void drawScreen(int mouseX, int mouseY, float partialTicks) {
            drawRect(0, 0, width, height, 0xAA000000);
            drawCenteredString(fontRendererObj, "SEU NICK (use & para cores)", width / 2, 30, 0xB57BFF);
            field.drawTextBox();
            drawCenteredString(fontRendererObj,
                    field.getText().replace('&', '\u00a7'), width / 2, 84, 0xFFFFFF);
            drawCenteredString(fontRendererObj, "&c vermelho  &a verde  &b azul  &6 dourado",
                    width / 2, 102, 0xAAAAAA);
            super.drawScreen(mouseX, mouseY, partialTicks);
        }

        @Override
        public boolean doesGuiPauseGame() {
            return false;
        }
    }

    // Tela para escolher os botoes
    public static class KeyScreen extends GuiScreen {
        private int waiting = -1;

        @Override
        public void initGui() {
            buttonList.clear();
            for (int i = 0; i < KEYS.length; i++) {
                String key = waiting == i ? "aperte uma tecla..." : Keyboard.getKeyName(KEYS[i]);
                buttonList.add(new GuiButton(i, width / 2 - 100, 40 + i * 24, 200, 20,
                        KEY_NAMES[i] + ": " + key));
            }
            buttonList.add(new GuiButton(30, width / 2 - 100, 162, 200, 20,
                    "Freelook: " + (freelookToggle ? "apertar liga/desliga" : "segurar")));
            buttonList.add(new GuiButton(40, width / 2 - 60, 188, 120, 20, "Voltar"));
        }

        @Override
        protected void actionPerformed(GuiButton button) throws IOException {
            if (button.id == 40) {
                mc.displayGuiScreen(new ModMenu());
                return;
            }
            if (button.id == 30) {
                freelookToggle = !freelookToggle;
                save();
            } else {
                waiting = button.id;
            }
            initGui();
        }

        @Override
        protected void keyTyped(char typed, int key) throws IOException {
            if (waiting < 0) {
                super.keyTyped(typed, key);
                return;
            }
            if (key != Keyboard.KEY_ESCAPE && key != Keyboard.KEY_NONE) {
                KEYS[waiting] = key;
                save();
            }
            waiting = -1;
            initGui();
        }

        @Override
        public void drawScreen(int mouseX, int mouseY, float partialTicks) {
            drawRect(0, 0, width, height, 0xAA000000);
            drawCenteredString(fontRendererObj, "TECLAS", width / 2, 20, 0xB57BFF);
            super.drawScreen(mouseX, mouseY, partialTicks);
        }

        @Override
        public boolean doesGuiPauseGame() {
            return false;
        }
    }
}
