package com.superheroes;

import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(Superheroes.MODID)
public class Superheroes {
    public static final String MODID = "superheroes";

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    public static final DeferredItem<VisorItem> VISOR =
            ITEMS.registerItem("visor_ciclope", VisorItem::new, new Item.Properties().stacksTo(1));

    public Superheroes(IEventBus modBus) {
        ITEMS.register(modBus);

        modBus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey() == CreativeModeTabs.COMBAT) {
                event.accept(VISOR.get());
            }
        });

        modBus.addListener((RegisterPayloadHandlersEvent event) ->
                event.registrar("1").playToServer(BeamPayload.TYPE, BeamPayload.CODEC,
                        (payload, context) -> OpticBlast.setFiring(context.player(), payload.firing())));

        NeoForge.EVENT_BUS.addListener(OpticBlast::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(OpticBlast::onLogout);
    }
}
