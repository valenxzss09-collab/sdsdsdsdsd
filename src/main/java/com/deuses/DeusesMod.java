package com.deuses;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.component.Unbreakable;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(DeusesMod.MODID)
public class DeusesMod {
    public static final String MODID = "deuses";

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);

    // Dano total = 1 (mao) + 25 + 4 (netherite) = 30
    public static final DeferredItem<HadesSwordItem> ESPADA_HADES = ITEMS.register("espada_hades",
            () -> new HadesSwordItem(new Item.Properties()
                    .rarity(Rarity.EPIC)
                    .fireResistant()
                    .component(DataComponents.UNBREAKABLE, new Unbreakable(true))
                    .attributes(SwordItem.createAttributes(Tiers.NETHERITE, 25, -2.4F))));

    public DeusesMod(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
        modEventBus.addListener(this::addCreative);
        NeoForge.EVENT_BUS.register(HadesBombs.class);
    }

    private void addCreative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.COMBAT) {
            event.accept(ESPADA_HADES.get());
        }
    }
}
