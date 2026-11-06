package dev.numbfede.lyricsmod;

import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/** Ricorda l'ultimo avversario colpito dal giocatore, per le parole da battaglia. Solo lato client. */
public final class CombatTracker {
    private static final long COMBAT_MS = 7000;
    private static final double MAX_DISTANCE = 24;

    private volatile int targetId = -1;
    private volatile long lastHitMs;

    public void register() {
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hitResult) -> {
            // Nel giocatore singolo l'evento arriva anche dal server integrato: conta solo quello del client.
            if (level.isClientSide() && entity instanceof LivingEntity && player == Minecraft.getInstance().player) {
                targetId = entity.getId();
                lastHitMs = System.currentTimeMillis();
            }
            return InteractionResult.PASS;
        });
    }

    /** L'avversario del combattimento in corso, oppure null. */
    public LivingEntity target(Minecraft minecraft) {
        int id = targetId;
        if (id < 0 || minecraft.level == null || minecraft.player == null) {
            return null;
        }
        if (System.currentTimeMillis() - lastHitMs > COMBAT_MS) {
            targetId = -1;
            return null;
        }
        Entity entity = minecraft.level.getEntity(id);
        if (!(entity instanceof LivingEntity living) || living.isRemoved() || !living.isAlive()
                || living.distanceTo(minecraft.player) > MAX_DISTANCE) {
            targetId = -1;
            return null;
        }
        return living;
    }

    public void clear() {
        targetId = -1;
    }
}
