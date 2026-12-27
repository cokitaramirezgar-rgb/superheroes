package com.superheroes;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Pasivas y debilidades de las clases. */
public final class ClassTraits {
    private static final Map<UUID, Integer> BLOCKED = new HashMap<>();
    private static final Map<UUID, List<Integer>> RECENT = new HashMap<>();

    public static boolean blocked(ServerPlayer player) {
        return BLOCKED.getOrDefault(player.getUUID(), 0) > player.server.getTickCount();
    }

    private static void block(ServerPlayer player, int seconds, String reason) {
        BLOCKED.put(player.getUUID(), player.server.getTickCount() + seconds * 20);
        Extras.say(player, reason);
    }

    /** Debilidad de Chronoguard: 4 poderes en 8 s sobrecargan el equipo. */
    public static void used(ServerPlayer player) {
        if (!Zatanna.heroClass(player).equals("chronoguard")) return;
        int now = player.server.getTickCount();
        List<Integer> times = RECENT.computeIfAbsent(player.getUUID(), k -> new ArrayList<>());
        times.removeIf(t -> now - t > 160 || t > now);
        times.add(now);
        if (times.size() >= 4) {
            times.clear();
            block(player, 6, "¡Equipo sobrecargado!");
        }
    }

    private static boolean natural(ServerPlayer player) {
        BlockState s = player.getBlockStateOn();
        return s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.BASE_STONE_NETHER)
                || s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || s.is(Tags.Blocks.ORES);
    }

    /** Multiplicador de dano: Geokinetic depende del suelo que pisa. */
    public static float power(ServerPlayer player) {
        if (!Zatanna.heroClass(player).equals("geokinetic")) return 1.0F;
        if (!natural(player)) return 0.75F;
        return Skills.has(player, Skill.DOMINIO) ? 1.25F : 1.0F;
    }

    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.isAlive()) return;
        Special.guide(player);
        if (player.tickCount % 40 != 0) return;
        if (Skills.has(player, Skill.CANTERO)) {
            player.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 60, 0, true, false));
        }
        if (Skills.has(player, Skill.NANOBOTS)) {
            for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                    EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                var stack = player.getItemBySlot(slot);
                if (stack.isDamaged()) stack.setDamageValue(stack.getDamageValue() - 1);
            }
        }
        if (Skills.has(player, Skill.SENTIDO) && player.isShiftKeyDown()) senseOre(player);
    }

    private static void senseOre(ServerPlayer player) {
        BlockPos center = player.blockPosition();
        BlockPos best = null;
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-8, -8, -8), center.offset(8, 8, 8))) {
            if (player.level().getBlockState(pos).is(Tags.Blocks.ORES)
                    && (best == null || pos.distSqr(center) < best.distSqr(center))) {
                best = pos.immutable();
            }
        }
        if (best == null) {
            Extras.say(player, "No sientes minerales cerca");
            return;
        }
        String height = best.getY() > center.getY() ? "arriba" : best.getY() < center.getY() ? "abajo" : "a tu altura";
        Extras.say(player, player.level().getBlockState(best).getBlock().getName().getString()
                + ": x " + best.getX() + ", z " + best.getZ() + " (" + height + ")");
    }

    public static void onIncoming(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var source = event.getSource();
        switch (Zatanna.heroClass(player)) {
            // Debilidad de Aetherium: fragil ante golpes fisicos
            case "aetherium" -> {
                if (source.getDirectEntity() != null && !source.is(DamageTypes.INDIRECT_MAGIC)) {
                    event.setAmount(event.getAmount() * 1.2F);
                }
            }
            // Debilidad de Technocrat: un rayo apaga sus aparatos
            case "technocrat" -> {
                if (source.is(DamageTypes.LIGHTNING_BOLT)) block(player, 10, "¡Pulso electromagnético!");
            }
            default -> { }
        }
        if (source.is(DamageTypes.FALL) && Skills.has(player, Skill.AMORTIGUADOR)) event.setCanceled(true);
        if (Skills.has(player, Skill.PIEL) && natural(player)) event.setAmount(event.getAmount() * 0.8F);
        if (Skills.has(player, Skill.KINETICA)) {
            int charge = Zatanna.tag(player).getInt("carga") + (int) Math.ceil(event.getAmount() * 5);
            // Debilidad de Siphon: demasiada carga satura
            if (charge >= 100) {
                charge = 0;
                player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 100));
                block(player, 5, "¡Saturación de energía!");
            }
            Zatanna.tag(player).putInt("carga", charge);
        }
    }

    public static void onHit(LivingDamageEvent.Post event) {
        if (event.getSource().getDirectEntity() instanceof ServerPlayer attacker) {
            Special.onCosmicHit(attacker, event.getEntity());
        }
        if (event.getSource().getDirectEntity() instanceof ServerPlayer player
                && event.getSource().is(DamageTypes.PLAYER_ATTACK) && player.getAttackStrengthScale(0.5F) >= 0
                && Skills.has(player, Skill.TOQUE) && Skills.wait(player, Skill.TOQUE) == 0) {
            player.heal(1.0F);
            Skills.cooldown(player, Skill.TOQUE, 20);
        }
    }

    /** Guarda los tres ultimos tipos de criatura drenados. */
    public static void record(ServerPlayer player, LivingEntity target) {
        String type = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).getPath();
        List<String> traits = new ArrayList<>(List.of(Zatanna.tag(player).getString("rasgos").split(",")));
        traits.removeIf(t -> t.isEmpty() || t.equals(type));
        traits.add(type);
        if (traits.size() > 3) traits.remove(0);
        Zatanna.tag(player).putString("rasgos", String.join(",", traits));
        Extras.say(player, "Registrado: " + target.getType().getDescription().getString());
    }

    public static boolean assimilate(ServerPlayer player) {
        String stored = Zatanna.tag(player).getString("rasgos");
        if (stored.isEmpty()) return false;
        for (String type : stored.split(",")) {
            var effect = switch (type) {
                case "zombie", "husk", "drowned" -> MobEffects.DAMAGE_RESISTANCE;
                case "spider", "cave_spider" -> MobEffects.JUMP;
                case "enderman" -> MobEffects.MOVEMENT_SPEED;
                case "blaze", "magma_cube" -> MobEffects.FIRE_RESISTANCE;
                case "guardian", "elder_guardian" -> MobEffects.WATER_BREATHING;
                case "creeper" -> MobEffects.ABSORPTION;
                default -> MobEffects.DAMAGE_BOOST;
            };
            player.addEffect(new MobEffectInstance(effect, 20 * 60));
        }
        return true;
    }
}
