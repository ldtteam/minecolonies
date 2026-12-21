package com.minecolonies.core.network.messages.server.colony.building.guard;

import com.ldtteam.common.network.PlayMessageType;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.api.util.constant.Constants;
import com.minecolonies.core.colony.buildings.AbstractBuildingGuards;
import com.minecolonies.core.colony.buildings.workerbuildings.BuildingMiner;
import com.minecolonies.core.network.messages.server.AbstractBuildingServerMessage;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

/**
 * Message to set the position of the mine a guard should patrol
 */
public class GuardSetMinePosMessage extends AbstractBuildingServerMessage<BuildingMiner>
{
    public static final PlayMessageType<?> TYPE = PlayMessageType.forServer(Constants.MOD_ID, "guard_set_mine_pos", GuardSetMinePosMessage::new);

    /**
     * the position of the mine (can be null)
     */
    private BlockPos guardPos;

    /**
     * Add (true) or remove (false).
     */
    private boolean add;

    /**
     * Creates an instance of the message to set a new position
     * @param building the building to apply the position change to
     * @param guardPos the position of the mine
     */
    public GuardSetMinePosMessage(@NotNull final IBuildingView building, final BlockPos guardPos, final boolean add)
    {
        super(TYPE, building);
        this.guardPos = guardPos;
        this.add = add;
    }

    protected GuardSetMinePosMessage(final RegistryFriendlyByteBuf buf, final PlayMessageType<?> type)
    {
        super(buf, type);
        this.guardPos = buf.readBlockPos();
        this.add = buf.readBoolean();
    }

    @Override
    protected void toBytes(@NotNull final RegistryFriendlyByteBuf buf)
    {
        super.toBytes(buf);
        buf.writeBlockPos(this.guardPos);
        buf.writeBoolean(this.add);
    }

    @Override
    protected void onExecute(final IPayloadContext ctxIn, final ServerPlayer player, final IColony colony, final BuildingMiner miner)
    {
        final IBuilding building = miner.getColony().getServerBuildingManager().getBuilding(guardPos);

        int assignedGuards = 0;
        for (IBuilding otherGuards : miner.getColony().getServerBuildingManager().getBuildings().values())
        {
            if (otherGuards instanceof AbstractBuildingGuards guardBuilding && guardBuilding.getMinePos().equals(miner.getID()))
            {
                assignedGuards++;
            }
        }

        if (building instanceof AbstractBuildingGuards guardBuilding)
        {
            if (add)
            {
                if (assignedGuards < BuildingMiner.getMaxGuards(miner))
                {
                    guardBuilding.setMinePos(miner.getPosition());
                }
            }
            else
            {
                guardBuilding.setMinePos(null);
            }
        }
    }
}
