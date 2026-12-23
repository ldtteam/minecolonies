package com.minecolonies.core.network.messages.server.colony.building.stable;

import com.ldtteam.common.network.PlayMessageType;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.api.util.constant.Constants;
import com.minecolonies.core.colony.buildings.modules.BuildingModules;
import com.minecolonies.core.colony.buildings.modules.StablePatrolTargetsModule;
import com.minecolonies.core.colony.buildings.workerbuildings.BuildingStable;
import com.minecolonies.core.network.messages.server.AbstractBuildingServerMessage;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

/**
 * Requests a change to a Stable's selected automatic patrol targets.
 */
public class StablePatrolTargetMessage extends AbstractBuildingServerMessage<BuildingStable>
{
    public static final PlayMessageType<?> TYPE = PlayMessageType.forServer(Constants.MOD_ID, "stable_patrol_target", StablePatrolTargetMessage::new);

    /**
     * Target building position.
     */
    private final BlockPos target;

    /**
     * Desired selected state.
     */
    private final boolean selected;

    /**
     * Constructs a patrol target selection message.
     *
     * @param building the Stable view being configured.
     * @param target the target building position.
     * @param selected whether the target should be selected.
     */
    public StablePatrolTargetMessage(@NotNull final IBuildingView building, final BlockPos target, final boolean selected)
    {
        super(TYPE, building);
        this.target = target;
        this.selected = selected;
    }

    /**
     * Reads the requested target state from the network buffer.
     *
     * @param buf the source buffer.
     * @param type the registered patrol message type.
     */
    protected StablePatrolTargetMessage(@NotNull final RegistryFriendlyByteBuf buf, final PlayMessageType<?> type)
    {
        super(buf, type);
        target = buf.readBlockPos();
        selected = buf.readBoolean();
    }

    /**
     * Writes the requested target state to the network buffer.
     *
     * @param buf the destination buffer.
     */
    @Override
    protected void toBytes(@NotNull final RegistryFriendlyByteBuf buf)
    {
        super.toBytes(buf);
        buf.writeBlockPos(target);
        buf.writeBoolean(selected);
    }

    /**
     * Applies the validated selection request to the Stable module.
     *
     * @param ctxIn the network context.
     * @param player the player requesting the change.
     * @param colony the target colony.
     * @param building the Stable being configured.
     */
    @Override
    protected void onExecute(final IPayloadContext ctxIn, final ServerPlayer player, final IColony colony, final BuildingStable building)
    {
        final StablePatrolTargetsModule module = building.getModule(BuildingModules.STABLE_PATROL_TARGETS);
        final boolean changed;
        
        if (selected)
        {
            changed = module.addPatrolTarget(target);
        }
        else
        {
            changed = module.removePatrolTarget(target);
        }

        if (!changed)
        {
            // The client updates its selection optimistically. Resync the authoritative targets if the server rejects the request.
            building.markDirty();
        }
    }
}
