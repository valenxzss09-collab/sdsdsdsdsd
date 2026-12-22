package com.deuses;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerScoreboard;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.joml.Vector3f;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;

/** Efeito da Espada de Hades: alvo fica vermelho, caveiras sobem e ele explode. */
public final class HadesBombs {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String TEAM = "deuses_vermelho";
    private static final int FUSE_TICKS = 15;
    private static final int SKULL_TICKS = 30;
    private static final float EXPLOSION_DAMAGE = 8.0F;
    private static final double RADIUS = 3.0D;

    private static final List<Bomb> BOMBS = new ArrayList<>();

    private HadesBombs() {}

    private static final class Bomb {
        final ServerLevel level;
        final Vec3 pos;
        final UUID owner;
        final String targetName;
        final boolean teamed;
        final List<Entity> skulls = new ArrayList<>();
        int age = 0;

        Bomb(ServerLevel level, Vec3 pos, UUID owner, String targetName, boolean teamed) {
            this.level = level;
            this.pos = pos;
            this.owner = owner;
            this.targetName = targetName;
            this.teamed = teamed;
        }
    }

    public static void start(ServerLevel level, LivingEntity target, LivingEntity attacker) {
        Vec3 pos = target.position();

        boolean teamed = false;
        if (!(target instanceof Player)) {
            ServerScoreboard sb = level.getServer().getScoreboard();
            var team = sb.getPlayerTeam(TEAM);
            if (team == null) {
                team = sb.addPlayerTeam(TEAM);
                team.setColor(ChatFormatting.RED);
            }
            if (target.getTeam() == null) {
                sb.addPlayerToTeam(target.getScoreboardName(), team);
                teamed = true;
            }
        }
        target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 40, 0, false, false));
        dust(level, pos.add(0, 1, 0), 60, 0.4, 0.8, 0.4, 2.0F);

        Bomb bomb = new Bomb(level, pos, attacker.getUUID(), target.getScoreboardName(), teamed);
        double[][] offsets = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        String[] types = {"skeleton_skull", "wither_skeleton_skull", "skeleton_skull", "wither_skeleton_skull"};
        for (int i = 0; i < 4; i++) {
            Entity skull = spawnSkull(level, pos.add(offsets[i][0], 1, offsets[i][1]), types[i]);
            if (skull != null) {
                bomb.skulls.add(skull);
            }
        }
        BOMBS.add(bomb);
    }

    private static Entity spawnSkull(ServerLevel level, Vec3 p, String item) {
        try {
            CompoundTag tag = TagParser.parseTag("{id:\"minecraft:item_display\",item:{id:\"minecraft:" + item
                    + "\",count:1},billboard:\"vertical\",brightness:{block:15,sky:15}}");
            Entity e = EntityType.loadEntityRecursive(tag, level, x -> x);
            if (e != null) {
                e.moveTo(p.x, p.y, p.z);
                level.addFreshEntity(e);
                return e;
            }
        } catch (Exception ex) {
            LOGGER.warn("Nao consegui criar a caveira", ex);
        }
        return null;
    }

    private static void dust(ServerLevel level, Vec3 p, int count, double dx, double dy, double dz, float scale) {
        level.sendParticles(new DustParticleOptions(new Vector3f(1.0F, 0.0F, 0.1F), scale),
                p.x, p.y, p.z, count, dx, dy, dz, 0.0D);
    }

    private static void command(ServerLevel level, Vec3 pos, String cmd) {
        MinecraftServer server = level.getServer();
        CommandSourceStack source = server.createCommandSourceStack()
                .withLevel(level).withPosition(pos).withSuppressedOutput();
        server.getCommands().performPrefixedCommand(source, cmd);
    }

    private static void explode(Bomb b) {
        ServerLevel level = b.level;
        Vec3 c = b.pos.add(0, 1, 0);
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, c.x, c.y, c.z, 1, 0, 0, 0, 0);
        level.sendParticles(ParticleTypes.SOUL, c.x, c.y, c.z, 40, 1, 1, 1, 0.1);
        command(level, c, "playsound minecraft:entity.generic.explode player @a ~ ~ ~ 1 0.8");
        command(level, c, "playsound minecraft:entity.wither.hurt player @a ~ ~ ~ 0.7 0.6");

        Entity owner = level.getEntity(b.owner);
        DamageSource source = level.damageSources().explosion(owner, owner);
        AABB box = new AABB(b.pos, b.pos).inflate(RADIUS + 1);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box,
                x -> x != owner && x.position().distanceTo(b.pos) <= RADIUS + 0.5)) {
            e.hurt(source, EXPLOSION_DAMAGE);
        }
    }

    private static void finish(Bomb b) {
        for (Entity s : b.skulls) {
            s.discard();
        }
        if (b.teamed) {
            ServerScoreboard sb = b.level.getServer().getScoreboard();
            var team = sb.getPlayerTeam(TEAM);
            if (team != null && sb.getPlayersTeam(b.targetName) == team) {
                sb.removePlayerFromTeam(b.targetName, team);
            }
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (BOMBS.isEmpty()) {
            return;
        }
        Iterator<Bomb> it = BOMBS.iterator();
        while (it.hasNext()) {
            Bomb b = it.next();
            b.age++;
            for (Entity s : b.skulls) {
                if (!s.isRemoved()) {
                    s.setPos(s.getX(), s.getY() + 0.06D, s.getZ());
                }
            }
            dust(b.level, b.pos.add(0, 1, 0), 8, 0.3, 0.6, 0.3, 1.5F);
            if (b.age == FUSE_TICKS) {
                explode(b);
            }
            if (b.age >= SKULL_TICKS) {
                finish(b);
                it.remove();
            }
        }
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        for (Bomb b : BOMBS) {
            finish(b);
        }
        BOMBS.clear();
    }
}
