package com.superheroes;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.commands.Commands;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.monster.Pillager;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** Estado de Zatanna: heroe activo, maestria, minijuego, silencio y vuelo. */
public final class Zatanna {
    private static final DeferredRegister<MobEffect> EFFECTS =
            DeferredRegister.create(Registries.MOB_EFFECT, Superheroes.MODID);
    private static final DeferredRegister<AttachmentType<?>> DATA =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Superheroes.MODID);

    public static final DeferredHolder<MobEffect, MobEffect> SILENCE = EFFECTS.register("silencio",
            () -> new MobEffect(MobEffectCategory.HARMFUL, 0x552266) {});

    private static final DeferredHolder<AttachmentType<?>, AttachmentType<CompoundTag>> ZATANNA =
            DATA.register("zatanna", () -> AttachmentType.builder(() -> new CompoundTag())
                    .serialize(CompoundTag.CODEC).copyOnDeath().build());

    private static final ResourceLocation FLY =
            ResourceLocation.fromNamespaceAndPath(Superheroes.MODID, "fly");
    private static final int TIME_LIMIT = 20 * 6;      // 6 segundos para escribir
    private static final int FAIL_COOLDOWN = 20 * 8;

    private record Pending(Spell spell, String keys, int deadline) {}

    private static final Map<UUID, Pending> PENDING = new HashMap<>();
    private static final Map<UUID, Integer> COOLDOWN = new HashMap<>();

    public static void register(IEventBus modBus) {
        EFFECTS.register(modBus);
        Extras.register(modBus);
        DATA.register(modBus);

        modBus.addListener((RegisterPayloadHandlersEvent event) -> {
            var registrar = event.registrar("2");
            registrar.playToServer(ActionPayload.TYPE, ActionPayload.CODEC, (p, context) -> {
                if (context.player() instanceof ServerPlayer player) onAction(player, p.action(), p.data());
            });
            registrar.playToClient(UiPayload.TYPE, UiPayload.CODEC,
                    (p, context) -> ZatannaClient.receive(p));
        });

        NeoForge.EVENT_BUS.addListener(Zatanna::onCommands);
        NeoForge.EVENT_BUS.addListener(Zatanna::onTick);
        NeoForge.EVENT_BUS.addListener(Zatanna::onDamage);
        NeoForge.EVENT_BUS.addListener(SpellEffects::onServerTick);
        NeoForge.EVENT_BUS.addListener(SpellEffects::onServerStopping);
    }

    private static void onCommands(RegisterCommandsEvent event) {
        var root = Commands.literal("heroe").requires(source -> source.hasPermission(2));
        for (String name : new String[] {"zatanna", "project", "ninguno"}) {
            root.then(Commands.literal(name).executes(c -> {
                setClass(c.getSource().getPlayerOrException(),
                        name.equals("zatanna") ? "magi" : name.equals("project") ? "project" : "");
                return 1;
            }));
        }
        event.getDispatcher().register(root);
    }

    public static String heroClass(ServerPlayer player) {
        return tag(player).getString("clase");
    }

    public static CompoundTag tag(ServerPlayer player) {
        return player.getData(ZATANNA.get());
    }

    public static void setClass(ServerPlayer player, String name) {
        tag(player).putString("clase", name);
        removeFlight(player);
        say(player, name.equals("magi") ? "Eres Homo Magi. Z: hechizos, C: lanzar, agachado + B: meditar"
                : name.equals("project") ? "Eres Project. R, G, V y X: ráfagas" : "Ya no tienes clase");
    }

    private static boolean active(ServerPlayer player) {
        return heroClass(player).equals("magi");
    }

    static boolean hasHat(ServerPlayer player) {
        return player.getItemBySlot(EquipmentSlot.HEAD).is(Extras.HAT.get());
    }

    private static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        if (active(player) && !player.hasEffect(Extras.INCAPACITY)) {
            AttributeInstance flight = player.getAttribute(NeoForgeMod.CREATIVE_FLIGHT);
            if (flight != null && !flight.hasModifier(FLY)) {
                flight.addTransientModifier(new AttributeModifier(FLY, 1.0, AttributeModifier.Operation.ADD_VALUE));
            }
        }

        Pending pending = PENDING.get(player.getUUID());
        if (pending != null && now(player) > pending.deadline()) {
            PENDING.remove(player.getUUID());
            fail(player, pending.spell());
        }
    }

    static void removeFlight(ServerPlayer player) {
        AttributeInstance flight = player.getAttribute(NeoForgeMod.CREATIVE_FLIGHT);
        if (flight != null) flight.removeModifier(FLY);
        if (!player.isCreative() && !player.isSpectator()) {
            player.getAbilities().flying = false;
            player.onUpdateAbilities();
        }
    }

    /** Los saqueadores tienen 15% de probabilidad de silenciarte al herirte. */
    private static void onDamage(LivingDamageEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player
                && event.getSource().getEntity() instanceof Pillager
                && active(player) && player.getRandom().nextFloat() < 0.15F) {
            player.addEffect(new MobEffectInstance(SILENCE, 20 * 8));
            say(player, "¡Te han silenciado!");
        }
    }

    private static void onAction(ServerPlayer player, String action, String data) {
        if (!active(player) || !player.isAlive() || player.isSpectator()) return;
        if (player.hasEffect(Extras.POSSESSED)) return;
        CompoundTag tag = player.getData(ZATANNA.get());
        UUID id = player.getUUID();

        switch (action) {
            case "menu" -> {
                StringBuilder out = new StringBuilder();
                for (Spell s : Spell.values()) out.append(Spell.level(tag.getInt(s.name()))).append(',');
                PacketDistributor.sendToPlayer(player, new UiPayload("menu", out.toString()));
            }
            case "select" -> {
                for (Spell s : Spell.values()) {
                    if (s.name().equals(data)) {
                        tag.putString("elegido", data);
                        say(player, "Hechizo elegido: " + s.word);
                    }
                }
            }
            case "cast" -> {
                player.removeEffect(Extras.MEDITATING);
                startCast(player, tag);
            }
            case "meditate" -> Extras.toggleMeditation(player);
            case "result" -> {
                Pending pending = PENDING.remove(id);
                if (pending == null) return;
                if (player.hasEffect(SILENCE)) say(player, "Estás silenciada");
                else if (pending.keys().equals(data)) succeed(player, pending.spell());
                else fail(player, pending.spell());
            }
            default -> { }
        }
    }

    private static void startCast(ServerPlayer player, CompoundTag tag) {
        UUID id = player.getUUID();
        if (PENDING.containsKey(id)) return;
        if (player.hasEffect(SILENCE)) {
            say(player, "Estás silenciada");
            return;
        }
        int wait = COOLDOWN.getOrDefault(id, 0) - now(player);
        if (wait > 0) {
            say(player, "Espera " + (wait / 20 + 1) + " s");
            return;
        }
        Spell spell = Spell.ERIF;
        for (Spell s : Spell.values()) if (s.name().equals(tag.getString("elegido"))) spell = s;

        int length = Spell.keys(Spell.level(tag.getInt(spell.name())));
        // El sombrero potencia: una letra menos
        if (length > 0 && hasHat(player)) length--;
        if (length == 0) {
            succeed(player, spell);
            return;
        }
        String alphabet = "QWERTYUIOPASDFGHJKLZXCVBNM";
        StringBuilder keys = new StringBuilder();
        for (int i = 0; i < length; i++) {
            keys.append(alphabet.charAt(player.getRandom().nextInt(alphabet.length())));
        }
        PENDING.put(id, new Pending(spell, keys.toString(), now(player) + TIME_LIMIT + 10));
        PacketDistributor.sendToPlayer(player, new UiPayload("game", spell.word + "," + keys));
    }

    private static void succeed(ServerPlayer player, Spell spell) {
        boolean boost = tag(player).getBoolean("potenciado");
        tag(player).remove("potenciado");
        int points = SpellEffects.cast(player, spell, boost);
        // Enfriamiento corto tras un exito (la barrera tiene uno largo)
        COOLDOWN.put(player.getUUID(), now(player) + (spell == Spell.REIRRAB ? 20 * 30 : 20 * 2) / (hasHat(player) ? 2 : 1));
        if (points == 0) {
            say(player, spell.word + " no tuvo efecto");
            return;
        }
        CompoundTag tag = player.getData(ZATANNA.get());
        int before = Spell.level(tag.getInt(spell.name()));
        tag.putInt(spell.name(), tag.getInt(spell.name()) + points);
        int after = Spell.level(tag.getInt(spell.name()));
        say(player, after > before ? "¡" + spell.title + " subió a maestría " + after + "!" : "¡" + spell.word);
    }

    private static void fail(ServerPlayer player, Spell spell) {
        COOLDOWN.put(player.getUUID(), now(player) + FAIL_COOLDOWN);
        switch (player.getRandom().nextInt(3)) {
            case 0 -> say(player, "El hechizo falló");
            case 1 -> {
                Spell other = Spell.values()[(spell.ordinal() + 1 + player.getRandom().nextInt(Spell.values().length - 1))
                        % Spell.values().length];
                SpellEffects.cast(player, other, false);
                say(player, "¡Salió otro hechizo: " + other.word);
            }
            default -> {
                player.hurt(player.damageSources().magic(), 4.0F);
                say(player, "¡El hechizo se volvió contra ti!");
            }
        }
    }

    private static int now(ServerPlayer player) {
        return player.server.getTickCount();
    }

    private static void say(ServerPlayer player, String text) {
        player.displayClientMessage(Component.literal(text), true);
    }
}
