package com.minecolonies.core.entity.pathfinding;

import com.ldtteam.domumornamentum.block.decorative.FloatingCarpetBlock;
import com.ldtteam.domumornamentum.block.decorative.PanelBlock;
import com.ldtteam.domumornamentum.block.vanilla.TrapdoorBlock;
import com.minecolonies.api.blocks.decorative.AbstractBlockMinecoloniesConstructionTape;
import com.minecolonies.api.blocks.huts.AbstractBlockMinecoloniesDefault;
import com.minecolonies.api.util.ShapeUtil;
import com.minecolonies.core.entity.pathfinding.PathingOptions.DangerMode;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.shapes.VoxelShape;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Check if we can walk on a surface, drop into, or neither.
 */
public enum DangerSurfaceType
{
    WALKABLE,
    DROPABLE,
    NOT_PASSABLE;

    /**
     * Is the block solid and can be stood upon.
     *
     * @param blockState Block to check.
     * @param pos        the position.
     * @return true if the block at that location can be walked on.
     */
    @NotNull
    public static DangerSurfaceType getDangerSurfaceType(final BlockGetter world, final BlockState blockState, final BlockPos pos)
    {
        return getDangerSurfaceType(world, blockState, pos, null);
    }

    /**
     * Determines whether danger handling produces an immediate surface result.
     *
     * @param world world used for collision-shape evaluation
     * @param blockState state being evaluated
     * @param pos position of the state
     * @param pathingOptions applicable pathing options
     * @param dropIfEmpty whether an allowed dangerous state with no collision should be considered dropable
     * @return an immediate surface type, or null when normal evaluation should continue
     */
    @Nullable
    private static DangerSurfaceType pathAwareSurface(final BlockGetter world, final BlockState blockState, final BlockPos pos, @Nullable final PathingOptions pathingOptions, final boolean dropIfEmpty)
    {
        if (pathingOptions == null)
        {
            if (PathfindingUtils.isDangerous(blockState))
            {
                return DangerSurfaceType.NOT_PASSABLE;
            }

            return null;
        }

        if (pathingOptions.isDangerousToPath(blockState))
        {
            return DangerSurfaceType.NOT_PASSABLE;
        }

        // If lava isn't dangerous, we can walk on it...
        if (PathfindingUtils.isLavaState(blockState))
        {
            return DangerSurfaceType.WALKABLE;
        }

        // Normally dangerous, but potentially allowable due to pathing options.
        if (!pathingOptions.isDangerMode(DangerMode.DEFAULT) && PathfindingUtils.isDangerous(blockState))
        {
            if (dropIfEmpty && ShapeUtil.isEmpty(blockState.getCollisionShape(world, pos)))
            {
                return DangerSurfaceType.DROPABLE;
            }
                
            return DangerSurfaceType.WALKABLE;
        }

        return null;
    }

    /**
     * Is the block solid and can be stood upon.
     *
     * @param blockState     Block to check.
     * @param pos            the position.
     * @param pathingOptions the pathing options to consider
     * @return true if the block at that location can be walked on.
     */
    @NotNull
    public static DangerSurfaceType getDangerSurfaceType(final BlockGetter world, final BlockState blockState, final BlockPos pos, @Nullable final PathingOptions pathingOptions)
    {
        final Block block = blockState.getBlock();
        DangerSurfaceType surfaceType = pathAwareSurface(world, blockState, pos, pathingOptions, true);

        if (surfaceType != null)
        {
            return surfaceType;
        }

        if (block instanceof FenceBlock
              || block instanceof WallBlock
              || block instanceof AbstractBlockMinecoloniesDefault
              || block instanceof BambooStalkBlock
              || block instanceof BambooSaplingBlock)
        {
            return DangerSurfaceType.NOT_PASSABLE;
        }

        if (block instanceof FenceGateBlock || block instanceof DoorBlock)
        {
            return DangerSurfaceType.DROPABLE;
        }

        final VoxelShape shape = blockState.getCollisionShape(world, pos);
        final double maxShapeY = ShapeUtil.max(shape, Direction.Axis.Y);

        if (maxShapeY < 0.5)
        {
            final BlockState below = world.getBlockState(pos.below());
            surfaceType = pathAwareSurface(world, below, pos.below(), pathingOptions, false);

            if (surfaceType != null)
            {
                return surfaceType;
            }
        }

        if ((block instanceof PanelBlock || block instanceof TrapdoorBlock) && !blockState.getValue(TrapdoorBlock.OPEN))
        {
            return DangerSurfaceType.WALKABLE;
        }

        if (maxShapeY > 1.0)
        {
            return DangerSurfaceType.NOT_PASSABLE;
        }

        final FluidState fluid = world.getFluidState(pos);
        if (PathfindingUtils.isWater(world, pos, blockState, fluid))
        {
            return DangerSurfaceType.WALKABLE;
        }

        if (block instanceof AbstractBlockMinecoloniesConstructionTape || block instanceof SignBlock || block instanceof VineBlock)
        {
            return DangerSurfaceType.DROPABLE;
        }

        if ((blockState.getBlock().hasCollision && ShapeUtil.max(shape, Direction.Axis.X) - ShapeUtil.min(shape, Direction.Axis.X) >= 0.85
               && (ShapeUtil.max(shape, Direction.Axis.Z) - ShapeUtil.min(shape, Direction.Axis.Z)) >= 0.85)
              || (blockState.getBlock() == Blocks.SNOW && blockState.getValue(SnowLayerBlock.LAYERS) > 1)
              || block instanceof FloatingCarpetBlock
              || block instanceof CarpetBlock
              || block instanceof WaterlilyBlock)
        {
            return DangerSurfaceType.WALKABLE;
        }

        return DangerSurfaceType.DROPABLE;
    }
}
