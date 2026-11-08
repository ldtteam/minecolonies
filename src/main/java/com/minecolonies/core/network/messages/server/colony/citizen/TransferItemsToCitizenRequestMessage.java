package com.minecolonies.core.network.messages.server.colony.citizen;

import com.ldtteam.common.network.PlayMessageType;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.ICitizenDataView;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.requestsystem.StandardFactoryController;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import com.minecolonies.api.util.InventoryUtils;
import com.minecolonies.api.util.ItemStackUtils;
import com.minecolonies.api.util.Log;
import com.minecolonies.api.util.Utils;
import com.minecolonies.api.util.constant.Constants;
import com.minecolonies.core.MineColonies;
import com.minecolonies.core.network.messages.server.AbstractColonyServerMessage;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

import java.util.Optional;

/**
 * Transfer some items from the player inventory to the Workers's Inventory.
 */
public class TransferItemsToCitizenRequestMessage extends AbstractColonyServerMessage
{
    public static final PlayMessageType<?> TYPE = PlayMessageType.forServer(Constants.MOD_ID, "transfer_items_to_citizen_request", TransferItemsToCitizenRequestMessage::new);

    /**
     * The id of the building.
     */
    private final int citizenId;

    /**
     * How many item need to be transfer from the player inventory to the building chest.
     */
    private final ItemStack itemStack;

    /**
     * How many item need to be transfer from the player inventory to the building chest.
     */
    private final int quantity;

    /**
     * The requestId
     */
    private IToken<?> token;

    /**
     * Creates a Transfer Items request
     *
     * @param citizenDataView Citizen of the request.
     * @param itemStack       to be take from the player for the building
     * @param quantity        of item needed to be transfered
     * @param colony          the colony of the network message
     */
    public TransferItemsToCitizenRequestMessage(
        final IColony colony,
        @NotNull final ICitizenDataView citizenDataView,
        final ItemStack itemStack,
        final int quantity,
        final IToken<?> requestId)
    {
        super(TYPE, colony);
        this.citizenId = citizenDataView.getId();
        this.itemStack = itemStack;
        this.quantity = quantity;
        this.token = requestId;
    }

    protected TransferItemsToCitizenRequestMessage(final RegistryFriendlyByteBuf buf, final PlayMessageType<?> type)
    {
        super(buf, type);
        citizenId = buf.readInt();
        itemStack = Utils.deserializeCodecMess(buf);
        quantity = buf.readInt();
        token = StandardFactoryController.getInstance().deserialize(buf);
    }

    @Override
    protected void toBytes(@NotNull final RegistryFriendlyByteBuf buf)
    {
        super.toBytes(buf);
        buf.writeInt(citizenId);
        Utils.serializeCodecMess(buf, itemStack);
        buf.writeInt(quantity);
        StandardFactoryController.getInstance().serialize(buf, token);
    }

    @Override
    protected void onExecute(final IPayloadContext ctxIn, final ServerPlayer player, final IColony colony)
    {
        final ICitizenData citizenData = colony.getCitizenManager().getCivilian(citizenId);
        if (citizenData == null)
        {
            Log.getLogger().warn("TransferItemsRequestMessage citizenData is null");
            return;
        }

        final Optional<AbstractEntityCitizen> optionalEntityCitizen = citizenData.getEntity();
        if (!optionalEntityCitizen.isPresent())
        {
            Log.getLogger().warn("TransferItemsRequestMessage entity citizen is null");
            return;
        }

        final boolean isCreative = player.isCreative();
        if (quantity <= 0 && !isCreative)
        {
            Log.getLogger().warn("TransferItemsRequestMessage quantity below 0");
            return;
        }

        itemStack.setCount(quantity);

        final AbstractEntityCitizen citizen = optionalEntityCitizen.get();
        if (!player.isCreative())
        {
            final int remainder = InventoryUtils.transferXOfFirstSlotInItemHandlerWithIntoNextFreeSlotInItemHandlerWithResult(new InvWrapper(player.getInventory()),
                stack -> ItemStackUtils.compareItemStacksIgnoreStackSize(stack, itemStack),
                quantity,
                citizen.getInventoryCitizen());
            if (remainder > 0)
            {
                player.displayClientMessage(Component.translatable("com.minecolonies.coremod.citizeninvfull"), true);
            }
        }
        else
        {
            InventoryUtils.addItemStackToItemHandler(citizen.getInventoryCitizen(), itemStack);
        }

        if (token != null)
        {
            colony.getRequestManager().overruleRequest(token, itemStack);
        }
    }
}
