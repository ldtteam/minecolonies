package com.minecolonies.api.crafting;

import com.google.gson.JsonObject;
import com.minecolonies.api.util.ItemStackUtils;
import com.minecolonies.api.util.Utils;
import com.minecolonies.core.util.GsonHelper;
import it.unimi.dsi.fastutil.objects.Object2IntLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.*;
import java.util.function.Predicate;

import static com.minecolonies.api.util.constant.NbtTagConstants.*;

/**
 * Used to store an stack with various informations to compare items later on.
 */
public class ItemStorage
{
    /**
     * The stack to store.
     */
    private final ItemStack stack;

    /**
     * Set this to ignore the damage value in comparisons.
     */
    protected final boolean shouldIgnoreDamageValue;

    /**
     * Set this to ignore the damage value in comparisons.
     */
    protected final boolean shouldIgnoreNBTValue;

    /**
     * Amount of the storage.
     */
    private int amount;

    /**
     * Creates an instance of the storage.
     *
     * @param stack             the stack.
     * @param amount            the amount.
     * @param ignoreDamageValue should the damage value be ignored?
     */
    public ItemStorage(@NotNull final ItemStack stack, final int amount, final boolean ignoreDamageValue)
    {
        this.stack = stack;
        this.shouldIgnoreDamageValue = ignoreDamageValue;
        this.shouldIgnoreNBTValue = ignoreDamageValue;
        this.amount = amount;
    }

    /**
     * Creates an instance of the storage.
     *
     * @param stack             the stack.
     * @param amount            the amount.
     * @param ignoreDamageValue should the damage value be ignored?
     * @param ignoreNBTValue    should the nbt value be ignored?
     */
    public ItemStorage(@NotNull final ItemStack stack, final int amount, final boolean ignoreDamageValue, final boolean ignoreNBTValue)
    {
        this.stack = stack;
        this.shouldIgnoreDamageValue = ignoreDamageValue;
        this.shouldIgnoreNBTValue = ignoreNBTValue;
        this.amount = amount;
    }

    /**
     * Creates an instance of the storage.
     *
     * @param stack             the stack.
     * @param amount            the amount.
     */
    public ItemStorage(@NotNull final ItemStack stack, final int amount)
    {
        this(stack, amount, false, false);
    }

    /**
     * Creates an instance of the storage.
     *
     * @param stack                the stack.
     * @param ignoreDamageValue    should the damage value be ignored?
     * @param shouldIgnoreNBTValue should the nbt value be ignored?
     */
    public ItemStorage(@NotNull final ItemStack stack, final boolean ignoreDamageValue, final boolean shouldIgnoreNBTValue)
    {
        this.stack = stack;
        this.shouldIgnoreDamageValue = ignoreDamageValue;
        this.shouldIgnoreNBTValue = shouldIgnoreNBTValue;
        this.amount = ItemStackUtils.getSize(stack);
    }

    /**
     * Creates an instance of the storage.
     *
     * @param stack             the stack.
     * @param ignoreDamageValue should the damage value be ignored?
     */
    public ItemStorage(@NotNull final ItemStack stack, final boolean ignoreDamageValue)
    {
        this.stack = stack;
        this.shouldIgnoreDamageValue = ignoreDamageValue;
        this.shouldIgnoreNBTValue = false;
        this.amount = ItemStackUtils.getSize(stack);
    }

    /**
     * Creates an instance of the storage.
     *
     * @param stack the stack.
     */
    public ItemStorage(@NotNull final ItemStack stack)
    {
        this.stack = stack;
        this.shouldIgnoreDamageValue = false;
        this.shouldIgnoreNBTValue = false;
        this.amount = ItemStackUtils.getSize(stack);
    }

    /**
     * Creates an instance of the storage.
     *
     * @param item the item.
     * @param amount the number of items.
     */
    public ItemStorage(@NotNull final Item item, final int amount)
    {
        this(item);
        this.amount = amount;
    }

    /**
     * Creates an instance of the storage.
     *
     * @param item the item.
     */
    public ItemStorage(@NotNull final Item item)
    {
        this(item.getDefaultInstance());
    }

    /**
     * Creates an instance of the storage from JSON
     * 
     * @param jObject the JSON Object to parse
     */
    public ItemStorage(@NotNull final HolderLookup.Provider provider, @NotNull JsonObject jObject)
    {
        // storage amount can be larger than is valid for ItemStack.
        this.amount = GsonHelper.getAsInt(jObject, COUNT_PROP, 1);
        if (this.amount > 1)
        {
            jObject = jObject.deepCopy();
            jObject.remove(COUNT_PROP);
        }

        if (jObject.has("id"))
        {
            this.stack = Utils.deserializeCodecMessFromJson(ItemStack.OPTIONAL_CODEC, provider, jObject);
            this.shouldIgnoreNBTValue = GsonHelper.getAsString(jObject, MATCHTYPE_PROP, "exact").equals(MATCH_NBTIGNORE);
            this.shouldIgnoreDamageValue = true;
        }
        else
        {
            this.stack = ItemStack.EMPTY;
            this.amount = 0;
            this.shouldIgnoreDamageValue = true;
            this.shouldIgnoreNBTValue = true;
        }
    }

    /**
     * Check a list for an ItemStack matching a predicate.
     *
     * @param list      the list to check.
     * @param predicate the predicate to test.
     * @return the matching stack or null if not found.
     */
    public static ItemStorage getItemStackOfListMatchingPredicate(final List<ItemStorage> list, final Predicate<ItemStack> predicate)
    {
        for (final ItemStorage stack : list)
        {
            if (predicate.test(stack.getItemStack()))
            {
                return stack;
            }
        }
        return null;
    }

    /**
     * Get the itemStack from this itemStorage.
     *
     * @return the stack.
     */
    public ItemStack getItemStack()
    {
        return stack;
    }

    /**
     * Getter for the quantity.
     *
     * @return the amount.
     */
    public int getAmount()
    {
        return this.amount;
    }

    /**
     * Setter for the quantity.
     *
     * @param amount the amount.
     */
    public void setAmount(final int amount)
    {
        this.amount = amount;
    }

    /**
     * Getter for the ignoreDamageValue.
     *
     * @return true if should ignore.
     */
    public boolean ignoreDamageValue()
    {
        return shouldIgnoreDamageValue;
    }

    /**
     * Getter for the ignoreNBT.
     *
     * @return true if should ignore.
     */
    public boolean ignoreNBT()
    {
        return shouldIgnoreNBTValue;
    }

    @Override
    public String toString()
    {
        final ItemStack stack = this.stack.copy();
        stack.setCount(this.amount);
        return stack.toString();
    }

    @Override
    public int hashCode()
    {
        //Only use the stack itself for the has, equals will handle the broader attributes
        return Objects.hash(stack.getItem());
    }

    @Override
    public boolean equals(final Object o)
    {
        if (this == o)
        {
            return true;
        }
        if (!(o instanceof final ItemStorage that))
        {
            return false;
        }

        return ItemStackUtils.compareItemStacksIgnoreStackSize(that.getItemStack(), this.getItemStack(), !(this.shouldIgnoreDamageValue || that.shouldIgnoreDamageValue), !(this.shouldIgnoreNBTValue || that.shouldIgnoreNBTValue));
    }

    /**
     * Ensure that two ItemStorage have the same comparison defintion
     * @param that the item to compare to
     * @return true if the comparisons match
     */
    public boolean matchDefinitionEquals(ItemStorage that)
    {
        return this.shouldIgnoreDamageValue == that.shouldIgnoreDamageValue 
        && this.shouldIgnoreNBTValue == that.shouldIgnoreNBTValue;
    }

    /**
     * Getter for the stack.
     *
     * @return the stack.
     */
    @NotNull
    public Item getItem()
    {
        return stack.getItem();
    }

    /**
     * Getter for the damage value.
     *
     * @return the damage value.
     */
    public int getDamageValue()
    {
        return stack.getDamageValue();
    }

    /**
     * Getter for the remaining durability value.
     *
     * @return the durability value.
     */
    public int getRemainingDurablityValue()
    {
        return stack.getMaxDamage() - stack.getDamageValue();
    }

    /**
     * Is this an empty ItemStorage
     * 
     * @return true if empty
     */
    public boolean isEmpty()
    {
        return ItemStackUtils.isEmpty(stack) || amount <= 0;
    }

    /**
     * Make a copy of the ItemStorage
     * @return a copy
     */
    public ItemStorage copy()
    {
        return new ItemStorage(stack.copy(), amount, shouldIgnoreDamageValue, shouldIgnoreNBTValue);
    }

    /**
     * Get an immutable version of this item storage
     * @return immutable wrapper
     */
    public ImmutableItemStorage toImmutable()
    {
        return new ImmutableItemStorage(this);
    }

    /**
     * Util to summarize a bunch of itemStacks into a list of itemStorages.
     * @param stacks the stacks to summarize.
     * @return the summarized storages.
     */
    public static List<ItemStorage> summarize(@NotNull final List<ItemStack> stacks)
    {
        final Object2IntLinkedOpenHashMap<ItemStorage> counts = new Object2IntLinkedOpenHashMap<>();
        for (final ItemStack stack : stacks)
        {
            if (!ItemStackUtils.isEmpty(stack))
            {
                counts.addTo(new ItemStorage(stack.copy()), stack.getCount());
            }
        }

        final List<ItemStorage> result = new ArrayList<>(counts.size());
        for (final Object2IntMap.Entry<ItemStorage> entry : counts.object2IntEntrySet())
        {
            entry.getKey().setAmount(entry.getIntValue());
            result.add(entry.getKey());
        }
        return result;
    }
}
