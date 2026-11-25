package net.baishishu.item;

import net.baishishu.core.ScrollService;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** 百世书物品：只负责打开界面，进度绑定在玩家 UUID 上。 */
public class ScrollBookItem extends Item {
    public ScrollBookItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer sp) {
            ScrollService.scroll(sp);
            ScrollService.sendOpen(sp);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }
}
