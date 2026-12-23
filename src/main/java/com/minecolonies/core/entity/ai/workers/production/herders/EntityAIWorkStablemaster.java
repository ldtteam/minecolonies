package com.minecolonies.core.entity.ai.workers.production.herders;

import com.google.common.reflect.TypeToken;
import com.minecolonies.api.colony.IAnimalData;
import com.minecolonies.api.colony.requestsystem.requestable.StackList;
import com.minecolonies.api.entity.ai.JobStatus;
import com.minecolonies.api.entity.ai.statemachine.AITarget;
import com.minecolonies.api.entity.ai.statemachine.states.IAIState;
import com.minecolonies.api.entity.citizen.VisibleCitizenStatus;
import com.minecolonies.api.equipment.ModEquipmentTypes;
import com.minecolonies.api.equipment.registry.EquipmentTypeEntry;
import com.minecolonies.api.items.ModTags;
import com.minecolonies.api.util.InventoryUtils;
import com.minecolonies.api.util.Log;
import com.minecolonies.api.util.StatsUtil;
import com.minecolonies.api.util.constant.Constants;
import com.minecolonies.api.util.constant.TranslationConstants;
import com.minecolonies.core.colony.buildings.modules.AnimalHerdingModule;
import com.minecolonies.core.colony.buildings.workerbuildings.BuildingStable;
import com.minecolonies.core.colony.jobs.JobStablemaster;
import com.minecolonies.core.entity.other.cavalry.CavalryHorseEntity;
import com.minecolonies.core.entity.pathfinding.navigation.EntityNavigationUtils;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.server.level.ServerLevel;

import static com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState.DECIDE;
import static com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState.HERDER_GATHER_MOUNTS;
import static com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState.HERDER_TRAIN;
import static com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState.PREPARING;
import static com.minecolonies.api.util.constant.StatisticsConstants.HORSES_TRAINED;
import static com.minecolonies.api.util.constant.StatisticsConstants.MOUNTS_READIED;
import static com.minecolonies.api.util.constant.StatisticsConstants.ROUNDUPS_COMPLETED;
import static com.minecolonies.api.util.constant.StatisticsConstants.ITEM_USED;
import static com.minecolonies.core.colony.buildings.workerbuildings.BuildingStable.HerdingModule.MAINTENANCE_BATCH_SIZE;
import static com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState.HERDER_READY_FOR_COMBAT;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.jetbrains.annotations.NotNull;

public class EntityAIWorkStablemaster extends AbstractEntityAIHerder<JobStablemaster, BuildingStable>
{
    public enum MountMaintenance
    {
        FEEDING,
        READYING
    }

    protected static final double TRAINING_CHANCE = .25;
    protected static final double READY_MOUNT_FOR_COMBAT_CHANCE = .40;
    protected static final double ROUND_UP_CHANCE = .15;
    protected static final double ROUND_UP_RANGE = 30.0D;

    protected static final float BASE_COMBAT_READINESS_RECOVERY = 6.0f;
    
    protected static final int MAX_ROUNDUP_COOLDOWN = 100;
    protected int roundupCooldown = MAX_ROUNDUP_COOLDOWN;

    protected static final int MAX_TRAINING_COOLDOWN = 50;
    protected int trainingCooldown = MAX_TRAINING_COOLDOWN;

    protected AbstractHorse horseToConvert = null;
    protected CavalryHorseEntity horseToGetReady = null;
    protected AbstractHorse horseToRetrieve = null;

    protected static final int RECOVERY_SKILL_PAR = 20;

    protected List<AbstractHorse> wanderingHorses = Collections.emptyList();

    /**
     * Get horse icon
     */
    private final static VisibleCitizenStatus FIND_HORSE =
      new VisibleCitizenStatus(new ResourceLocation(Constants.MOD_ID, "textures/icons/work/stablemaster.png"), "com.minecolonies.gui.visiblestatus.stablemaster");

    /**
     * Creates the abstract part of the AI. Always use this constructor!
     *
     * @param job the job to fulfill
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public EntityAIWorkStablemaster(@NotNull final JobStablemaster job)
    {
        super(job);
        super.registerTargets(
          new AITarget(HERDER_TRAIN, this::convertMount, 10),
          new AITarget(HERDER_READY_FOR_COMBAT, this::readyMountForCombat, 10),
          new AITarget(HERDER_GATHER_MOUNTS, this::gatherMounts, 10)
        );
    }

    @Override
    public Class<BuildingStable> getExpectedBuildingClass()
    {
        return BuildingStable.class;
    }

    /**
     * Ticks the ai state.
     * <p>
     * If the current state is not gathering mounts, and there is a horse to retrieve that is leashed to the worker, then the horse is unleased.
     * This prevents the horses from being dragged to bed when the citizen sleeps...
     */
    @Override
    public void tick()
    {
        super.tick();

        if (getState() != HERDER_GATHER_MOUNTS)
        {
            if (horseToRetrieve != null) 
            {
                Entity holder = horseToRetrieve.getLeashHolder();
                if (holder != null && holder.equals(worker)) 
                {
                    horseToRetrieve.dropLeash(true, false);
                }
            }
        }
    }

    /**
     * Get the extra tools needed for this job.
     *
     * @return a list of tools or empty.
     */
    @NotNull
    public List<EquipmentTypeEntry> getExtraToolsNeeded()
    {
        final List<EquipmentTypeEntry> toolsNeeded = new ArrayList<>();
        toolsNeeded.add(ModEquipmentTypes.lead.get());
        return toolsNeeded;
    }
    
    /**
     * Ensures that we have a appropriate tool available. Will set {@code needsTool} accordingly.
     * The Lead is level-less and so we need to override this here with such that a level is not checked.
     *
     * @param toolType type of tool we check for.
     * @return false if we have the tool
     */
    public boolean checkForToolOrWeapon(@NotNull final EquipmentTypeEntry toolType)
    {
        final boolean needTool = checkForToolOrWeapon(toolType, -1);
        if (needTool)
        {
            worker.getCitizenData().setJobStatus(JobStatus.STUCK);
        }
        else
        {
            worker.getCitizenData().setJobStatus(JobStatus.WORKING);
        }
        return needTool;
    }

    /**
     * This method is called when the AI wants to breed animals. It sets the current status of the citizen to FIND_HORSE.
     * <p>
     * This status is used to display the horse icon above the citizens head.
     */
    @Override
    protected IAIState breedAnimals()
    {
        worker.getCitizenData().setVisibleStatus(FIND_HORSE);
        return super.breedAnimals();
    }

    /**
     * Whether or not the stable master should feed adults to breed children.
     *
     * @return true if so.
     */
    @Override
    protected boolean canBreedChildren()
    {
        boolean breedSetting = super.canBreedChildren();

        if (!breedSetting)
        {
            return false;
        }

        final int limit = Math.max(0, building.getBuildingLevel() * 2);
        final int current = countCurrentMounts();

        if (current >= limit)
        {
            // Stable at capacity with steeds. Don't breed new horses to train.
            return false;
        }

        return true;
    }

    /**
     * Returns the chance to butcher an animal in the list of all animals in the building.
     * <p>
     * The chance is calculated based on the number of animals in the building and the max allowed.
     * <p>
     *
     * @param allAnimals the list of all animals in the building.
     * @return the chance to butcher an animal in the list of all animals in the building.
     */
    @Override
    public double chanceToButcher(final List<? extends Animal> allAnimals)
    {
        // No butchering the cavalry steeds!
        return 0;
    }

    /**
     * Disables the generic herder feeding task for the Stablemaster.
     * Feeding is part of the readyMountForCombat logic.
     *
     * @return the decision state
     */
    @Override
    protected IAIState feedAnimal()
    {
        return DECIDE;
    }
    
    /**
     * Replenishes maintenance supplies when already at the hut and selects the next job.
     * @return the next state to go to.
     */
    @Override
    public IAIState decideWhatToDo()
    {
        if (isAtStableHut())
        {
            replenishSupplies(ModTags.feed);
            replenishSupplies(ModTags.leather);
        }

        final IAIState result = super.decideWhatToDo();
        trainingCooldown--;
        roundupCooldown--;

        if (trainingCooldown <= 0 && worker.getRandom().nextDouble() < TRAINING_CHANCE)
        {
            trainingCooldown = MAX_TRAINING_COOLDOWN;
            return HERDER_TRAIN;
        }

        if (worker.getRandom().nextDouble() < READY_MOUNT_FOR_COMBAT_CHANCE)
        {
            return HERDER_READY_FOR_COMBAT;
        }

        // Searching for unstabled horses too frequently could be a performance hit.  Throttle it.
        if (roundupCooldown <= 0 && worker.getRandom().nextDouble() < ROUND_UP_CHANCE)
        {
            roundupCooldown = MAX_ROUNDUP_COOLDOWN;
            wanderingHorses = findNearbyUnstabledHorses(ROUND_UP_RANGE);

            if (!wanderingHorses.isEmpty())
            {
                return HERDER_GATHER_MOUNTS;
            }
        }

        return result;
    }

    /**
     * Converts a normal horse into a cavalry horse. 
     * Capacity: at most (2 × building level) CavalryHorseEntity in the herded animals.
     */
    protected IAIState convertMount()
    {
        final int limit = Math.max(0, building.getBuildingLevel() * 2);

        // If we're mid-conversion, walk to the horse...
        if (horseToConvert != null && !walkToSafePos(horseToConvert.blockPosition()))
        {
            return HERDER_TRAIN;
        }

        // ... and then convert it!
        if (horseToConvert != null)
        {
            final CavalryHorseEntity cav = CavalryHorseEntity.createFromVanilla(building.getColony(), worker.level(), horseToConvert);
            if (cav == null)
            {
                Log.getLogger().warn("Stablemaster in Colony {}: Could not train candidate horse to CavalryHorseEntity", building.getColony().getID());
            }
            else
            {
                cav.getAnimalData().setHomeBuilding(building);
                worker.getCitizenExperienceHandler().addExperience(XP_PER_ACTION);
                StatsUtil.trackStat(building, HORSES_TRAINED, 1);
                incrementActionsDoneAndDecSaturation();
            }
            horseToConvert = null;
            return DECIDE;
        }

        int current = countCurrentMounts();

        if (current >= limit)
        {
            // Stable at capacity. Don't train.
            return DECIDE;
        }

        AbstractHorse firstCandidate = null;

  
        final AnimalHerdingModule module = building.getModule(AnimalHerdingModule.class);

        // Pick first convertible AbstractHorse
        final List<? extends Animal> animals = searchForAnimals(module::isCompatible);
        
        for (final Animal a : animals)
        {
            if (a instanceof CavalryHorseEntity)
            {
                continue;
            }

            // Record first good vanilla horse candidate
            if (firstCandidate == null && a instanceof AbstractHorse h)
            {
                if (h.isAlive() && !h.isBaby() && h.getPassengers().isEmpty())
                {
                    firstCandidate = h;
                }
            }
        }

        if (firstCandidate != null)
        {
            horseToConvert = firstCandidate; 
            return HERDER_TRAIN;
        }

        // No suitable horses found to train.
        return DECIDE;
    }

    /**
     * Selects the first mount that can be serviced with supplies on hand or at the hut.
     * Training requires no supplies. Retains the mount while collecting supplies and walking to it.
     * Rechecks the mount's needs each tick, prioritizing training, then feeding, then readiness.
     *
     * @return the maintenance state while traveling, or the decision state when finished or blocked.
     */
    protected IAIState readyMountForCombat()
    {
        if (horseToGetReady != null)
        {
            // Abandon the horse if it died or left the stable.
            if (!horseToGetReady.isAlive()
                || horseToGetReady.isRemoved()
                || !building.isInBuilding(horseToGetReady.blockPosition()))
            {
                horseToGetReady = null;
                return DECIDE;
            }

            final boolean training = horseToGetReady.needsHealthTraining();
            MountMaintenance task = null;
            if (!training)
            {
                // Try feeding first, but allow repairs if feed is unavailable.
                for (final MountMaintenance candidate : List.of(MountMaintenance.FEEDING, MountMaintenance.READYING))
                {
                    final boolean needsMaintenance = candidate == MountMaintenance.FEEDING
                        ? horseToGetReady.getHealth() < horseToGetReady.getMaxHealth()
                        : horseToGetReady.getCombatCooldown() > 0;

                    if (!needsMaintenance)
                    {
                        continue;
                    }

                    final TagKey<Item> tag = candidate == MountMaintenance.FEEDING ? ModTags.feed : ModTags.leather;
                    if (hasMaintenanceSupplies(tag))
                    {
                        task = candidate;
                        break;
                    }

                    if (!building.hasItem(stack -> stack.is(tag)))
                    {
                        requestMaintenanceSupplies(candidate, tag);
                        continue;
                    }

                    if (!isAtStableHut() && !walkToBuilding())
                    {
                        return HERDER_READY_FOR_COMBAT;
                    }

                    replenishSupplies(tag);
                    if (hasMaintenanceSupplies(tag))
                    {
                        replenishSupplies(candidate == MountMaintenance.FEEDING ? ModTags.leather : ModTags.feed);
                        task = candidate;
                        break;
                    }
                }

                if (task == null)
                {
                    horseToGetReady = null;
                    return DECIDE;
                }
            }

            if (!walkToSafePos(horseToGetReady.blockPosition()))
            {
                return HERDER_READY_FOR_COMBAT;
            }

            if (training)
            {
                if (horseToGetReady.applyHealthTraining())
                {
                    effectsAtHorse(horseToGetReady);
                    worker.getCitizenExperienceHandler().addExperience(XP_PER_ACTION);
                    incrementActionsDone();
                }

                horseToGetReady = null;
                return DECIDE;
            }

            if (readyMount(task, horseToGetReady))
            {
                worker.getCitizenExperienceHandler().addExperience(XP_PER_ACTION);
            }

            horseToGetReady = null;

            return DECIDE;
        }

        final List<? extends Animal> animals = searchForAnimals(animal -> animal instanceof CavalryHorseEntity);
        if (animals.isEmpty())
        {
            return DECIDE;
        }

        final boolean hasFeed = hasMaintenanceSupplies(ModTags.feed) || building.hasItem(stack -> stack.is(ModTags.feed));
        final boolean hasRepairs = hasMaintenanceSupplies(ModTags.leather) || building.hasItem(stack -> stack.is(ModTags.leather));
        boolean checkedFeedRequest = false;
        boolean checkedRepairRequest = false;

        for (final Animal a : animals)
        {
            if (a instanceof CavalryHorseEntity cav)
            {
                final boolean needsFeed = cav.getHealth() < cav.getMaxHealth();
                final boolean needsRepairs = cav.getCombatCooldown() > 0;
                if (cav.needsHealthTraining() || (needsFeed && hasFeed) || (needsRepairs && hasRepairs))
                {
                    horseToGetReady = cav;
                    return HERDER_READY_FOR_COMBAT;
                }

                // A mount waiting for supplies must not block work on later mounts.
                if (needsFeed && !checkedFeedRequest)
                {
                    requestMaintenanceSupplies(MountMaintenance.FEEDING, ModTags.feed);
                    checkedFeedRequest = true;
                }
                if (needsRepairs && !checkedRepairRequest)
                {
                    requestMaintenanceSupplies(MountMaintenance.READYING, ModTags.leather);
                    checkedRepairRequest = true;
                }
            }
        }

        // No mount can be serviced right now.
        return DECIDE;
    }

    /**
     * Is the worker in range of the hut block already?
     * @return
     */
    private boolean isAtStableHut()
    {
        final int reach = EntityNavigationUtils.BUILDING_REACH_DIST;
        return worker.blockPosition().distSqr(building.getPosition()) <= reach * reach;
    }

    /**
     * Restock on supplies from building inventory, if necessary.
     * @param tag
     */
    private void replenishSupplies(final TagKey<Item> tag)
    {
        final int carried = InventoryUtils.getItemCount(worker.getInventoryCitizen(), stack -> stack.is(tag));
        if (carried >= MAINTENANCE_BATCH_SIZE || InventoryUtils.hasItem(worker.getInventoryCitizen(), stack -> stack.is(tag) && !stack.isStackable()))
        {
            return;
        }

        // Prefer a batch of stackable supplies. Saddles and horse armor occupy a slot each.
        final int taken = building.extractInto(worker.getInventoryCitizen(), stack -> stack.is(tag) && stack.isStackable(), MAINTENANCE_BATCH_SIZE - carried);
        if (carried == 0 && taken == 0)
        {
            building.extractInto(worker.getInventoryCitizen(), stack -> stack.is(tag) && !stack.isStackable(), 1);
        }
    }

    /**
     * Verify if the worker has maintenance suppolies or not.
     * @param tag
     * @return
     */
    private boolean hasMaintenanceSupplies(final TagKey<Item> tag)
    {
        return InventoryUtils.hasItem(worker.getInventoryCitizen(), stack -> stack.is(tag));
    }

    /**
     * If needed, request maintenance supplies.
     * @param task
     * @param tag
     */
    private void requestMaintenanceSupplies(final MountMaintenance task, final TagKey<Item> tag)
    {
        if (!building.hasWorkerOpenRequestsOfType(worker.getCitizenData().getId(), TypeToken.of(StackList.class)))
        {
            final Component component = Component.translatable(task == MountMaintenance.FEEDING
                ? TranslationConstants.STABLEMASTER_NEEDED_FEEDITEMS : TranslationConstants.STABLEMASTER_NEEDED_READYITEMS);
            final StackList request = new StackList(tag, (ServerLevel) worker.getCitizenData().getColony().getWorld(), component.getString(), MAINTENANCE_BATCH_SIZE, 4, 0);
            worker.getCitizenData().createRequestAsync(request);
        }
    }

    /**
     * Performs one maintenance action at the mount using only supplies already carried by the worker.
     *
     * @param task the maintenance action to perform.
     * @param horse the mount to maintain.
     * @return true if a supply was consumed and maintenance performed.
     */
    public boolean readyMount(final MountMaintenance task, final CavalryHorseEntity horse)
    {
        final TagKey<Item> neededItem = task == MountMaintenance.FEEDING ? ModTags.feed : ModTags.leather;
        final int slotOfStack = InventoryUtils.getMatchingSlot(worker.getItemHandlerCitizen(), stack -> stack.is(neededItem));
        if (slotOfStack < 0)
        {
            return false;
        }

        ItemStack stackToUse = worker.getItemHandlerCitizen().extractItem(slotOfStack, 1, false);
        worker.setItemInHand(InteractionHand.MAIN_HAND, stackToUse);

        if (stackToUse.isEmpty())
        {
            return false;
        }

        if (task == MountMaintenance.FEEDING)
        {
            feedHorse(horse);
            StatsUtil.trackStatByStack(building, ITEM_USED, stackToUse.copy(), 1);
            stackToUse.shrink(1);
            effectsAtHorse(horse);
        }

        if (task == MountMaintenance.READYING)
        {
            if (stackToUse.getItem() == Items.LEATHER_HORSE_ARMOR)
            {
                horse.getAnimalData().setCombatCooldown(0);
                horse.getAnimalData().markDirty();
            }
            else
            {
                float recovery = BASE_COMBAT_READINESS_RECOVERY * ((float) getPrimarySkillLevel() / (float) RECOVERY_SKILL_PAR);
                horse.prepareForCombat(recovery);
            }

            StatsUtil.trackStatByStack(building, ITEM_USED, stackToUse.copy(), 1);

            stackToUse.shrink(1);
            effectsAtHorse(horse);

            if (horse.isReadyForCombat())
            {
                StatsUtil.trackStat(building, MOUNTS_READIED, 1);
            }
        }

        incrementActionsDone();
        return true;
    }

    /** 
     * Feed a horse
     * */
    public static boolean feedHorse(AbstractHorse horse)
    {
        if (horse == null || horse.level().isClientSide()) return false;

        final float healPercentage = .20F;
        final int temper = 3;
        final float maxHealth = horse.getMaxHealth();

        boolean didSomething = false;

        if (horse.getHealth() < maxHealth)
        {
            horse.heal(maxHealth * healPercentage);
            didSomething = true;
        }

        if (temper != 0)
        {
            horse.setTemper(horse.getTemper() + temper);
        }

        if (didSomething)
        {
            horse.gameEvent(GameEvent.EAT);
            horse.level().playSound(null, horse, SoundEvents.GENERIC_EAT, SoundSource.NEUTRAL, 0.8f, 1.0f);
        }
        return didSomething;
    }

    /**
     * Counts cavalry mounts currently assigned to this stable.
     *
     * @return number of {@link CavalryHorseEntity} records registered to this building.
     */
    protected int countCurrentMounts() 
    {
        List<IAnimalData> currentSteeds = building.getColony().getAnimalManager().getAnimalsOfClassByHome(CavalryHorseEntity.class, building);
        return currentSteeds.size();
    }

    /**
     * Gather a wandering horse and bring it back to the stable with a leash.
     * @return the next state to go to.
     */
    public IAIState gatherMounts()
    {
        
        if (horseToRetrieve != null)
        {
            if (!horseToRetrieve.isAlive() 
                || horseToRetrieve.isRemoved() 
                || (horseToRetrieve instanceof CavalryHorseEntity cav1 && cav1.hasCavalryRider())
                || (horseToRetrieve instanceof CavalryHorseEntity cav2 && cav2.hasReservation()))
            {
                detachHorse(horseToRetrieve);
                horseToRetrieve = null;
                return DECIDE;
            }

            for (final EquipmentTypeEntry tool : getExtraToolsNeeded())
            {
                // Verify that we still have the lead needed to gather this horse.
                if (checkForToolOrWeapon(tool))
                {
                    detachHorse(horseToRetrieve);
                    horseToRetrieve = null;
                    return PREPARING;
                }
            }

            if (worker.equals(horseToRetrieve.getLeashHolder()))
            {
                if (!walkToSafePos(building.getNextStallPosition())) 
                {
                    horseToRetrieve.clearRestriction();
                    horseToRetrieve.restrictTo(worker.blockPosition(), 3);
                    return HERDER_GATHER_MOUNTS;
                }
                
                detachHorse(horseToRetrieve);

                worker.getCitizenExperienceHandler().addExperience(XP_PER_ACTION);
                incrementActionsDoneAndDecSaturation();

                if (wanderingHorses.contains(horseToRetrieve))
                {
                    wanderingHorses.remove(horseToRetrieve);
                }

                horseToRetrieve = null;

                if (!wanderingHorses.isEmpty())
                {
                    return HERDER_GATHER_MOUNTS;
                }
                
                StatsUtil.trackStat(building, ROUNDUPS_COMPLETED, 1);

                return DECIDE;
            }

            if (!walkToSafePos(horseToRetrieve.blockPosition()))
            {
                return HERDER_GATHER_MOUNTS;
            }

            if (attachHorse(horseToRetrieve))
            {
                return HERDER_GATHER_MOUNTS;
            }
            else
            {
                return DECIDE;
            }
        }

        if (wanderingHorses.isEmpty())
        {
            return DECIDE;
        }

        horseToRetrieve = wanderingHorses.get(0);

        return HERDER_GATHER_MOUNTS;
    }


    /**
     * Plays particles and sound effects at the given horse.
     * @param horse the horse to play effects at
     */
    protected void effectsAtHorse(CavalryHorseEntity horse) 
    {
        ServerLevel level = (ServerLevel) horse.level();
        level.sendParticles(ParticleTypes.WAX_ON, horse.getX(), horse.getY() + horse.getBbHeight() * 0.7, horse.getZ(), 12, 0.3, 0.4, 0.3, 0.02);

        level.playSound(
            null,
            BlockPos.containing(horse.getX(), horse.getY(), horse.getZ()),
            SoundEvents.HORSE_EAT,
            SoundSource.PLAYERS,
            0.8f,
            1.0f
        ); 
    }

    /**
     * Attempts to attach the given horse to the worker.
     * @param horse the horse to attach
     * @return true if the horse was successfully attached, false otherwise
     */
    protected boolean attachHorse(AbstractHorse horse)
    {
        if (worker == null || horse == null) return false;

        if (!horse.isAlive() || horse.isRemoved()) return false;

        // If already leashed to this citizen, nothing to do.
        if (horse.isLeashed() && worker.equals(horse.getLeashHolder())) return true;

        // If leashed to somebody else, drop that leash first
        if (horse.isLeashed())
        {
            horse.dropLeash(true, true);
        }

        if (worker.getOffhandItem().isEmpty())
        {
            worker.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.LEAD));
        }

        horse.setLeashedTo(worker, true);
        horse.restrictTo(worker.blockPosition(), 3);

        return true;
    }

    /**
     * Detaches the given horse from the worker, removing the leash and dropping
     * the lead item if held by the worker. If the worker is holding a lead
     * item, it will be replaced with an empty hand.
     * 
     * @param horse the horse to detach
     */
    public void detachHorse(AbstractHorse horse)
    {
        if (worker == null || horse == null || horse.level().isClientSide)
        {
            return;
        }

        horse.clearRestriction();

        if (!horse.isLeashed())
        {
            return;
        } 

        horse.dropLeash(true, false);

        if (worker.getOffhandItem().is(Items.LEAD))
        {
            worker.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        }
    }

   /**
     * Finds all horses within radius blocks of the given position, but
     * outside the stable.
     *
     * @param radius the distance in which to search
     * @return List of CavalryHorseEntity found within radius
     */
   public List<AbstractHorse> findNearbyUnstabledHorses(final double radius)
   {
       // TODO: Research to increase the range of the stablemaster's round-up
       final BlockPos center = building.getPosition();
       final double r2 = radius * radius;

       // Build a cube search box once; we'll do a spherical check in the predicate.
       final double cx = center.getX() + 0.5D;
       final double cy = center.getY() + 0.5D;
       final double cz = center.getZ() + 0.5D;
       final AABB searchBox = new AABB(cx - radius, cy - radius, cz - radius, cx + radius, cy + radius, cz + radius);

       return worker.level()
           .getEntitiesOfClass(AbstractHorse.class,
               searchBox,
               horse -> !horse.isRemoved() &&
                    horse.isAlive() &&
                    !(horse instanceof CavalryHorseEntity cav
                        && (cav.hasCavalryRider() || cav.isInStable() || cav.hasReservation())
                    ) &&
                   horse.distanceToSqr(cx, cy, cz) <= r2);
   }

}
