package com.minecolonies.core.quests.objectives;

import com.google.gson.JsonObject;
import com.minecolonies.api.quests.IQuestDeliveryObjective;
import com.minecolonies.api.quests.IQuestDialogueAnswer;
import com.minecolonies.api.quests.IQuestInstance;
import com.minecolonies.api.quests.IQuestObjectiveTemplate;
import com.minecolonies.api.util.InventoryUtils;
import com.minecolonies.api.util.ItemStackUtils;
import com.minecolonies.api.util.Utils;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.function.Predicate;

import static com.minecolonies.api.quests.QuestParseConstant.*;

/**
 * Delivery type objective.
 */
public class DeliveryObjectiveTemplateTemplate extends DialogueObjectiveTemplateTemplate implements IQuestDeliveryObjective
{
    /**
     * The stack to be delivered.
     */
    private final ItemStack item;

    /**
     * The quantity to be delivered.
     */
    private final int quantity;

    /**
     * Next objective to go to, on fulfillment. -1 if final objective.
     */
    private final int nextObjective;

    /**
     * Nbt mode.
     */
    private final String nbtMode;

    /**
     * The two dialogue options.
     */
    private DialogueElement readyDialogueElement;
    private DialogueElement waitingDialogueElement;

    /**
     * Create a new delivery objective,
     *
     * @param target   the target to receive the delivery.
     * @param item     the item to be delivered.
     * @param quantity the quantity to be delivered.
     * @param rewards the rewards this unlocks.
     */
    public DeliveryObjectiveTemplateTemplate(final int target, final ItemStack item, final int quantity, final int nextObjective, final List<Integer> rewards, final String nbtMode)
    {
        super(target, null, rewards);
        this.item = item;
        this.quantity = quantity;
        this.nextObjective = nextObjective;
        this.nbtMode = nbtMode;
        this.buildDialogueTrees();
    }

    private void buildDialogueTrees()
    {
        final Component ready = Component.translatableEscape("com.minecolonies.coremod.questobjectives.delivery.ready", item.getDisplayName());
        final AnswerElement ready1 = new AnswerElement(Component.translatableEscape("com.minecolonies.coremod.questobjectives.delivery.ready.give"),
                new IQuestDialogueAnswer.NextObjectiveDialogueAnswer(this.nextObjective));
        final AnswerElement ready2 = new AnswerElement(Component.translatableEscape("com.minecolonies.coremod.questobjectives.delivery.ready.later"),
                new IQuestDialogueAnswer.CloseUIDialogueAnswer());
        this.readyDialogueElement = new DialogueElement(ready, List.of(ready1, ready2));

        final Component waiting = Component.translatableEscape("com.minecolonies.coremod.questobjectives.delivery.waiting", item.getDisplayName());
        final AnswerElement waiting1 = new AnswerElement(Component.translatableEscape("com.minecolonies.coremod.questobjectives.answer.later"),
                new IQuestDialogueAnswer.CloseUIDialogueAnswer());
        final AnswerElement waiting2 = new AnswerElement(Component.translatableEscape("com.minecolonies.coremod.questobjectives.delivery.waiting.cancel"),
                new IQuestDialogueAnswer.QuestCancellationDialogueAnswer());
        this.waitingDialogueElement = new DialogueElement(waiting, List.of(waiting1, waiting2));
    }

    /**
     * Parse the dialogue objective from json.
     * @param jsonObject the json to parse it from.
     * @return a new objective object.
     */
    public static IQuestObjectiveTemplate createObjective(@NotNull final HolderLookup.Provider provider, final JsonObject jsonObject)
    {
        JsonObject details = jsonObject.getAsJsonObject(DETAILS_KEY);
        final int target = details.get(TARGET_KEY).getAsInt();
        final ItemStack item = Utils.deserializeCodecMessFromJson(ItemStack.CODEC, provider, details.get(ITEM_KEY));
        final int nextObj = details.has(NEXT_OBJ_KEY) ? details.get(NEXT_OBJ_KEY).getAsInt() : -1;
        final String nbtMode = details.has(NBT_MODE_KEY) ? details.get(NBT_MODE_KEY).getAsString() : "";
        return new DeliveryObjectiveTemplateTemplate(target, item, item.getCount(), nextObj, parseRewards(jsonObject), nbtMode);
    }

    @Override
    public boolean hasItem(final Player player, final IQuestInstance colonyQuest)
    {
        return InventoryUtils.getItemCount(new PlayerMainInvWrapper(player.getInventory()), itemStack -> ItemStackUtils.compareItemStacksIgnoreStackSize(itemStack, item, !nbtMode.equals("any"), !nbtMode.equals("any"))) >= quantity;
    }

    @Override
    public boolean tryDiscountItem(final Player player, final IQuestInstance colonyQuest)
    {
        final Predicate<ItemStack> predicate = stack -> ItemStackUtils.compareItemStacksIgnoreStackSize(stack, this.item, !nbtMode.equals("any"), !nbtMode.equals("any"));
        if (InventoryUtils.getItemCount(new PlayerMainInvWrapper(player.getInventory()), predicate) >= this.quantity)
        {
            InventoryUtils.extract(new PlayerMainInvWrapper(player.getInventory()), predicate, this.quantity);
            return true;
        }
        return false;
    }

    @Override
    public DialogueElement getDialogueTree()
    {
        return waitingDialogueElement;
    }

    @Override
    public DialogueElement getReadyDialogueTree()
    {
        return readyDialogueElement;
    }

    @Override
    public Component getProgressText(final IQuestInstance quest, final Style style)
    {
        return Component.translatableEscape("com.minecolonies.coremod.questobjectives.delivery.progress",
          0,
          quantity,
          item.getDisplayName().plainCopy().setStyle(style));
    }
}
