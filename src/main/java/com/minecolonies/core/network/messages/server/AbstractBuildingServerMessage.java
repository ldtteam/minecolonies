package com.minecolonies.core.network.messages.server;

import com.ldtteam.common.network.PlayMessageType;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.api.util.Log;
import com.minecolonies.core.network.IRangeRestrictedPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public abstract class AbstractBuildingServerMessage<T extends IBuilding> extends AbstractColonyServerMessage implements IRangeRestrictedPacket
{
    /**
     * The buildingID this message originates from
     */
    private final BlockPos buildingId;

    /**
     * Network message for executing things on buildings on the server
     *
     * @param building the building we're executing on.
     */
    public AbstractBuildingServerMessage(final PlayMessageType<?> type, final IBuildingView building)
    {
        this(type, building.getColony().getDimension(), building.getColony().getID(), building.getID());
    }

    /**
     * Network message for executing things on buildings on the server
     *
     * @param buildingId  the ID of the building we're executing on.
     * @param colonyId    the ID of the colony we're executing on.
     * @param dimensionId the ID of the dimension we're executing on.
     */
    public AbstractBuildingServerMessage(final PlayMessageType<?> type, final ResourceKey<Level> dimensionId, final int colonyId, final BlockPos buildingId)
    {
        super(type, dimensionId, colonyId);
        this.buildingId = buildingId;
    }

    protected abstract void onExecute(final IPayloadContext ctxIn, final ServerPlayer player, final IColony colony, final T building);

    @Override
    protected void toBytes(final RegistryFriendlyByteBuf buf)
    {
        super.toBytes(buf);
        buf.writeBlockPos(buildingId);
    }

    protected AbstractBuildingServerMessage(final RegistryFriendlyByteBuf buf, final PlayMessageType<?> type)
    {
        super(buf, type);
        this.buildingId = buf.readBlockPos();
    }

    @Override
    public int getMaxRange()
    {
        return 5;
    }

    @Override
    @SuppressWarnings("unchecked")
    protected final void onExecute(final IPayloadContext ctxIn, final ServerPlayer player, final IColony colony)
    {
        final IBuilding building = colony.getServerBuildingManager().getBuilding(buildingId);
        if (building == null || player == null || !isInRange(player.blockPosition(), building.getID()))
        {
            player.sendSystemMessage(Component.translatable("com.minecolonies.core.toofar").withStyle(ChatFormatting.YELLOW));
            return;
        }

        try
        {
            onExecute(ctxIn, player, colony, (T) building);
        }
        catch (ClassCastException e)
        {
            Log.getLogger().warn("onExecute called with wrong type: ", e);
        }
    }
}
