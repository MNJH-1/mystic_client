package mystic;

import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.minecraft.MinecraftProfileTexture;
import com.mojang.authlib.properties.Property;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityOtherPlayerMP;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.SkinManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.InputEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.lwjgl.input.Keyboard;

public class Replay {
    static final int MAX = 20 * 60 * 10; // 10 minutos
    static final int LIMIT = 40;         // mobs e players por instante
    static final int MAX_CHUNKS = 900;

    // Um mapa visitado (lobby, sala de espera, partida...)
    static class Scene {
        final Map<Long, char[][]> columns = new LinkedHashMap<Long, char[][]>(); // como era ao chegar
        final Map<Long, char[][]> latest = new HashMap<Long, char[][]>();        // como esta agora
        final List<Long> order = new ArrayList<Long>();
        final List<int[]> changes = new ArrayList<int[]>(); // instante, x, y, z, bloco
    }

    // Quem apareceu na gravacao
    static class Info {
        String type = "", name = "", skin = "", signature = "", model = "default";
        UUID uuid;
        int[] armor = new int[4];
    }

    // Onde estava em cada instante
    static class Snap {
        int key, item;
        float x, y, z, yaw, pitch, head, body;
        boolean sneak, swing;
    }

    // Boneco com a skin guardada
    static class Actor extends EntityOtherPlayerMP {
        ResourceLocation skin;
        String model = "default";

        Actor(World world, GameProfile profile) {
            super(world, profile);
        }

        @Override
        public ResourceLocation getLocationSkin() {
            return skin != null ? skin : super.getLocationSkin();
        }

        @Override
        public String getSkinType() {
            return model;
        }
    }

    // O menu principal ainda usa estes tres; a camera agora e o proprio jogador
    static boolean playing;
    static float camYaw, camPitch;

    static boolean recording, watching, paused;
    private static final List<Snap[]> frames = new ArrayList<Snap[]>();
    private static final Map<Integer, Info> infos = new HashMap<Integer, Info>();
    private static final Map<Integer, EntityLivingBase> actors = new HashMap<Integer, EntityLivingBase>();
    private static final List<Scene> scenes = new ArrayList<Scene>();
    private static final List<Integer> sceneOf = new ArrayList<Integer>();
    private static final Map<UUID, Integer> keys = new HashMap<UUID, Integer>();
    private static final Map<Long, ExtendedBlockStorage[]> built = new HashMap<Long, ExtendedBlockStorage[]>();
    private static final Map<Chunk, ExtendedBlockStorage[]> originals = new HashMap<Chunk, ExtendedBlockStorage[]>();
    private static int lastIndex, sceneNow, changeAt, cursor, saved;
    private static Object recordWorld;
    private static double lastX, lastY, lastZ;
    private static float time, speed;
    private static long lastNano;
    private static Object level;
    private static double backX, backY, backZ;
    private static boolean jump;
    private static WorldSettings.GameType backMode;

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

    static long key(int x, int z) {
        return ((long) x << 32) | (z & 0xFFFFFFFFL);
    }

    private static boolean loaded(Minecraft mc, int x, int z) {
        return !mc.theWorld.getChunkProvider().provideChunk(x, z).isEmpty();
    }

    // ---------- Gravacao ----------

    static void record(Minecraft mc) {
        if (recording || watching || mc.thePlayer == null) return;
        frames.clear();
        infos.clear();
        scenes.clear();
        sceneOf.clear();
        keys.clear();
        saved = 0;
        recordWorld = null;
        recording = true;
        message("Gravando...");
    }

    static void stop(Minecraft mc) {
        if (watching) {
            leave(mc);
        } else if (recording) {
            recording = false;
            save();
        }
    }

    private static int id(ItemStack stack) {
        return stack == null ? 0 : Item.getIdFromItem(stack.getItem());
    }

    private static Snap snap(Minecraft mc, EntityLivingBase e) {
        Integer found = keys.get(e.getUniqueID());
        int k = found != null ? found : keys.size();
        if (found == null || !infos.containsKey(k)) {
            keys.put(e.getUniqueID(), k);
            Info info = new Info();
            if (e instanceof EntityPlayer) {
                GameProfile profile = ((EntityPlayer) e).getGameProfile();
                info.uuid = e.getUniqueID();
                info.name = profile.getName();
                for (Property p : profile.getProperties().get("textures")) {
                    info.skin = p.getValue();
                    if (p.getSignature() != null) info.signature = p.getSignature();
                }
                if (e instanceof net.minecraft.client.entity.AbstractClientPlayer) {
                    info.model = ((net.minecraft.client.entity.AbstractClientPlayer) e).getSkinType();
                }
            } else {
                info.type = EntityList.getEntityString(e);
                if (info.type == null) return null;
            }
            for (int i = 0; i < 4; i++) info.armor[i] = id(e.getEquipmentInSlot(i + 1));
            infos.put(k, info);
        }
        Snap s = new Snap();
        s.key = k;
        s.item = id(e.getHeldItem());
        s.x = (float) e.posX;
        s.y = (float) e.getEntityBoundingBox().minY;
        s.z = (float) e.posZ;
        s.yaw = e.rotationYaw;
        s.pitch = e.rotationPitch;
        s.head = e.rotationYawHead;
        s.body = e.renderYawOffset;
        s.sneak = e.isSneaking();
        s.swing = e.isSwingInProgress && e.swingProgressInt <= 0;
        return s;
    }

    private static void recordTick(Minecraft mc) {
        double px = mc.thePlayer.posX, py = mc.thePlayer.posY, pz = mc.thePlayer.posZ;
        double jump = (px - lastX) * (px - lastX) + (py - lastY) * (py - lastY) + (pz - lastZ) * (pz - lastZ);
        // Trocou de mundo ou foi teleportado: comeca um mapa novo
        if (scenes.isEmpty() || (scenes.size() < 30 && (mc.theWorld != recordWorld || jump > 40 * 40))) {
            scenes.add(new Scene());
            recordWorld = mc.theWorld;
            cursor = 0;
        }
        lastX = px;
        lastY = py;
        lastZ = pz;
        Scene scene = scenes.get(scenes.size() - 1);
        capture(mc, scene);
        watchChanges(mc, scene);
        List<Snap> list = new ArrayList<Snap>();
        Snap me = snap(mc, mc.thePlayer);
        if (me != null) list.add(me);
        for (Entity entity : mc.theWorld.loadedEntityList) {
            if (list.size() >= LIMIT) break;
            if (entity == mc.thePlayer || !(entity instanceof EntityLivingBase) || entity.isInvisible()
                    || entity.getDistanceSqToEntity(mc.thePlayer) > 48 * 48) continue;
            Snap other = snap(mc, (EntityLivingBase) entity);
            if (other != null) list.add(other);
        }
        frames.add(list.toArray(new Snap[list.size()]));
        sceneOf.add(scenes.size() - 1);
    }

    // Copia as colunas inteiras (todas as alturas), poucas por vez
    private static void capture(Minecraft mc, Scene scene) {
        int px = (int) Math.floor(mc.thePlayer.posX) >> 4;
        int pz = (int) Math.floor(mc.thePlayer.posZ) >> 4;
        int left = 3;
        for (int x = px - 4; x <= px + 4; x++) {
            for (int z = pz - 4; z <= pz + 4; z++) {
                if (left == 0 || saved >= MAX_CHUNKS) return;
                long k = key(x, z);
                if (scene.columns.containsKey(k) || !loaded(mc, x, z)) continue;
                ExtendedBlockStorage[] from = mc.theWorld.getChunkFromChunkCoords(x, z).getBlockStorageArray();
                char[][] first = new char[16][];
                char[][] now = new char[16][];
                for (int i = 0; i < 16; i++) {
                    if (from[i] == null || from[i].isEmpty()) continue;
                    first[i] = from[i].getData().clone();
                    now[i] = from[i].getData().clone();
                }
                scene.columns.put(k, first);
                scene.latest.put(k, now);
                scene.order.add(k);
                saved++;
                left--;
            }
        }
    }

    // Anota blocos colocados e quebrados durante a partida
    private static void watchChanges(Minecraft mc, Scene scene) {
        for (int n = 0; n < 16 && n < scene.order.size(); n++) {
            cursor = (cursor + 1) % scene.order.size();
            long k = scene.order.get(cursor);
            int cx = (int) (k >> 32), cz = (int) k;
            if (!loaded(mc, cx, cz)) continue;
            ExtendedBlockStorage[] from = mc.theWorld.getChunkFromChunkCoords(cx, cz).getBlockStorageArray();
            char[][] old = scene.latest.get(k);
            for (int i = 0; i < 16; i++) {
                char[] data = from[i] == null ? null : from[i].getData();
                if (data == null && old[i] == null) continue;
                if (data != null && old[i] != null && Arrays.equals(data, old[i])) continue;
                if (old[i] == null) old[i] = new char[4096];
                for (int j = 0; j < 4096; j++) {
                    char state = data == null ? 0 : data[j];
                    if (state == old[i][j] || scene.changes.size() >= 100000) continue;
                    old[i][j] = state;
                    scene.changes.add(new int[] {frames.size(), cx * 16 + (j & 15),
                            i * 16 + (j >> 8), cz * 16 + ((j >> 4) & 15), state});
                }
            }
        }
    }

    private static void save() {
        if (frames.isEmpty()) return;
        String name = new SimpleDateFormat("dd-MM-yyyy_HH-mm-ss").format(new Date());
        try {
            DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(
                    new FileOutputStream(new File(folder(), name + ".mr3")))));
            try {
                out.writeInt(infos.size());
                for (Map.Entry<Integer, Info> e : infos.entrySet()) {
                    Info i = e.getValue();
                    out.writeInt(e.getKey());
                    out.writeUTF(i.type);
                    out.writeUTF(i.name);
                    out.writeUTF(i.skin);
                    out.writeUTF(i.signature);
                    out.writeUTF(i.model);
                    out.writeUTF(i.uuid == null ? "" : i.uuid.toString());
                    for (int a : i.armor) out.writeInt(a);
                }
                out.writeInt(frames.size());
                for (int n = 0; n < frames.size(); n++) {
                    Snap[] frame = frames.get(n);
                    out.writeByte(sceneOf.get(n));
                    out.writeByte(frame.length);
                    for (Snap s : frame) {
                        out.writeInt(s.key);
                        out.writeShort(s.item);
                        out.writeFloat(s.x);
                        out.writeFloat(s.y);
                        out.writeFloat(s.z);
                        out.writeFloat(s.yaw);
                        out.writeFloat(s.pitch);
                        out.writeFloat(s.head);
                        out.writeFloat(s.body);
                        out.writeBoolean(s.sneak);
                        out.writeBoolean(s.swing);
                    }
                }
                out.writeInt(scenes.size());
                for (Scene scene : scenes) {
                    out.writeInt(scene.columns.size());
                    for (Map.Entry<Long, char[][]> e : scene.columns.entrySet()) {
                        out.writeLong(e.getKey());
                        for (char[] section : e.getValue()) {
                            out.writeBoolean(section != null);
                            if (section != null) {
                                for (char c : section) out.writeChar(c);
                            }
                        }
                    }
                    out.writeInt(scene.changes.size());
                    for (int[] change : scene.changes) {
                        for (int v : change) out.writeInt(v);
                    }
                }
            } finally {
                out.close();
            }
            message("Gravacao salva na galeria.");
        } catch (IOException e) {
            message("Nao consegui salvar: " + e.getMessage());
        }
        frames.clear();
        sceneOf.clear();
        scenes.clear();
    }

    // ---------- Replay ----------

    static String play(Minecraft mc, File file) {
        if (!mc.isSingleplayer() || mc.thePlayer == null) return "Entre em Um jogador para assistir.";
        if (recording) return "Pare a gravacao primeiro.";
        if (watching) leave(mc);
        frames.clear();
        infos.clear();
        scenes.clear();
        sceneOf.clear();
        try {
            DataInputStream in = new DataInputStream(new BufferedInputStream(
                    new GZIPInputStream(new FileInputStream(file))));
            try {
                for (int n = in.readInt(); n > 0; n--) {
                    int k = in.readInt();
                    Info i = new Info();
                    i.type = in.readUTF();
                    i.name = in.readUTF();
                    i.skin = in.readUTF();
                    i.signature = in.readUTF();
                    i.model = in.readUTF();
                    String uuid = in.readUTF();
                    if (!uuid.isEmpty()) i.uuid = UUID.fromString(uuid);
                    for (int a = 0; a < 4; a++) i.armor[a] = in.readInt();
                    infos.put(k, i);
                }
                int count = in.readInt();
                for (int n = 0; n < count && n < MAX; n++) {
                    sceneOf.add((int) in.readByte());
                    Snap[] frame = new Snap[in.readByte()];
                    for (int j = 0; j < frame.length; j++) {
                        Snap s = new Snap();
                        s.key = in.readInt();
                        s.item = in.readShort();
                        s.x = in.readFloat();
                        s.y = in.readFloat();
                        s.z = in.readFloat();
                        s.yaw = in.readFloat();
                        s.pitch = in.readFloat();
                        s.head = in.readFloat();
                        s.body = in.readFloat();
                        s.sneak = in.readBoolean();
                        s.swing = in.readBoolean();
                        frame[j] = s;
                    }
                    frames.add(frame);
                }
                for (int n = in.readInt(); n > 0; n--) {
                    Scene scene = new Scene();
                    for (int c = in.readInt(); c > 0; c--) {
                        long k = in.readLong();
                        char[][] column = new char[16][];
                        for (int i = 0; i < 16; i++) {
                            if (!in.readBoolean()) continue;
                            column[i] = new char[4096];
                            for (int j = 0; j < 4096; j++) column[i][j] = in.readChar();
                        }
                        scene.columns.put(k, column);
                    }
                    for (int c = in.readInt(); c > 0; c--) {
                        int[] change = new int[5];
                        for (int i = 0; i < 5; i++) change[i] = in.readInt();
                        scene.changes.add(change);
                    }
                    scenes.add(scene);
                }
            } finally {
                in.close();
            }
        } catch (IOException e) {
            return "Gravacao com defeito.";
        }
        if (frames.isEmpty() || frames.get(0).length == 0) return "Gravacao vazia.";

        sceneNow = -1;
        built.clear();
        originals.clear();
        actors.clear();
        level = mc.theWorld;
        time = 0;
        speed = 1F;
        lastIndex = -1;
        paused = false;
        lastNano = System.nanoTime();
        watching = true;
        jump = false;

        // Leva voce ate a cena, no criativo e voando
        backX = mc.thePlayer.posX;
        backY = mc.thePlayer.posY;
        backZ = mc.thePlayer.posZ;
        Snap first = frames.get(0)[0];
        moveMe(mc, first.x, first.y + 3, first.z, null);
        mc.displayGuiScreen(null);
        return null;
    }

    // mode nulo = entrar no replay; senao volta para o modo de antes
    private static void moveMe(Minecraft mc, final double x, final double y, final double z,
            final WorldSettings.GameType mode) {
        final IntegratedServer server = mc.getIntegratedServer();
        final UUID me = mc.thePlayer.getUniqueID();
        if (server == null) return;
        server.addScheduledTask(new Runnable() {
            public void run() {
                EntityPlayerMP player = server.getConfigurationManager().getPlayerByUUID(me);
                if (player == null) return;
                if (mode == null) {
                    backMode = player.theItemInWorldManager.getGameType();
                    // Aventura (nao quebra nem coloca blocos), mas voando
                    player.setGameType(WorldSettings.GameType.ADVENTURE);
                    player.capabilities.allowFlying = true;
                    player.capabilities.isFlying = true;
                    player.capabilities.disableDamage = true;
                    player.sendPlayerAbilities();
                }
                player.fallDistance = 0;
                player.setPositionAndUpdate(x, y, z);
                if (mode != null) player.setGameType(mode);
            }
        });
    }

    private static void leave(Minecraft mc) {
        watching = false;
        if (mc.theWorld != null && mc.theWorld == level) {
            for (int k : actors.keySet()) mc.theWorld.removeEntityFromWorld(-2000 - k);
            restore(mc);
            if (mc.thePlayer != null) {
                moveMe(mc, backX, backY, backZ,
                        backMode == null ? WorldSettings.GameType.SURVIVAL : backMode);
            }
        }
        actors.clear();
        originals.clear();
        built.clear();
        scenes.clear();
        sceneOf.clear();
        frames.clear();
        infos.clear();
        level = null;
    }

    private static ExtendedBlockStorage newSection(Minecraft mc, int index, char[] data) {
        boolean sky = !mc.theWorld.provider.getHasNoSky();
        ExtendedBlockStorage section = new ExtendedBlockStorage(index * 16, sky);
        if (data != null) section.setData(data.clone());
        section.removeInvalidBlocks();
        if (sky) {
            for (int j = 0; j < 4096; j++) section.setExtSkylightValue(j & 15, j >> 8, (j >> 4) & 15, 15);
        }
        return section;
    }

    private static void redraw(Minecraft mc, int cx, int cz) {
        mc.theWorld.markBlockRangeForRenderUpdate(cx * 16, 0, cz * 16, cx * 16 + 15, 255, cz * 16 + 15);
    }

    // Devolve os blocos de verdade do seu mundo
    private static void restore(Minecraft mc) {
        for (Map.Entry<Chunk, ExtendedBlockStorage[]> e : originals.entrySet()) {
            System.arraycopy(e.getValue(), 0, e.getKey().getBlockStorageArray(), 0, 16);
            redraw(mc, e.getKey().xPosition, e.getKey().zPosition);
        }
        originals.clear();
    }

    // Mostra o mapa do instante atual, so na sua tela
    private static void world(Minecraft mc, int index) {
        int wanted = sceneOf.get(index);
        if (wanted != sceneNow || index < lastIndex) {
            // So teleporta quando a cena muda de lugar (ex: a partida comecou)
            if (wanted != sceneNow) jump = true;
            restore(mc);
            built.clear();
            sceneNow = wanted;
            changeAt = 0;
            for (Map.Entry<Long, char[][]> e : scenes.get(wanted).columns.entrySet()) {
                ExtendedBlockStorage[] column = new ExtendedBlockStorage[16];
                for (int i = 0; i < 16; i++) {
                    if (e.getValue()[i] != null) column[i] = newSection(mc, i, e.getValue()[i]);
                }
                built.put(e.getKey(), column);
            }
        }
        List<int[]> changes = scenes.get(sceneNow).changes;
        while (changeAt < changes.size() && changes.get(changeAt)[0] <= index) {
            int[] c = changes.get(changeAt++);
            ExtendedBlockStorage[] column = built.get(key(c[1] >> 4, c[3] >> 4));
            if (column == null) continue;
            int i = c[2] >> 4;
            if (column[i] == null) column[i] = newSection(mc, i, null);
            column[i].getData()[(c[2] & 15) << 8 | (c[3] & 15) << 4 | (c[1] & 15)] = (char) c[4];
            column[i].removeInvalidBlocks();
            mc.theWorld.markBlockRangeForRenderUpdate(c[1], c[2], c[3], c[1], c[2], c[3]);
        }
        for (Map.Entry<Long, ExtendedBlockStorage[]> e : built.entrySet()) {
            int cx = (int) (e.getKey() >> 32), cz = e.getKey().intValue();
            if (!loaded(mc, cx, cz)) continue;
            Chunk chunk = mc.theWorld.getChunkFromChunkCoords(cx, cz);
            ExtendedBlockStorage[] shown = chunk.getBlockStorageArray();
            boolean different = false;
            for (int i = 0; i < 16; i++) different |= shown[i] != e.getValue()[i];
            if (!different) continue;
            if (!originals.containsKey(chunk)) originals.put(chunk, shown.clone());
            System.arraycopy(e.getValue(), 0, shown, 0, 16);
            redraw(mc, cx, cz);
        }
    }

    private static ItemStack stack(int itemId) {
        Item item = itemId == 0 ? null : Item.getItemById(itemId);
        return item == null ? null : new ItemStack(item);
    }

    private static EntityLivingBase spawn(Minecraft mc, int k) {
        Info info = infos.get(k);
        if (info == null) return null;
        EntityLivingBase e;
        if (info.uuid != null) {
            GameProfile profile = new GameProfile(info.uuid, info.name);
            final Actor actor;
            if (!info.skin.isEmpty()) {
                profile.getProperties().put("textures", info.signature.isEmpty()
                        ? new Property("textures", info.skin)
                        : new Property("textures", info.skin, info.signature));
            }
            actor = new Actor(mc.theWorld, profile);
            actor.model = info.model;
            actor.getDataWatcher().updateObject(10, Byte.valueOf((byte) 127));
            mc.getSkinManager().loadProfileTextures(profile, new SkinManager.SkinAvailableCallback() {
                public void skinAvailable(MinecraftProfileTexture.Type type, ResourceLocation location,
                        MinecraftProfileTexture texture) {
                    if (type == MinecraftProfileTexture.Type.SKIN) actor.skin = location;
                }
            }, false);
            e = actor;
        } else {
            Entity made = EntityList.createEntityByName(info.type, mc.theWorld);
            if (!(made instanceof EntityLivingBase)) return null;
            e = (EntityLivingBase) made;
        }
        for (int a = 0; a < 4; a++) e.setCurrentItemOrArmor(a + 1, stack(info.armor[a]));
        return e;
    }

    private static void place(EntityLivingBase e, Snap a, Snap b, float part) {
        double x = a.x + (b.x - a.x) * part;
        double y = a.y + (b.y - a.y) * part;
        double z = a.z + (b.z - a.z) * part;
        e.setPosition(x, y, z);
        e.prevPosX = e.lastTickPosX = x;
        e.prevPosY = e.lastTickPosY = y;
        e.prevPosZ = e.lastTickPosZ = z;
        e.motionX = e.motionY = e.motionZ = 0;
        e.rotationYaw = e.prevRotationYaw = a.yaw;
        e.rotationPitch = e.prevRotationPitch = a.pitch;
        e.rotationYawHead = e.prevRotationYawHead = a.head;
        e.renderYawOffset = e.prevRenderYawOffset = a.body;
    }

    private static Snap find(Snap[] frame, int k, Snap fallback) {
        for (Snap s : frame) {
            if (s.key == k) return s;
        }
        return fallback;
    }

    private static void playTick(Minecraft mc) {
        int index = Math.min((int) time, frames.size() - 1);
        Snap[] frame = frames.get(index);
        Snap[] before = frames.get(Math.max(0, index - 1));
        world(mc, index);
        Set<Integer> here = new HashSet<Integer>();
        for (Snap s : frame) {
            // Sem o chao carregado o boneco ficaria invisivel: espera carregar
            if (!loaded(mc, (int) Math.floor(s.x) >> 4, (int) Math.floor(s.z) >> 4)) continue;
            here.add(s.key);
            EntityLivingBase e = actors.get(s.key);
            // O chunk recarregou e levou o boneco junto
            if (e != null && mc.theWorld.getEntityByID(-2000 - s.key) != e) e = null;
            if (e == null) {
                e = spawn(mc, s.key);
                if (e == null) continue;
                place(e, s, s, 0);
                e.forceSpawn = true;
                mc.theWorld.addEntityToWorld(-2000 - s.key, e);
                actors.put(s.key, e);
            }
            // Animacao de andar
            Snap old = find(before, s.key, s);
            float step = paused ? 0 : (float) Math.min(1, Math.hypot(s.x - old.x, s.z - old.z) * 4);
            e.prevLimbSwingAmount = e.limbSwingAmount = step;
            e.limbSwing += step * speed;
            e.setSneaking(s.sneak);
            if (index != lastIndex) {
                if (s.swing) e.swingItem();
                if (id(e.getHeldItem()) != s.item) e.setCurrentItemOrArmor(0, stack(s.item));
            }
        }
        Iterator<Map.Entry<Integer, EntityLivingBase>> it = actors.entrySet().iterator();
        while (it.hasNext()) {
            int k = it.next().getKey();
            if (!here.contains(k)) {
                mc.theWorld.removeEntityFromWorld(-2000 - k);
                it.remove();
            }
        }
        lastIndex = index;
        if (jump && frame.length > 0) {
            jump = false;
            follow(mc, frame[0]);
        }
    }

    // Leva voce para onde o seu boneco foi
    private static void follow(Minecraft mc, final Snap me) {
        final IntegratedServer server = mc.getIntegratedServer();
        final UUID id = mc.thePlayer.getUniqueID();
        if (server == null) return;
        server.addScheduledTask(new Runnable() {
            public void run() {
                EntityPlayerMP player = server.getConfigurationManager().getPlayerByUUID(id);
                if (player != null && watching) player.setPositionAndUpdate(me.x, me.y + 3, me.z);
            }
        });
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld == null || mc.thePlayer == null) {
            if (watching) leave(mc);
            if (recording) stop(mc);
            return;
        }
        if (watching && mc.theWorld != level) {
            leave(mc);
            return;
        }
        if (recording && !mc.isGamePaused()) {
            recordTick(mc);
            if (frames.size() >= MAX) stop(mc);
        }
        if (watching) playTick(mc);
    }

    // Movimento suave a cada quadro
    @SubscribeEvent
    public void onFrame(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START || !watching) return;
        Minecraft mc = Minecraft.getMinecraft();
        long now = System.nanoTime();
        float seconds = Math.min(0.1F, (now - lastNano) / 1000000000F);
        lastNano = now;
        if (!paused && !mc.isGamePaused()) time += seconds * 20F * speed;
        if (time >= frames.size() - 1) time = 0;
        int index = (int) time;
        Snap[] next = frames.get(Math.min(index + 1, frames.size() - 1));
        for (Snap s : frames.get(index)) {
            EntityLivingBase e = actors.get(s.key);
            if (e != null) place(e, s, find(next, s.key, s), time - index);
        }
    }

    // K pausa, L muda a velocidade
    @SubscribeEvent
    public void onKey(InputEvent.KeyInputEvent event) {
        if (!watching || !Keyboard.getEventKeyState() || Minecraft.getMinecraft().currentScreen != null) return;
        if (Keyboard.getEventKey() == Keyboard.KEY_K) paused = !paused;
        if (Keyboard.getEventKey() == Keyboard.KEY_L) speed = speed >= 2F ? 0.25F : speed * 2F;
    }

    private static String clock(int ticks) {
        return String.format("%02d:%02d", ticks / 1200, ticks / 20 % 60);
    }

    @SubscribeEvent
    public void onText(RenderGameOverlayEvent.Text event) {
        Minecraft mc = Minecraft.getMinecraft();
        String text = null;
        if (recording) text = "\u00a7c\u25cf GRAVANDO " + clock(frames.size());
        if (watching) {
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
                    return name.endsWith(".mr3");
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
                String name = files[page * 5 + row].getName().replace(".mr3", "").replace('_', ' ');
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
