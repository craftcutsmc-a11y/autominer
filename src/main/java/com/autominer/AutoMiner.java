package com.autominer;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import org.lwjgl.glfw.GLFW;

import java.util.Set;

public class AutoMiner implements ClientModInitializer {
    private static final Set<Block> TARGETS = Set.of(
            Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE,
            Blocks.EMERALD_ORE, Blocks.DEEPSLATE_EMERALD_ORE,
            Blocks.ANCIENT_DEBRIS);

    private KeyMapping toggle;
    private boolean enabled;
    private boolean mining;
    private float savedYaw, savedPitch;

    @Override
    public void onInitializeClient() {
        toggle = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.autominer.toggle", InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_G, KeyMapping.Category.MISC));
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private void tick(Minecraft client) {
        while (toggle.consumeClick()) {
            enabled = !enabled;
            if (!enabled) stop(client);
        }
        if (!enabled) return;

        LocalPlayer player = client.player;
        // Stop if you leave the world or die
        if (player == null || client.level == null || !player.isAlive()) {
            enabled = false;
            stop(client);
            return;
        }
        // Pause while a menu or chat is open
        if (!client.mouseHandler.isMouseGrabbed()) return;

        client.options.keyShift.setDown(true);
        Vec3 aim = findOre(client, player);

        if (aim == null) {
            client.options.keyAttack.setDown(false);
            if (mining) {
                // Face the original walking direction again
                player.setYRot(savedYaw);
                player.setXRot(savedPitch);
                mining = false;
            }
            client.options.keyUp.setDown(true);
            return;
        }

        if (!mining) {
            savedYaw = player.getYRot();
            savedPitch = player.getXRot();
            mining = true;
        }
        client.options.keyUp.setDown(false);
        lookAt(player, aim);

        // Only attack once the crosshair is really on a target ore
        boolean onOre = client.hitResult instanceof BlockHitResult hit
                && hit.getType() == HitResult.Type.BLOCK
                && TARGETS.contains(client.level.getBlockState(hit.getBlockPos()).getBlock());
        client.options.keyAttack.setDown(onOre);
    }

    /** Returns a visible point on the nearest target ore in reach, or null. */
    private Vec3 findOre(Minecraft client, LocalPlayer player) {
        Vec3 eye = player.getEyePosition();
        double reach = player.blockInteractionRange();
        int r = (int) Math.ceil(reach);
        BlockPos origin = BlockPos.containing(eye);
        Vec3 best = null;
        double bestDist = reach * reach;

        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-r, -r, -r), origin.offset(r, r, r))) {
            if (!TARGETS.contains(client.level.getBlockState(pos).getBlock())) continue;
            for (Direction side : Direction.values()) {
                Vec3 point = Vec3.atCenterOf(pos).add(
                        side.getStepX() * 0.49, side.getStepY() * 0.49, side.getStepZ() * 0.49);
                double dist = eye.distanceToSqr(point);
                if (dist >= bestDist) continue;
                // No mining through walls
                BlockHitResult hit = client.level.clip(new ClipContext(
                        eye, point, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
                if (hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(pos)) {
                    best = point;
                    bestDist = dist;
                }
            }
        }
        return best;
    }

    private void lookAt(LocalPlayer player, Vec3 target) {
        Vec3 d = target.subtract(player.getEyePosition());
        double flat = Math.sqrt(d.x * d.x + d.z * d.z);
        player.setYRot((float) Math.toDegrees(Math.atan2(d.z, d.x)) - 90f);
        player.setXRot((float) -Math.toDegrees(Math.atan2(d.y, flat)));
    }

    private void stop(Minecraft client) {
        client.options.keyUp.setDown(false);
        client.options.keyShift.setDown(false);
        client.options.keyAttack.setDown(false);
        mining = false;
    }
}
