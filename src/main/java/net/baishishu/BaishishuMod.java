package net.baishishu;

import net.baishishu.config.ScrollConfig;
import net.baishishu.item.ScrollBookItem;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(BaishishuMod.MOD_ID)
public final class BaishishuMod {
    public static final String MOD_ID = "baishishu";
    public static final Logger LOG = LoggerFactory.getLogger("baishishu");

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MOD_ID);
    public static final DeferredItem<Item> SCROLL_BOOK =
            ITEMS.register("scroll_book", () -> new ScrollBookItem(new Item.Properties().stacksTo(1)));

    public BaishishuMod(IEventBus modBus, ModContainer container) {
        ITEMS.register(modBus);
        container.registerConfig(ModConfig.Type.SERVER, ScrollConfig.SPEC);
        LOG.info("百世书 加载中（mod 版本 {}）", container.getModInfo().getVersion());
    }

    @EventBusSubscriber(modid = MOD_ID, bus = EventBusSubscriber.Bus.MOD)
    public static final class Creative {
        @SubscribeEvent
        public static void addToTabs(BuildCreativeModeTabContentsEvent event) {
            var tools = net.minecraft.resources.ResourceKey.create(
                    net.minecraft.core.registries.Registries.CREATIVE_MODE_TAB,
                    net.minecraft.resources.ResourceLocation.withDefaultNamespace("tools_and_utilities"));
            if (event.getTabKey() == tools) {
                event.accept(SCROLL_BOOK);
            }
        }
    }
}
