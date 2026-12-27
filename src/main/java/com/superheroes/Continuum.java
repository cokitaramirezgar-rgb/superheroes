package com.superheroes;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Epocas, Gema del Tiempo, Chrono-Module, ecos y ritual de la brecha. */
public final class Continuum {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Superheroes.MODID);
    private static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, Superheroes.MODID);

    public static final DeferredHolder<EntityType<?>, EntityType<MindBody>> ECHO = ENTITIES.register("eco",
            () -> EntityType.Builder.of(MindBody::new, MobCategory.MISC).sized(0.6F, 1.95F).build("eco"));

    static final DeferredItem<Item> GEM = ITEMS.registerItem("gema_tiempo",
            AmuletItem::new, new Item.Properties().stacksTo(1).attributes(ItemAttributeModifiers.builder()
                    // Protege como una pechera de hierro, para no perder armadura al llevarlo
                    .add(Attributes.ARMOR, new AttributeModifier(ResourceLocation.fromNamespaceAndPath(
                            Superheroes.MODID, "amuleto"), 6, AttributeModifier.Operation.ADD_VALUE),
                            EquipmentSlotGroup.CHEST)
                    .build()));
    private static final DeferredItem<Item> MODULE = ITEMS.registerItem("chrono_module",
            Continuum::moduleItem, new Item.Properties().stacksTo(1));
    // Recursos exclusivos de cada epoca
    private static final DeferredItem<Item> FOSSIL = ITEMS.registerSimpleItem("fosil");
    private static final DeferredItem<Item> RELIC = ITEMS.registerSimpleItem("reliquia");
    private static final DeferredItem<Item> SEAL = ITEMS.registerSimpleItem("sello_real");
    private static final DeferredItem<Item> CHIP = ITEMS.registerSimpleItem("componente_futuro");

    private static final String[] GEM_MODES = {"Reversión", "Aceleración", "Detención", "Desfase"};

    private record Moment(Level level, Vec3 pos, float yaw, float health, int food) {}

    private static final class Echo {
        MindBody body;
        UUID owner;
        List<Moment> path;
        int age;
        boolean paradox;
    }
    private static final class Rift {
        ServerLevel levelA, levelB;
        Vec3 a, b;
        int ticks = 20 * 60 * 10;
    }
    private static final class Frozen {
        Mob mob;
        int ticks = 80;
    }

    private static final Map<UUID, Deque<Moment>> HISTORY = new HashMap<>();
    private static final Map<String, List<Moment>> TRAILS = new HashMap<>();
    private static final Map<UUID, Integer> OPEN = new HashMap<>();   // continuo debilitado hasta
    private static final Map<UUID, Integer> PHASE = new HashMap<>();  // fase actual del ritual
    private static final List<Echo> ECHOES = new ArrayList<>();
    private static final List<Rift> RIFTS = new ArrayList<>();
    private static final List<Frozen> FROZEN = new ArrayList<>();

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
        ENTITIES.register(modBus);
        modBus.addListener((EntityAttributeCreationEvent event) ->
                event.put(ECHO.get(), MindBody.createMobAttributes().build()));
        modBus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
                for (var item : List.of(GEM, MODULE, FOSSIL, RELIC, SEAL, CHIP)) event.accept(item.get());
            }
        });
        NeoForge.EVENT_BUS.addListener(Continuum::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(Continuum::onServerTick);
        NeoForge.EVENT_BUS.addListener(Continuum::onStopping);
        NeoForge.EVENT_BUS.addListener(Continuum::onCommands);
        NeoForge.EVENT_BUS.addListener(Continuum::onDeath);
        NeoForge.EVENT_BUS.addListener(Continuum::onBreak);
    }

    // ---------- Objetos ----------

    private static Item moduleItem(Item.Properties properties) {
        return new Item(properties) {
            @Override
            public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
                if (player instanceof ServerPlayer server) {
                    if (!Zatanna.heroClass(server).equals("chronoguard")) {
                        say(server, "Solo un Chronoguard sabe usarlo");
                    } else {
                        StringBuilder open = new StringBuilder();
                        for (Era e : Era.values()) if (unlocked(server, e)) open.append(e.name()).append(',');
                        PacketDistributor.sendToPlayer(server, new UiPayload("eras", open.toString()));
                    }
                }
                return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide());
            }
        };
    }

    private static void useGem(ServerPlayer player, boolean change) {
        boolean has = player.getItemBySlot(EquipmentSlot.CHEST).is(GEM.get())
                || player.getMainHandItem().is(GEM.get()) || player.getOffhandItem().is(GEM.get());
        if (!has || player.isSpectator()) return;
        Item gem = GEM.get();
        var tag = Zatanna.tag(player);
        int mode = tag.getInt("gema");
        if (change) {
            mode = (mode + 1) % GEM_MODES.length;
            tag.putInt("gema", mode);
            say(player, "Gema del Tiempo: " + GEM_MODES[mode]);
            return;
        }
        if (player.getCooldowns().isOnCooldown(gem)) return;
        int cooldown;
        if (mode == 0) {
            if (!revert(player)) return;
            cooldown = 20 * 45;
        } else if (mode == 1) {
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 200, 2));
            player.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 200, 1));
            cooldown = 20 * 30;
        } else if (mode == 2) {
            for (Mob mob : player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(8),
                    m -> m.isAlive() && !m.isNoAi())) {
                Frozen frozen = new Frozen();
                frozen.mob = mob;
                mob.setNoAi(true);
                mob.getPersistentData().putBoolean("sh_detenido", true);
                FROZEN.add(frozen);
            }
            cooldown = 20 * 40;
        } else {
            player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 40, 4));
            player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 40));
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 40, 3));
            cooldown = 20 * 20;
        }
        player.getCooldowns().addCooldown(gem, Skills.has(player, Skill.MAESTRIA_GEMA) ? cooldown / 2 : cooldown);
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.BEACON_POWER_SELECT,
                SoundSource.PLAYERS, 1.0F, 1.6F);
        say(player, GEM_MODES[mode]);
    }

    /** Vuelve a la posicion, salud y hambre de hace 5 segundos. El inventario no cambia. */
    static boolean revert(ServerPlayer player) {
        Deque<Moment> history = HISTORY.get(player.getUUID());
        if (history == null || history.isEmpty()) return false;
        Moment past = null;
        int skip = Math.max(0, history.size() - 20);
        for (Moment m : history) {
            if (skip-- > 0) continue;
            if (m.level() == player.level()) {
                past = m;
                break;
            }
        }
        if (past == null) return false;
        player.teleportTo(past.pos().x, past.pos().y, past.pos().z);
        player.setHealth(Math.max(1, past.health()));
        player.getFoodData().setFoodLevel(past.food());
        player.clearFire();
        player.fallDistance = 0;
        history.clear();
        return true;
    }

    // ---------- Viajes ----------

    private static boolean unlocked(ServerPlayer player, Era era) {
        var tag = Zatanna.tag(player);
        if (Skills.has(player, Skill.VIAJERO)) return true;
        return switch (era) {
            case MEDIEVAL -> tag.getBoolean("visit_PREHISTORIA") && tag.getBoolean("visit_ANTIGUEDAD");
            case FUTURO -> tag.getBoolean("visit_MEDIEVAL");
            default -> true;
        };
    }

    /** Busca la superficie en las mismas coordenadas de otra epoca. */
    static Vec3 surface(ServerLevel level, int x, int z) {
        level.getChunk(x >> 4, z >> 4);
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        if (y <= level.getMinBuildHeight() + 1) y = 70;
        BlockPos below = new BlockPos(x, y - 1, z);
        if (level.getBlockState(below).isAir() || !level.getFluidState(below).isEmpty()) {
            level.setBlock(below, Blocks.DIRT.defaultBlockState(), 3);
        }
        return new Vec3(x + 0.5, y, z + 0.5);
    }

    private static void arrive(ServerPlayer player, ServerLevel target, Vec3 spot) {
        Era from = Era.of(player.level());
        Era to = Era.of(target);
        Deque<Moment> history = HISTORY.get(player.getUUID());
        if (from != null && history != null) {
            TRAILS.put(player.getUUID() + from.name(), new ArrayList<>(history));
            history.clear();
        }
        player.teleportTo(target, spot.x, spot.y, spot.z, player.getYRot(), player.getXRot());
        player.fallDistance = 0;
        if (to == null) return;
        Zatanna.tag(player).putBoolean("visit_" + to.name(), true);
        say(player, "Has llegado a: " + to.title);
        spawnEcho(player, target, TRAILS.remove(player.getUUID() + to.name()));
    }

    /** Una version pasada que repite lo que hiciste antes de irte. */
    private static void spawnEcho(ServerPlayer player, ServerLevel level, List<Moment> path) {
        if (path == null || path.size() < 2) return;
        Echo echo = new Echo();
        echo.owner = player.getUUID();
        echo.path = path;
        echo.body = ECHO.get().create(level);
        echo.body.setOwner(echo.owner);
        Vec3 start = path.get(0).pos();
        level.getChunk(BlockPos.containing(start));
        echo.body.moveTo(start.x, start.y, start.z, path.get(0).yaw(), 0);
        level.addFreshEntity(echo.body);
        ECHOES.add(echo);
    }

    private static void travel(ServerPlayer player, Era era) {
        Era current = Era.of(player.level());
        if (current == null) say(player, "El continuo no llega desde aquí");
        else if (current == era) say(player, "Ya estás en esa época");
        else {
            ServerLevel target = player.server.getLevel(era.key());
            if (target != null) arrive(player, target, surface(target, player.getBlockX(), player.getBlockZ()));
        }
    }

    static void freeze(Mob mob, int ticks) {
        if (mob.isNoAi()) return;
        Frozen frozen = new Frozen();
        frozen.mob = mob;
        frozen.ticks = ticks;
        mob.setNoAi(true);
        mob.getPersistentData().putBoolean("sh_detenido", true);
        FROZEN.add(frozen);
    }

    /** Visita corta al pasado: a los 60 segundos regresas al punto de partida. */
    static boolean shortRift(ServerPlayer player) {
        var tag = Zatanna.tag(player);
        Era from = Era.of(player.level());
        if (from == null || tag.contains("brecha_fin")) return false;
        Era[] past = {Era.PREHISTORIA, Era.ANTIGUEDAD, Era.MEDIEVAL};
        Era to = past[player.getRandom().nextInt(past.length)];
        if (to == from) to = Era.ACTUALIDAD;
        ServerLevel target = player.server.getLevel(to.key());
        if (target == null) return false;
        tag.putString("brecha_era", from.name());
        tag.putDouble("brecha_x", player.getX());
        tag.putDouble("brecha_y", player.getY());
        tag.putDouble("brecha_z", player.getZ());
        tag.putLong("brecha_fin", player.server.overworld().getGameTime() + 1200);
        arrive(player, target, surface(target, player.getBlockX(), player.getBlockZ()));
        return true;
    }

    private static void endShortRift(ServerPlayer player) {
        var tag = Zatanna.tag(player);
        if (!tag.contains("brecha_fin")
                || player.server.overworld().getGameTime() < tag.getLong("brecha_fin")
                || Mind.inMind(player)) return;
        Era from = Era.find(tag.getString("brecha_era"));
        ServerLevel target = from == null ? null : player.server.getLevel(from.key());
        tag.remove("brecha_fin");
        if (target != null) {
            arrive(player, target, new Vec3(tag.getDouble("brecha_x"), tag.getDouble("brecha_y"),
                    tag.getDouble("brecha_z")));
        }
    }

    // ---------- Ritual ----------

    /** Devuelve true si la accion era del Continuum. */
    public static boolean onAction(ServerPlayer player, String action, String data) {
        UUID id = player.getUUID();
        if (action.equals("gem")) {
            useGem(player, data.equals("mode"));
            return true;
        }
        if (action.equals("travel")) {
            Era era = Era.find(data);
            boolean holding = player.getMainHandItem().is(MODULE.get()) || player.getOffhandItem().is(MODULE.get());
            if (era != null && holding && Zatanna.heroClass(player).equals("chronoguard") && unlocked(player, era)) {
                if (player.getCooldowns().isOnCooldown(MODULE.get())) say(player, "El módulo se está recargando");
                else {
                    player.getCooldowns().addCooldown(MODULE.get(), Skills.has(player, Skill.VIAJERO) ? 20 * 10 : 20 * 30);
                    travel(player, era);
                }
            }
            return true;
        }
        // Agachada + C con el continuo debilitado inicia el ritual
        if (action.equals("cast") && player.isShiftKeyDown() && Zatanna.heroClass(player).equals("magi")
                && OPEN.getOrDefault(id, 0) > player.server.getTickCount()) {
            if (!Extras.dark(player)) say(player, "El ritual exige Magia Oscura");
            else if (player.hasEffect(Zatanna.SILENCE)) say(player, "Estás silenciada");
            else {
                PHASE.put(id, 1);
                PacketDistributor.sendToPlayer(player, new UiPayload("ritual", "1"));
            }
            return true;
        }
        if (action.equals("ritual")) {
            Integer phase = PHASE.remove(id);
            if (phase == null) return true;
            if (!data.equals("ok") || !Extras.dark(player)) {
                say(player, phase == 1 ? "El ritual se interrumpe" : phase == 2 ? "La energía se desestabiliza"
                        : "La brecha colapsa");
            } else if (phase < 3) {
                PHASE.put(id, phase + 1);
                PacketDistributor.sendToPlayer(player, new UiPayload("ritual", String.valueOf(phase + 1)));
            } else {
                openRift(player);
            }
            return true;
        }
        return false;
    }

    private static void openRift(ServerPlayer player) {
        Era current = Era.of(player.level());
        if (current == null) {
            say(player, "La brecha no puede abrirse aquí");
            return;
        }
        // Desde otra epoca siempre lleva a la actualidad
        Era[] others = {Era.PREHISTORIA, Era.ANTIGUEDAD, Era.MEDIEVAL, Era.FUTURO};
        Era destination = current == Era.ACTUALIDAD
                ? others[player.getRandom().nextInt(others.length)] : Era.ACTUALIDAD;
        ServerLevel target = player.server.getLevel(destination.key());
        if (target == null) return;
        Rift rift = new Rift();
        rift.levelA = player.serverLevel();
        rift.a = player.position().add(player.getLookAngle().multiply(1, 0, 1).normalize().scale(3));
        rift.levelB = target;
        rift.b = surface(target, (int) Math.floor(rift.a.x), (int) Math.floor(rift.a.z));
        RIFTS.add(rift);
        OPEN.remove(player.getUUID());
        say(player, "La brecha hacia " + destination.title + " está abierta");
    }

    private static void weaken(ServerPlayer player) {
        OPEN.put(player.getUUID(), player.server.getTickCount() + 20 * 120);
        player.sendSystemMessage(Component.literal(
                "El continuo temporal se debilita... En Magia Oscura, agáchate y pulsa C (2 minutos)."));
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.PORTAL_TRIGGER,
                SoundSource.PLAYERS, 0.6F, 0.7F);
        player.serverLevel().sendParticles(ParticleTypes.REVERSE_PORTAL,
                player.getX(), player.getY() + 1, player.getZ(), 200, 3, 2, 3, 0.05);
    }

    /** Aldeas y piramides del desierto son puntos de convergencia. */
    private static boolean convergence(ServerPlayer player) {
        var manager = player.serverLevel().structureManager();
        var registry = player.serverLevel().registryAccess().registryOrThrow(Registries.STRUCTURE);
        BlockPos pos = player.blockPosition();
        for (Structure structure : manager.getAllStructuresAt(pos).keySet()) {
            var key = registry.getKey(structure);
            if (key != null && (key.getPath().startsWith("village") || key.getPath().equals("desert_pyramid"))
                    && manager.getStructureAt(pos, structure).isValid()) return true;
        }
        return false;
    }

    // ---------- Eventos ----------

    private static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.isAlive()) return;
        endShortRift(player);
        if (player.tickCount % 5 == 0) {
            Deque<Moment> history = HISTORY.computeIfAbsent(player.getUUID(), k -> new ArrayDeque<>());
            history.addLast(new Moment(player.level(), player.position(), player.getYRot(),
                    player.getHealth(), player.getFoodData().getFoodLevel()));
            if (history.size() > 40) history.removeFirst();
        }
        // Cada minuto: 3% de evento al azar, 25% en una aldea o piramide
        if (player.tickCount % 1200 == 0 && Zatanna.heroClass(player).equals("magi")
                && OPEN.getOrDefault(player.getUUID(), 0) < player.server.getTickCount()
                && player.getRandom().nextFloat() < (convergence(player) ? 0.25F : 0.03F)) {
            weaken(player);
        }
    }

    private static void onServerTick(ServerTickEvent.Post event) {
        FROZEN.removeIf(f -> {
            if (--f.ticks > 0 && f.mob.isAlive()) return false;
            thaw(f);
            return true;
        });
        ECHOES.removeIf(echo -> {
            int i = echo.age / 5;
            if (i >= echo.path.size() - 1 || !echo.body.isAlive()) {
                echo.body.discard();
                return true;
            }
            Moment a = echo.path.get(i), b = echo.path.get(i + 1);
            Vec3 p = a.pos().lerp(b.pos(), (echo.age % 5) / 5.0);
            echo.body.moveTo(p.x, p.y, p.z, a.yaw(), 0);
            echo.body.setYHeadRot(a.yaw());
            echo.body.setYBodyRot(a.yaw());
            echo.age++;
            ServerPlayer owner = event.getServer().getPlayerList().getPlayer(echo.owner);
            if (!echo.paradox && owner != null && owner.level() == echo.body.level()
                    && owner.distanceTo(echo.body) < 1.5F) {
                echo.paradox = true;
                owner.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 120));
                say(owner, "¡Paradoja temporal!");
            }
            return false;
        });
        RIFTS.removeIf(rift -> {
            draw(rift.levelA, rift.a);
            draw(rift.levelB, rift.b);
            return --rift.ticks <= 0;
        });
        for (ServerPlayer player : new ArrayList<>(event.getServer().getPlayerList().getPlayers())) {
            cross(player);
        }
    }

    /** Cruza solo al entrar en la brecha, no mientras sigas dentro. */
    private static void cross(ServerPlayer player) {
        for (Rift rift : RIFTS) {
            boolean atA = player.level() == rift.levelA && player.position().distanceTo(rift.a) < 1.2;
            boolean atB = player.level() == rift.levelB && player.position().distanceTo(rift.b) < 1.2;
            if (!atA && !atB) continue;
            if (!player.getPersistentData().getBoolean("sh_brecha")) {
                player.getPersistentData().putBoolean("sh_brecha", true);
                arrive(player, atA ? rift.levelB : rift.levelA, atA ? rift.b : rift.a);
            }
            return;
        }
        player.getPersistentData().remove("sh_brecha");
    }

    private static void draw(ServerLevel level, Vec3 c) {
        for (int i = 0; i < 4; i++) {
            double a = level.getGameTime() * 0.25 + Math.PI * i / 2;
            level.sendParticles(ParticleTypes.END_ROD, c.x + Math.cos(a) * 0.8, c.y + 1 + Math.sin(a), c.z,
                    1, 0, 0, 0, 0);
        }
        level.sendParticles(ParticleTypes.WITCH, c.x, c.y + 1, c.z, 2, 0.2, 0.5, 0.1, 0);
    }

    private static void thaw(Frozen f) {
        f.mob.setNoAi(false);
        f.mob.getPersistentData().remove("sh_detenido");
    }

    private static void onStopping(ServerStoppingEvent event) {
        FROZEN.forEach(Continuum::thaw);
        FROZEN.clear();
        ECHOES.clear();
        RIFTS.clear();
        HISTORY.clear();
        TRAILS.clear();
        OPEN.clear();
        PHASE.clear();
    }

    private static void onDeath(LivingDeathEvent event) {
        // Morir borra el historial: la Gema no sirve para deshacer una muerte
        if (event.getEntity() instanceof ServerPlayer player) {
            HISTORY.remove(player.getUUID());
            Zatanna.tag(player).remove("brecha_fin");
        }
    }

    private static void onBreak(BlockEvent.BreakEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || event.getPlayer().isCreative()) return;
        Era era = Era.of(level);
        if (era == null || era == Era.ACTUALIDAD || level.random.nextFloat() >= (event.getPlayer() instanceof ServerPlayer p
                && Skills.has(p, Skill.SAQUEO) ? 0.12F : 0.04F)) return;
        if (!event.getState().is(BlockTags.BASE_STONE_OVERWORLD) && !event.getState().is(BlockTags.SAND)) return;
        Item item = switch (era) {
            case PREHISTORIA -> FOSSIL.get();
            case ANTIGUEDAD -> RELIC.get();
            case MEDIEVAL -> SEAL.get();
            default -> CHIP.get();
        };
        Block.popResource(level, event.getPos(), new ItemStack(item));
    }

    private static void onCommands(RegisterCommandsEvent event) {
        var era = Commands.literal("era").requires(s -> s.hasPermission(2));
        for (Era e : Era.values()) {
            era.then(Commands.literal(e.name().toLowerCase()).executes(c -> {
                travel(c.getSource().getPlayerOrException(), e);
                return 1;
            }));
        }
        event.getDispatcher().register(era);
        event.getDispatcher().register(Commands.literal("ritual").requires(s -> s.hasPermission(2))
                .executes(c -> {
                    weaken(c.getSource().getPlayerOrException());
                    return 1;
                }));
    }

    private static void say(ServerPlayer player, String text) {
        player.displayClientMessage(Component.literal(text), true);
    }
}
