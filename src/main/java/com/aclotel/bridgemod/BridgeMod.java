package com.aclotel.bridgemod;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.gameevent.InputEvent;
import org.lwjgl.input.Keyboard;

@Mod(modid = BridgeMod.MODID, name = BridgeMod.NAME, version = BridgeMod.VERSION,
     acceptedMinecraftVersions = "[1.8.9]")
public class BridgeMod {
    public static final String MODID = "bridgemod";
    public static final String NAME = "Bridge Mod by AcLoTeL";
    public static final String VERSION = "1.0.0";

    private static final Minecraft mc = Minecraft.getMinecraft();

    private static final String[] MODES = {
        "Speed Telly", "Normal Telly", "GodBridge", "Diagonal GodBridge",
        "Moonwalk", "ChaCha Bridge", "Breezily Bridge", "Andromeda Bridge",
        "Derp Bridge", "Jitter Bridge", "One-Stack", "Schneller",
        "Witchly Bridge", "Fruit Bridge", "Inverted Hammer"
    };

    private int modeIndex = 0;
    private boolean wasHolding = false;
    private boolean saveInProgress = false;
    private boolean savePlacedWater = false;
    private boolean pendingHammer = false;
    private int tick = 0;
    private int placedSinceJump = 0;
    private int hammerCounter = 0;
    private int lastStrafe = 0;
    private int originalSlot = -1;
    private double startY = Double.NaN;
    private float savedYaw;
    private float savedPitch;

    private final KeyBinding startKey =
        new KeyBinding("Bridge Mod: Hold to build", Keyboard.KEY_B, "Bridge Mod");
    private final KeyBinding modeKey =
        new KeyBinding("Bridge Mod: Next mode", Keyboard.KEY_N, "Bridge Mod");

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        net.minecraftforge.fml.client.registry.ClientRegistry.registerKeyBinding(startKey);
        net.minecraftforge.fml.client.registry.ClientRegistry.registerKeyBinding(modeKey);
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void onKeyInput(InputEvent.KeyInputEvent event) {
        if (mc.thePlayer == null || mc.theWorld == null) return;
        if (modeKey.isPressed()) {
            modeIndex = (modeIndex + 1) % MODES.length;
            mc.thePlayer.addChatMessage(new net.minecraft.util.ChatComponentText(
                "[BridgeMod] Mode: " + MODES[modeIndex]));
        }
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || mc.thePlayer == null || mc.theWorld == null) return;

        tick++;
        boolean guiClosed = mc.currentScreen == null;
        boolean held = guiClosed && Keyboard.isKeyDown(Keyboard.KEY_B);

        // A fall rescue that has already started is allowed to finish after B is released.
        if (saveInProgress) {
            runFallSave();
            if (!held) {
                releaseMovementKeys();
                startY = Double.NaN;
                wasHolding = false;
            }
            return;
        }

        if (!held) {
            if (wasHolding) stopBuilding();
            wasHolding = false;
            return;
        }

        if (!wasHolding) {
            wasHolding = true;
            startY = mc.thePlayer.posY;
            tick = 0;
            placedSinceJump = 0;
            savedYaw = mc.thePlayer.rotationYaw;
            savedPitch = mc.thePlayer.rotationPitch;
            originalSlot = mc.thePlayer.inventory.currentItem;
        }

        if (Double.isNaN(startY)) startY = mc.thePlayer.posY;
        if (tryStartFallSave()) {
            runFallSave();
            return;
        }

        selectBuildingBlock();
        applySafeWalk();
        runMode();
        placeBridgeBlock();
    }

    private void stopBuilding() {
        // Inverted Hammer completes its transverse cap on release, if it was due.
        if (modeIndex == 14 && mc.thePlayer != null && hammerCounter > 0) {
            buildHammerCap();
        }
        releaseMovementKeys();
        startY = Double.NaN;
        pendingHammer = false;
    }

    private void releaseMovementKeys() {
        if (mc.gameSettings == null) return;
        mc.gameSettings.keyBindForward.pressed = false;
        mc.gameSettings.keyBindBack.pressed = false;
        mc.gameSettings.keyBindLeft.pressed = false;
        mc.gameSettings.keyBindRight.pressed = false;
        mc.gameSettings.keyBindJump.pressed = false;
        mc.gameSettings.keyBindSneak.pressed = false;
        mc.gameSettings.keyBindSprint.pressed = false;
    }

    private void setKeys(boolean forward, boolean back, boolean left, boolean right,
                         boolean jump, boolean sneak, boolean sprint) {
        mc.gameSettings.keyBindForward.pressed = forward;
        mc.gameSettings.keyBindBack.pressed = back;
        mc.gameSettings.keyBindLeft.pressed = left;
        mc.gameSettings.keyBindRight.pressed = right;
        mc.gameSettings.keyBindJump.pressed = jump;
        mc.gameSettings.keyBindSneak.pressed = sneak;
        mc.gameSettings.keyBindSprint.pressed = sprint;
    }

    private void applySafeWalk() {
        if (mc.thePlayer == null || !mc.thePlayer.onGround) return;
        boolean edge = !hasFloorAtOffset(0.0, 0.0)
            || !hasFloorAtOffset(mc.thePlayer.motionX * 1.6, mc.thePlayer.motionZ * 1.6);
        if (edge) mc.gameSettings.keyBindSneak.pressed = true;
    }

    private boolean hasFloorAtOffset(double x, double z) {
        BlockPos pos = new BlockPos(mc.thePlayer.posX + x,
            mc.thePlayer.getEntityBoundingBox().minY - 0.05,
            mc.thePlayer.posZ + z);
        return !mc.theWorld.isAirBlock(pos);
    }

    private void runMode() {
        float base = savedYaw;
        int phase = tick;
        switch (modeIndex) {
            case 0: // Speed Telly
                if (phase < 3) {
                    setKeys(true, false, false, false, false, false, true);
                } else if (phase < 5) {
                    setKeys(false, true, false, false, false, false, false);
                } else {
                    setKeys(true, false, phase % 4 < 2, false, phase % 5 == 0, false, true);
                    mc.thePlayer.rotationYaw = base + (phase < 8 ? 180.0F : 0.0F);
                }
                break;
            case 1: // Normal Telly
                setKeys(true, false, false, false, phase % 8 == 0, false, true);
                if (phase % 8 >= 2 && phase % 8 <= 4) mc.thePlayer.rotationYaw = base + 180.0F;
                else mc.thePlayer.rotationYaw = base;
                break;
            case 2: // GodBridge
                setKeys(false, true, phase % 6 < 3, false, phase % 8 == 0, false, true);
                mc.thePlayer.rotationYaw = base + 45.0F;
                break;
            case 3: // Diagonal GodBridge
                setKeys(false, true, phase % 6 < 3, phase % 6 >= 3, phase % 8 == 0, false, true);
                mc.thePlayer.rotationYaw = base + diagonalYaw(phase);
                break;
            case 4: // Moonwalk
                setKeys(false, true, phase % 6 < 3, phase % 6 >= 3, false, false, true);
                mc.thePlayer.rotationYaw = base + 162.0F;
                break;
            case 5: // ChaCha Bridge
                setKeys(true, false, phase % 4 < 2, phase % 4 >= 2, false,
                    phase % 5 == 0, true);
                mc.thePlayer.rotationYaw = base + 180.0F;
                break;
            case 6: // Breezily
                setKeys(false, true, phase % 4 < 2, phase % 4 >= 2, false, false, true);
                mc.thePlayer.rotationYaw = base + 180.0F;
                break;
            case 7: // Andromeda
                setKeys(true, false, false, false, phase % 6 == 0, false, true);
                mc.thePlayer.rotationYaw = base + 180.0F;
                if (phase % 6 == 2) placeAt(new BlockPos(mc.thePlayer.posX,
                    startY + 2.0, mc.thePlayer.posZ));
                break;
            case 8: // Derp
                setKeys(true, false, false, false, false, false, true);
                mc.thePlayer.rotationYaw = base + (phase * 45.0F);
                break;
            case 9: // Jitter
                setKeys(true, false, false, false, phase % 2 == 0, false, true);
                mc.thePlayer.rotationYaw = base + 45.0F;
                if (mc.thePlayer.posY > startY) startY = mc.thePlayer.posY;
                break;
            case 10: // One-Stack
                setKeys(false, false, false, false, true, false, false);
                mc.thePlayer.rotationYaw = base;
                break;
            case 11: // Schneller
                setKeys(true, false, false, false, false, phase % 4 == 0, true);
                mc.thePlayer.rotationYaw = base + 45.0F;
                break;
            case 12: // Witchly
                setKeys(false, true, phase % 6 < 3, phase % 6 >= 3,
                    phase % 4 == 0, false, true);
                mc.thePlayer.rotationYaw = base + 180.0F;
                break;
            case 13: // Fruit
                setKeys(true, false, phase % 4 < 2, phase % 4 >= 2, false, false, true);
                mc.thePlayer.rotationYaw = base + (phase % 2 == 0 ? 35.0F : -35.0F);
                break;
            case 14: // Inverted Hammer
                setKeys(true, false, false, false, false, false, true);
                mc.thePlayer.rotationYaw = base;
                break;
            default:
                releaseMovementKeys();
        }
    }

    private float diagonalYaw(int phase) {
        int direction = (phase / 8) % 4;
        return new float[] {45.0F, 135.0F, 225.0F, 315.0F}[direction];
    }

    private void placeBridgeBlock() {
        if (mc.thePlayer == null || mc.theWorld == null) return;
        BlockPos target = new BlockPos(
            mc.thePlayer.posX - Math.sin(Math.toRadians(mc.thePlayer.rotationYaw)) * 0.55,
            Math.floor(mc.thePlayer.getEntityBoundingBox().minY) - 1,
            mc.thePlayer.posZ + Math.cos(Math.toRadians(mc.thePlayer.rotationYaw)) * 0.55
        );
        if (modeIndex == 10) {
            target = new BlockPos(mc.thePlayer.posX,
                Math.floor(mc.thePlayer.posY) - 1, mc.thePlayer.posZ);
        }
        if (modeIndex == 9 && mc.thePlayer.posY > startY) {
            target = target.up();
        }
        if (placeAt(target)) {
            placedSinceJump++;
            if (modeIndex == 14) {
                hammerCounter++;
                if (hammerCounter >= 5) {
                    buildHammerCap();
                    hammerCounter = 0;
                }
            }
            if ((modeIndex == 2 || modeIndex == 3) && placedSinceJump >= 8) {
                mc.gameSettings.keyBindJump.pressed = true;
                placedSinceJump = 0;
            }
            if (modeIndex == 7) {
                placeAt(target.up(3));
            }
            if (modeIndex == 10 && mc.thePlayer.posY > startY + 0.5) {
                startY = mc.thePlayer.posY;
            }
        }
    }

    private boolean placeAt(BlockPos target) {
        if (mc.thePlayer == null || mc.theWorld == null) return false;
        if (!mc.theWorld.isAirBlock(target)) return false;
        ItemStack stack = mc.thePlayer.getHeldItem();
        if (stack == null || !(stack.getItem() instanceof ItemBlock)) return false;

        // Place against an adjacent solid block; this uses the normal Forge 1.8.9 controller.
        for (EnumFacing side : EnumFacing.values()) {
            BlockPos neighbor = target.offset(side);
            if (mc.theWorld.isAirBlock(neighbor)) continue;
            EnumFacing clickedFace = side.getOpposite();
            Vec3 hit = new Vec3(neighbor.getX() + 0.5 + clickedFace.getFrontOffsetX() * 0.5,
                neighbor.getY() + 0.5 + clickedFace.getFrontOffsetY() * 0.5,
                neighbor.getZ() + 0.5 + clickedFace.getFrontOffsetZ() * 0.5);
            if (mc.playerController.onPlayerRightClick(mc.thePlayer, mc.theWorld,
                    stack, neighbor, clickedFace, hit)) {
                mc.thePlayer.swingItem();
                return true;
            }
        }
        return false;
    }

    private void buildHammerCap() {
        if (mc.thePlayer == null || mc.theWorld == null || Double.isNaN(startY)) return;
        BlockPos center = new BlockPos(mc.thePlayer.posX,
            Math.floor(startY) - 1, mc.thePlayer.posZ);
        placeAt(center);
        float yaw = mc.thePlayer.rotationYaw;
        double radians = Math.toRadians(yaw);
        int dx = (int)Math.round(Math.cos(radians));
        int dz = (int)Math.round(Math.sin(radians));
        for (int i = 1; i <= 2; i++) {
            placeAt(center.add(dx * i, 0, dz * i));
            placeAt(center.add(-dx * i, 0, -dz * i));
        }
    }

    private void selectBuildingBlock() {
        if (mc.thePlayer == null) return;
        int current = mc.thePlayer.inventory.currentItem;
        ItemStack held = mc.thePlayer.inventory.getStackInSlot(current);
        if (isUsableBlock(held)) return;
        for (int i = 0; i < 9; i++) {
            if (isUsableBlock(mc.thePlayer.inventory.getStackInSlot(i))) {
                mc.thePlayer.inventory.currentItem = i;
                return;
            }
        }
    }

    private boolean isUsableBlock(ItemStack stack) {
        return stack != null && stack.stackSize > 0 && stack.getItem() instanceof ItemBlock;
    }

    private boolean tryStartFallSave() {
        if (mc.thePlayer == null || mc.theWorld == null || mc.thePlayer.onGround) return false;
        double fall = mc.thePlayer.fallDistance;
        boolean voidBelow = mc.thePlayer.posY < 8.0;
        if (fall >= 3.0F || voidBelow) {
            saveInProgress = true;
            savedYaw = mc.thePlayer.rotationYaw;
            originalSlot = mc.thePlayer.inventory.currentItem;
            return true;
        }
        return false;
    }

    private void runFallSave() {
        if (mc.thePlayer == null || mc.theWorld == null) {
            finishFallSave();
            return;
        }
        releaseMovementKeys();
        mc.gameSettings.keyBindSneak.pressed = false;

        double height = mc.thePlayer.posY - findGroundY();
        if (height <= 6.0 || mc.thePlayer.posY < 8.0) {
            int woolSlot = findBlockSlot();
            if (woolSlot >= 0) {
                mc.thePlayer.inventory.currentItem = woolSlot;
                BlockPos below = new BlockPos(mc.thePlayer.posX,
                    Math.floor(mc.thePlayer.getEntityBoundingBox().minY) - 1,
                    mc.thePlayer.posZ);
                if (placeAt(below)) {
                    mc.thePlayer.motionY = Math.max(mc.thePlayer.motionY, -0.12);
                    finishFallSave();
                    return;
                }
            }
        } else {
            int waterSlot = findWaterBucketSlot();
            if (waterSlot >= 0) {
                mc.thePlayer.inventory.currentItem = waterSlot;
                BlockPos below = new BlockPos(mc.thePlayer.posX,
                    Math.floor(mc.thePlayer.getEntityBoundingBox().minY) - 1,
                    mc.thePlayer.posZ);
                if (mc.theWorld.isAirBlock(below.down()) && mc.thePlayer.fallDistance > 5.0F) {
                    // Attempt water placement on a reachable solid face below the player.
                    placeAtWater(below);
                }
                if (savePlacedWater && mc.thePlayer.onGround) {
                    collectWater();
                    finishFallSave();
                    return;
                }
            }
        }

        if (mc.thePlayer.onGround) {
            if (savePlacedWater) collectWater();
            finishFallSave();
        } else if (mc.thePlayer.ticksExisted % 5 == 0) {
            // Keep rescue active while descending; don't re-enable ordinary bridge input.
            mc.gameSettings.keyBindJump.pressed = false;
        }
    }

    private double findGroundY() {
        if (mc.thePlayer == null || mc.theWorld == null) return 0.0;
        int x = MathHelper.floor_double(mc.thePlayer.posX);
        int z = MathHelper.floor_double(mc.thePlayer.posZ);
        for (int y = MathHelper.floor_double(mc.thePlayer.posY); y >= 0; y--) {
            if (!mc.theWorld.isAirBlock(new BlockPos(x, y, z))) return y + 1.0;
        }
        return 0.0;
    }

    private int findBlockSlot() {
        if (mc.thePlayer == null) return -1;
        for (int i = 0; i < 9; i++) {
            ItemStack stack = mc.thePlayer.inventory.getStackInSlot(i);
            if (isUsableBlock(stack)) return i;
        }
        return -1;
    }

    private int findWaterBucketSlot() {
        if (mc.thePlayer == null) return -1;
        for (int i = 0; i < 9; i++) {
            ItemStack stack = mc.thePlayer.inventory.getStackInSlot(i);
            if (stack != null && stack.getItem() == net.minecraft.init.Items.water_bucket) return i;
        }
        return -1;
    }

    private void placeAtWater(BlockPos target) {
        if (mc.thePlayer == null || mc.theWorld == null) return;
        for (EnumFacing side : EnumFacing.values()) {
            BlockPos neighbor = target.offset(side);
            if (mc.theWorld.isAirBlock(neighbor)) continue;
            Vec3 hit = new Vec3(neighbor.getX() + 0.5, neighbor.getY() + 0.5, neighbor.getZ() + 0.5);
            mc.playerController.onPlayerRightClick(mc.thePlayer, mc.theWorld,
                mc.thePlayer.getHeldItem(), neighbor, side.getOpposite(), hit);
            savePlacedWater = true;
            return;
        }
    }

    private void collectWater() {
        if (mc.thePlayer == null || mc.theWorld == null) return;
        for (int i = 0; i < 9; i++) {
            ItemStack stack = mc.thePlayer.inventory.getStackInSlot(i);
            if (stack != null && stack.getItem() == net.minecraft.init.Items.bucket) {
                mc.thePlayer.inventory.currentItem = i;
                MovingObjectPosition hit = mc.thePlayer.rayTrace(5.0, 1.0F);
                if (hit != null && hit.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK) {
                    mc.playerController.onPlayerRightClick(mc.thePlayer, mc.theWorld,
                        stack, hit.getBlockPos(), hit.sideHit, hit.hitVec);
                }
                return;
            }
        }
    }

    private void finishFallSave() {
        saveInProgress = false;
        savePlacedWater = false;
        releaseMovementKeys();
        startY = Double.NaN;
        wasHolding = false;
        if (mc.thePlayer != null && originalSlot >= 0 && originalSlot < 9) {
            // Restore only when the saved slot still contains an item.
            mc.thePlayer.inventory.currentItem = originalSlot;
        }
    }
}
