package com.minecolonies.core.network.messages.server;

import com.ldtteam.common.network.AbstractServerPlayMessage;
import com.ldtteam.common.network.PlayMessageType;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.util.InventoryUtils;
import com.minecolonies.api.util.MessageUtils;
import com.minecolonies.api.util.constant.Constants;
import com.minecolonies.core.colony.Colony;
import com.minecolonies.core.network.IRangeRestrictedPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import static com.minecolonies.api.util.constant.TranslationConstants.WARNING_BUILDING_PICKUP_PLAYER_INVENTORY_FULL;

/**
 * Pickup the town hall block.
 */
public class PickUpTownhallMessage extends AbstractServerPlayMessage implements IRangeRestrictedPacket
{
    public static final PlayMessageType<?> TYPE = PlayMessageType.forServer(Constants.MOD_ID, "pickup_block", PickUpTownhallMessage::new);

    /**
     * Position the player wants to found the colony at.
     */
    BlockPos pos;

    public PickUpTownhallMessage(final RegistryFriendlyByteBuf buf, final PlayMessageType<?> type)
    {
        super(type);
        pos = buf.readBlockPos();
    }

    public PickUpTownhallMessage(final BlockPos pos)
    {
        super(TYPE);
        this.pos = pos;
    }

    @Override
    public void toBytes(final RegistryFriendlyByteBuf buf)
    {
        buf.writeBlockPos(pos);
    }

    @Override
    protected void onExecute(final IPayloadContext ctxIn, final ServerPlayer sender)
    {
        if (sender == null)
        {
            return;
        }
        final Level world = sender.level();

        if (IColonyManager.getInstance().getColonyByPosFromWorld(world, pos) instanceof Colony)
        {
            return;
        }

        if (world.getBlockState(pos).getBlock() != ModBlocks.blockHutTownHall || !isInRange(sender.blockPosition(), pos))
        {
            return;
        }

        final ItemStack stack = new ItemStack(ModBlocks.blockHutTownHall, 1);
        if (InventoryUtils.insert(new PlayerMainInvWrapper(sender.getInventory()), stack).isEmpty())
        {
            world.destroyBlock(pos, false);
        }
        else
        {
            MessageUtils.format(WARNING_BUILDING_PICKUP_PLAYER_INVENTORY_FULL).sendTo(sender);
        }
    }
}
