package mystic;

import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import com.mojang.authlib.GameProfile;
import net.minecraft.block.Block;
import net.minecraft.util.BlockPos;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityOtherPlayerMP;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MovementInput;
import net.minecraft.util.MovementInputFromOptions;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.lwjgl.input.Keyboard;

public class Replay {
    static final int ACTOR_ID = -1001;
    static final int MAX = 20 * 60 * 20; // 20 minutos

    static class Frame {
        double x, y, z;
        float yaw, pitch, head, body;
        boolean sneak, swing;
        int[] items = new int[5];
        int[] metas = new int[5];
    }

    static boolean recording, playing, paused;
    static float camYaw, camPitch;
    private static final List<Frame> frames = new ArrayList<Frame>();
    private static int dimension;
    // Cenario gravado: colunas de 16x16 com 48 blocos de altura
    static final int TALL = 48, MAX_CHUNKS = 400;
    private static final Map<Long, char[]> terrain = new LinkedHashMap<Long, char[]>();
    private static final Map<Long, char[]> undo = new HashMap<Long, char[]>();
    private static final LinkedList<Long> pending = new LinkedList<Long>();
    private static int originX, originZ, baseY, shiftX, shiftZ;

    static long key(int x, int z) {
        return ((long) x << 32) | (z & 0xFFFFFFFFL);
    }

    private static boolean loaded(Minecraft mc, int x, int z) {
        return !mc.theWorld.getChunkProvider().provideChunk(x, z).isEmpty();
    }

    // Salva uma coluna nova por vez, para nao travar
    private static void capture(Minecraft mc) {
        if (terrain.size() >= MAX_CHUNKS) return;
        int px = (int) Math.floor(mc.thePlayer.posX) >> 4;
        int pz = (int) Math.floor(mc.thePlayer.posZ) >> 4;
        for (int x = px - 2; x <= px + 2; x++) {
            for (int z = pz - 2; z <= pz + 2; z++) {
                if (terrain.containsKey(key(x, z)) || !loaded(mc, x, z)) continue;
                char[] data = new char[256 * TALL];
                for (int i = 0; i < data.length; i++) {
                    BlockPos pos = new BlockPos(x * 16 + (i & 15), baseY + (i >> 8), z * 16 + ((i >> 4) & 15));
                    data[i] = (char) Block.getStateId(mc.theWorld.getBlockState(pos));
                }
                terrain.put(key(x, z), data);
                return;
            }
        }
    }

    // Monta (ou desfaz) o cenario so na sua tela, sem mudar o mundo salvo
    private static void build(Minecraft mc, long chunk, char[] data, char[] old) {
        int x = (int) (chunk >> 32), z = (int) chunk;
        for (int i = 0; i < data.length; i++) {
            BlockPos pos = new BlockPos(x * 16 + (i & 15), 180 + (i >> 8), z * 16 + ((i >> 4) & 15));
            char now = (char) Block.getStateId(mc.theWorld.getBlockState(pos));
            if (old != null) old[i] = now;
            if (now != data[i]) mc.theWorld.setBlockState(pos, Block.getStateById(data[i]), 2);
        }
    }
    private static float time, speed = 1F;
    private static int lastIndex = -1;
    private static long lastNano;
    private static float limb;
    private static Object level;
    private static EntityOtherPlayerMP actor, camera;

    static File folder() {
        File dir = new File(Minecraft.getMinecraft().mcDataDir, "mystic_replays");
        dir.mkdirs();
        return dir;
    }

    static void message(String text) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer != null) {
            mc.thePlayer.addChatMessage(new net.minecraft.util.ChatComponentText("\u00a7d[Replay] \u00a7f" + text));
        }
    }

    static void record(Minecraft mc) {
        if (recording || playing || mc.thePlayer == null) return;
        frames.clear();
        terrain.clear();
        originX = (int) Math.floor(mc.thePlayer.posX) >> 4;
        originZ = (int) Math.floor(mc.thePlayer.posZ) >> 4;
        baseY = Math.max(0, Math.min(208, (int) mc.thePlayer.posY - 16));
        dimension = mc.theWorld.provider.getDimensionId();
        recording = true;
        message("Gravando...");
    }

    // Tecla de parar: termina a gravacao ou sai do replay
    static void stop(Minecraft mc) {
        if (playing) {
            leave(mc);
        } else if (recording) {
            recording = false;
            save();
        }
    }

    private static void save() {
        if (frames.isEmpty()) return;
        String name = new SimpleDateFormat("dd-MM-yyyy_HH-mm-ss").format(new Date());
        try {
            DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(
                    new FileOutputStream(new File(folder(), name + ".mrp")))));
            try {
                out.writeInt(originX);
                out.writeInt(originZ);
                out.writeInt(baseY);
                out.writeInt(frames.size());
                for (Frame f : frames) {
                    out.writeDouble(f.x);
                    out.writeDouble(f.y);
                    out.writeDouble(f.z);
                    out.writeFloat(f.yaw);
                    out.writeFloat(f.pitch);
                    out.writeFloat(f.head);
                    out.writeFloat(f.body);
                    out.writeBoolean(f.sneak);
                    out.writeBoolean(f.swing);
                    for (int i = 0; i < 5; i++) {
                        out.writeInt(f.items[i]);
                        out.writeInt(f.metas[i]);
                    }
                }
                out.writeInt(terrain.size());
                for (Map.Entry<Long, char[]> e : terrain.entrySet()) {
                    out.writeLong(e.getKey());
                    for (char c : e.getValue()) out.writeChar(c);
                }
            } finally {
                out.close();
            }
            message("Gravacao salva na galeria.");
        } catch (IOException e) {
            message("Nao consegui salvar: " + e.getMessage());
        }
    }

    static String play(Minecraft mc, File file) {
        if (!mc.isSingleplayer() || mc.thePlayer == null) return "Entre em Um jogador para assistir.";
        if (recording) return "Pare a gravacao primeiro.";
        if (playing) leave(mc);
        try {
            DataInputStream in = new DataInputStream(new BufferedInputStream(
                    new GZIPInputStream(new FileInputStream(file))));
            try {
                // O cenario e montado no alto, perto de onde voce esta
                int savedX = in.readInt();
                int savedZ = in.readInt();
                int savedY = in.readInt();
                shiftX = (((int) Math.floor(mc.thePlayer.posX) >> 4) - savedX) * 16;
                shiftZ = (((int) Math.floor(mc.thePlayer.posZ) >> 4) - savedZ) * 16;
                int shiftY = 180 - savedY;
                int count = in.readInt();
                frames.clear();
                for (int n = 0; n < count && n < MAX; n++) {
                    Frame f = new Frame();
                    f.x = in.readDouble();
                    f.y = in.readDouble();
                    f.z = in.readDouble();
                    f.yaw = in.readFloat();
                    f.pitch = in.readFloat();
                    f.head = in.readFloat();
                    f.body = in.readFloat();
                    f.sneak = in.readBoolean();
                    f.swing = in.readBoolean();
                    for (int i = 0; i < 5; i++) {
                        f.items[i] = in.readInt();
                        f.metas[i] = in.readInt();
                    }
                    f.x += shiftX;
                    f.y += shiftY;
                    f.z += shiftZ;
                    frames.add(f);
                }
                terrain.clear();
                undo.clear();
                pending.clear();
                int chunks = in.readInt();
                for (int n = 0; n < chunks && n < MAX_CHUNKS; n++) {
                    long saved = in.readLong();
                    long moved = key((int) (saved >> 32) + shiftX / 16, (int) saved + shiftZ / 16);
                    char[] data = new char[256 * TALL];
                    for (int i = 0; i < data.length; i++) data[i] = in.readChar();
                    terrain.put(moved, data);
                    pending.add(moved);
                }
            } finally {
                in.close();
            }
        } catch (IOException e) {
            return "Gravacao com defeito.";
        }
        if (frames.isEmpty()) return "Gravacao vazia.";

        // Boneco com a sua skin
        actor = new EntityOtherPlayerMP(mc.theWorld, mc.thePlayer.getGameProfile());
        actor.getDataWatcher().updateObject(10,
                Byte.valueOf(mc.thePlayer.getDataWatcher().getWatchableObjectByte(10)));
        Frame first = frames.get(0);
        actor.setPosition(first.x, first.y, first.z);
        mc.theWorld.addEntityToWorld(ACTOR_ID, actor);

        // Camera livre
        camera = new EntityOtherPlayerMP(mc.theWorld, new GameProfile(UUID.randomUUID(), "Camera"));
        camera.setPosition(first.x, first.y + 2, first.z);
        camYaw = first.yaw;
        camPitch = 20F;
        move(camera, first.x, first.y + 2, first.z);
        mc.setRenderViewEntity(camera);
        mc.thePlayer.movementInput = new MovementInput();
        mc.gameSettings.thirdPersonView = 0;

        level = mc.theWorld;
        time = 0;
        speed = 1F;
        limb = 0;
        lastIndex = -1;
        lastNano = System.nanoTime();
        paused = false;
        playing = true;
        mc.displayGuiScreen(null);
        return null;
    }

    private static void leave(Minecraft mc) {
        playing = false;
        if (mc.theWorld != null && mc.theWorld == level) {
            for (Map.Entry<Long, char[]> e : undo.entrySet()) build(mc, e.getKey(), e.getValue(), null);
        }
        undo.clear();
        pending.clear();
        terrain.clear();
        if (mc.thePlayer != null) {
            mc.setRenderViewEntity(mc.thePlayer);
            mc.thePlayer.movementInput = new MovementInputFromOptions(mc.gameSettings);
        }
        if (mc.theWorld != null && mc.theWorld == level) mc.theWorld.removeEntityFromWorld(ACTOR_ID);
        actor = null;
        camera = null;
        level = null;
        frames.clear();
    }

    private static void move(EntityOtherPlayerMP e, double x, double y, double z) {
        e.posX = e.prevPosX = e.lastTickPosX = x;
        e.posY = e.prevPosY = e.lastTickPosY = y;
        e.posZ = e.prevPosZ = e.lastTickPosZ = z;
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld == null || mc.thePlayer == null) {
            if (playing) leave(mc);
            if (recording) stop(mc);
            return;
        }
        if (playing && (mc.theWorld != level || mc.thePlayer.isDead)) {
            leave(mc);
            return;
        }
        if (recording && !mc.isGamePaused()) {
            capture(mc);
            Frame f = new Frame();
            f.x = mc.thePlayer.posX;
            f.y = mc.thePlayer.getEntityBoundingBox().minY;
            f.z = mc.thePlayer.posZ;
            f.yaw = mc.thePlayer.rotationYaw;
            f.pitch = mc.thePlayer.rotationPitch;
            f.head = mc.thePlayer.rotationYawHead;
            f.body = mc.thePlayer.renderYawOffset;
            f.sneak = mc.thePlayer.isSneaking();
            f.swing = mc.thePlayer.isSwingInProgress && mc.thePlayer.swingProgressInt <= 0;
            for (int i = 0; i < 5; i++) {
                ItemStack s = i == 0 ? mc.thePlayer.getHeldItem()
                        : mc.thePlayer.inventory.armorInventory[i - 1];
                if (s != null) {
                    f.items[i] = Item.getIdFromItem(s.getItem());
                    f.metas[i] = s.getMetadata();
                }
            }
            frames.add(f);
            if (frames.size() >= MAX || mc.theWorld.provider.getDimensionId() != dimension) stop(mc);
        }
        if (playing && !pending.isEmpty()) {
            long chunk = pending.removeFirst();
            if (loaded(mc, (int) (chunk >> 32), (int) chunk)) {
                char[] old = new char[256 * TALL];
                build(mc, chunk, terrain.get(chunk), old);
                undo.put(chunk, old);
            } else {
                pending.add(chunk);
            }
        }
        if (playing && !frames.isEmpty()) {
            int index = Math.min((int) time, frames.size() - 1);
            Frame f = frames.get(index);
            Frame before = frames.get(Math.max(0, index - 1));
            float step = paused ? 0 : (float) Math.min(1, Math.hypot(f.x - before.x, f.z - before.z) * 4);
            actor.prevLimbSwingAmount = actor.limbSwingAmount = step;
            limb += step * speed;
            actor.limbSwing = limb;
            actor.setSneaking(f.sneak);
            if (index != lastIndex) {
                if (f.swing) actor.swingItem();
                for (int i = 0; i < 5; i++) {
                    Item item = f.items[i] == 0 ? null : Item.getItemById(f.items[i]);
                    actor.setCurrentItemOrArmor(i, item == null ? null : new ItemStack(item, 1, f.metas[i]));
                }
                lastIndex = index;
            }
        }
    }

    @SubscribeEvent
    public void onFrame(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START || !playing) return;
        Minecraft mc = Minecraft.getMinecraft();
        long now = System.nanoTime();
        float seconds = Math.min(0.1F, (now - lastNano) / 1000000000F);
        lastNano = now;

        // Move o boneco suavemente
        if (!paused && !mc.isGamePaused()) time += seconds * 20F * speed;
        if (time >= frames.size() - 1) time = 0;
        int index = (int) time;
        Frame a = frames.get(index);
        Frame b = frames.get(Math.min(index + 1, frames.size() - 1));
        float part = time - index;
        move(actor, a.x + (b.x - a.x) * part, a.y + (b.y - a.y) * part, a.z + (b.z - a.z) * part);
        actor.setPosition(actor.posX, actor.posY, actor.posZ);
        actor.rotationYaw = actor.prevRotationYaw = a.yaw;
        actor.rotationPitch = actor.prevRotationPitch = a.pitch;
        actor.rotationYawHead = actor.prevRotationYawHead = a.head;
        actor.renderYawOffset = actor.prevRenderYawOffset = a.body;

        // Voo da camera
        if (mc.currentScreen == null) {
            double go = (mc.gameSettings.keyBindForward.isKeyDown() ? 1 : 0)
                    - (mc.gameSettings.keyBindBack.isKeyDown() ? 1 : 0);
            double side = (mc.gameSettings.keyBindLeft.isKeyDown() ? 1 : 0)
                    - (mc.gameSettings.keyBindRight.isKeyDown() ? 1 : 0);
            double up = (mc.gameSettings.keyBindJump.isKeyDown() ? 1 : 0)
                    - (mc.gameSettings.keyBindSneak.isKeyDown() ? 1 : 0);
            double dist = seconds * (Keyboard.isKeyDown(mc.gameSettings.keyBindSprint.getKeyCode()) ? 25 : 10);
            double sin = Math.sin(Math.toRadians(camYaw));
            double cos = Math.cos(Math.toRadians(camYaw));
            move(camera, camera.posX + (side * cos - go * sin) * dist,
                    camera.posY + up * dist,
                    camera.posZ + (go * cos + side * sin) * dist);
        }
        camera.rotationYaw = camera.prevRotationYaw = camYaw;
        camera.rotationPitch = camera.prevRotationPitch = camPitch;
        camera.rotationYawHead = camera.prevRotationYawHead = camYaw;
    }

    // No replay: clique esquerdo pausa, direito muda a velocidade
    @SubscribeEvent
    public void onMouse(MouseEvent event) {
        if (!playing) return;
        if (event.buttonstate) {
            if (event.button == 0) paused = !paused;
            if (event.button == 1) speed = speed >= 2F ? 0.25F : speed * 2F;
        }
        event.setCanceled(true);
    }

    @SubscribeEvent
    public void onHand(RenderHandEvent event) {
        if (playing) event.setCanceled(true);
    }

    private static String clock(int ticks) {
        return String.format("%02d:%02d", ticks / 1200, ticks / 20 % 60);
    }

    @SubscribeEvent
    public void onText(RenderGameOverlayEvent.Text event) {
        Minecraft mc = Minecraft.getMinecraft();
        String text = null;
        if (recording) text = "\u00a7c\u25cf GRAVANDO " + clock(frames.size());
        if (playing) {
            text = "REPLAY " + clock((int) time) + " / " + clock(frames.size()) + "  x" + speed
                    + (paused ? "  PAUSADO" : "");
        }
        if (text == null) return;
        int middle = event.resolution.getScaledWidth() / 2;
        mc.fontRendererObj.drawStringWithShadow(text,
                middle - mc.fontRendererObj.getStringWidth(text) / 2, 30, 0xFFFFFF);
    }

    public static class Gallery extends GuiScreen {
        private File[] files;
        private int page, confirm = -1;
        private String warning = "";

        @Override
        public void initGui() {
            buttonList.clear();
            files = folder().listFiles(new FilenameFilter() {
                public boolean accept(File dir, String name) {
                    return name.endsWith(".mrp");
                }
            });
            if (files == null) files = new File[0];
            Arrays.sort(files, new Comparator<File>() {
                public int compare(File a, File b) {
                    return Long.valueOf(b.lastModified()).compareTo(a.lastModified());
                }
            });
            if (page * 5 >= files.length) page = 0;
            for (int row = 0; row < 5 && page * 5 + row < files.length; row++) {
                int n = page * 5 + row;
                int y = 34 + row * 24;
                buttonList.add(new GuiButton(100 + n, width / 2 + 24, y, 46, 20, "Ver"));
                buttonList.add(new GuiButton(10000 + n, width / 2 + 74, y, 66, 20,
                        confirm == n ? "\u00a7cCerteza?" : "Excluir"));
            }
            buttonList.add(new GuiButton(1, width / 2 - 104, 180, 100, 20, "Mais"));
            buttonList.add(new GuiButton(2, width / 2 + 4, 180, 100, 20, "Voltar"));
        }

        @Override
        protected void actionPerformed(GuiButton button) throws IOException {
            if (button.id == 2) {
                mc.displayGuiScreen(new MysticClient.ModMenu());
                return;
            }
            if (button.id == 1) page++;
            if (button.id >= 10000) {
                int n = button.id - 10000;
                if (confirm == n) {
                    files[n].delete();
                    confirm = -1;
                } else {
                    confirm = n;
                }
            } else if (button.id >= 100) {
                String error = play(mc, files[button.id - 100]);
                if (error == null) return;
                warning = error;
            }
            initGui();
        }

        @Override
        public void drawScreen(int mouseX, int mouseY, float partialTicks) {
            drawRect(0, 0, width, height, 0xCC0B0418);
            drawCenteredString(fontRendererObj, "GALERIA DE REPLAYS", width / 2, 14, 0xB57BFF);
            for (int row = 0; row < 5 && page * 5 + row < files.length; row++) {
                String name = files[page * 5 + row].getName().replace(".mrp", "").replace('_', ' ');
                drawString(fontRendererObj, name, width / 2 - 140, 40 + row * 24, 0xFFFFFF);
            }
            if (files.length == 0) {
                drawCenteredString(fontRendererObj, "Nenhuma gravacao ainda", width / 2, 80, 0xAAAAAA);
            }
            drawCenteredString(fontRendererObj, warning, width / 2, 162, 0xFF6666);
            super.drawScreen(mouseX, mouseY, partialTicks);
        }

        @Override
        public boolean doesGuiPauseGame() {
            return false;
        }
    }
}
