package mystic;

import java.io.IOException;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.model.ModelPlayer;
import net.minecraft.client.renderer.entity.RenderPlayer;
import net.minecraft.client.renderer.entity.RendererLivingEntity;
import net.minecraft.entity.Entity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.InputEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import org.lwjgl.input.Keyboard;

@Mod(modid = "mysticemotes", name = "Mystic Emotes", version = "1.0", clientSideOnly = true)
public class Emotes {
    static final String[] NAMES = {"Acenar", "Bater palmas", "Dab", "Continencia", "Reverencia", "Facepalm"};
    static int current = -1;
    private static long start;
    private static int oldView;

    @Mod.EventHandler
    public void postInit(FMLPostInitializationEvent event) {
        MinecraftForge.EVENT_BUS.register(this);
        // Troca o modelo do jogador (skin normal e fina) pelo nosso
        Map<String, RenderPlayer> renders = Minecraft.getMinecraft().getRenderManager().getSkinMap();
        for (Map.Entry<String, RenderPlayer> e : renders.entrySet()) {
            ReflectionHelper.setPrivateValue(RendererLivingEntity.class, e.getValue(),
                    new EmoteModel(e.getKey().equals("slim")), "field_77045_g", "mainModel");
        }
    }

    static void play(int emote) {
        Minecraft mc = Minecraft.getMinecraft();
        if (current < 0) oldView = mc.gameSettings.thirdPersonView;
        current = emote;
        start = System.currentTimeMillis();
        mc.gameSettings.thirdPersonView = 2; // camera de frente
    }

    static void stop() {
        if (current < 0) return;
        current = -1;
        Minecraft.getMinecraft().gameSettings.thirdPersonView = oldView;
    }

    // B abre o menu
    @SubscribeEvent
    public void onKey(InputEvent.KeyInputEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (Keyboard.getEventKeyState() && Keyboard.getEventKey() == Keyboard.KEY_B
                && mc.currentScreen == null) {
            mc.displayGuiScreen(new Menu());
        }
    }

    // Andar ou pular para o emote
    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (current < 0 || event.phase != TickEvent.Phase.END) return;
        if (mc.thePlayer == null || mc.gameSettings.keyBindForward.isKeyDown()
                || mc.gameSettings.keyBindBack.isKeyDown() || mc.gameSettings.keyBindLeft.isKeyDown()
                || mc.gameSettings.keyBindRight.isKeyDown() || mc.gameSettings.keyBindJump.isKeyDown()) {
            stop();
        }
    }

    static class EmoteModel extends ModelPlayer {
        private final float armY;

        EmoteModel(boolean slim) {
            super(0.0F, slim);
            armY = bipedRightArm.rotationPointY;
        }

        @Override
        public void setRotationAngles(float swing, float amount, float age, float yaw, float pitch,
                float scale, Entity entity) {
            // Volta as pecas ao lugar antes de animar
            bipedHead.rotationPointZ = 0;
            bipedBody.rotationPointY = 0;
            bipedBody.rotationPointZ = 0;
            bipedRightArm.rotationPointY = armY;
            bipedLeftArm.rotationPointY = armY;
            super.setRotationAngles(swing, amount, age, yaw, pitch, scale, entity);

            Minecraft mc = Minecraft.getMinecraft();
            if (current >= 0 && entity == mc.thePlayer && mc.gameSettings.thirdPersonView != 0) {
                pose((System.currentTimeMillis() - start) / 1000F);
            }
            copyModelAngles(bipedHead, bipedHeadwear);
            copyModelAngles(bipedBody, bipedBodyWear);
            copyModelAngles(bipedRightArm, bipedRightArmwear);
            copyModelAngles(bipedLeftArm, bipedLeftArmwear);
            copyModelAngles(bipedRightLeg, bipedRightLegwear);
            copyModelAngles(bipedLeftLeg, bipedLeftLegwear);
        }

        private void arm(boolean right, float x, float y, float z) {
            net.minecraft.client.model.ModelRenderer arm = right ? bipedRightArm : bipedLeftArm;
            arm.rotateAngleX = x;
            arm.rotateAngleY = y;
            arm.rotateAngleZ = z;
        }

        private void head(float x, float y) {
            bipedHead.rotateAngleX = x;
            bipedHead.rotateAngleY = y;
        }

        private void pose(float t) {
            float in = Math.min(1F, t * 3F); // entra suave
            float wave = (float) Math.sin(t * 8);
            if (current == 0) {
                arm(true, 0, 0, (2.5F + wave * 0.4F) * in);
                head(0, 0);
            } else if (current == 1) {
                float open = Math.abs((float) Math.sin(t * 9)) * 0.45F;
                arm(true, -1.4F * in, (-0.15F - open) * in, 0);
                arm(false, -1.4F * in, (0.15F + open) * in, 0);
            } else if (current == 2) {
                arm(true, -1.9F * in, -0.9F * in, 0);
                arm(false, 0, 0, -2.1F * in);
                head(0.5F * in, 0.4F * in);
            } else if (current == 3) {
                arm(true, -2.4F * in, -0.75F * in, 0);
                arm(false, 0, 0, 0);
                head(0, 0);
            } else if (current == 4) {
                float bend = 0.75F * (float) Math.abs(Math.sin(t * 1.6));
                float back = 12F * (float) Math.sin(bend);
                float down = 12F - 12F * (float) Math.cos(bend);
                bipedBody.rotateAngleX = bend;
                bipedBody.rotationPointY = down;
                bipedBody.rotationPointZ = -back;
                bipedHead.rotationPointY = down;
                bipedHead.rotationPointZ = -back;
                head(bend, 0);
                bipedRightArm.rotationPointY = armY + down;
                bipedLeftArm.rotationPointY = armY + down;
                bipedRightArm.rotationPointZ = -back;
                bipedLeftArm.rotationPointZ = -back;
                arm(true, bend, 0, 0.1F);
                arm(false, bend, 0, -0.1F);
            } else {
                head(0.45F * in, (float) Math.sin(t * 4) * 0.12F);
                arm(true, -2.1F * in, -0.55F * in, 0);
            }
        }
    }

    public static class Menu extends GuiScreen {
        @Override
        public void initGui() {
            buttonList.clear();
            for (int i = 0; i < NAMES.length; i++) {
                buttonList.add(new GuiButton(i, width / 2 - 122 + (i % 2) * 124,
                        height / 2 - 44 + (i / 2) * 24, 120, 20, NAMES[i]));
            }
            buttonList.add(new GuiButton(100, width / 2 - 60, height / 2 + 34, 120, 20, "Parar"));
        }

        @Override
        protected void actionPerformed(GuiButton button) throws IOException {
            if (button.id == 100) {
                Emotes.stop();
            } else {
                Emotes.play(button.id);
            }
            mc.displayGuiScreen(null);
        }

        @Override
        public void drawScreen(int mouseX, int mouseY, float partialTicks) {
            drawRect(width / 2 - 130, height / 2 - 70, width / 2 + 130, height / 2 + 62, 0xDD1B0B33);
            drawCenteredString(fontRendererObj, "EMOTES", width / 2, height / 2 - 60, 0xB57BFF);
            super.drawScreen(mouseX, mouseY, partialTicks);
        }

        @Override
        public boolean doesGuiPauseGame() {
            return false;
        }
    }
}
