package com.github.postyizhan.betterquesting.questing.station;

/**
 * Platform-independent gating and dispatch half of the upstream
 * {@code TileObservationStation.updateEntity()} (BetterQuesting-master,
 * blocks/TileObservationStation.java lines 42-108).
 *
 * <p>This class answers four yes/no questions and nothing else. It holds no platform types and
 * does no work itself: scanning the six adjacent tiles, collecting the non-empty item stacks and
 * non-zero fluids, resolving the owner's shared quests and iterating the tasks are the caller's
 * responsibility. The three item/fluid flags exist precisely so the caller can answer "is there
 * anything to dispatch" without leaking {@code ItemStack} / {@code FluidStack} into this layer.</p>
 *
 * <p><b>Not modelled here, checked by the caller (as upstream does):</b></p>
 * <ul>
 *   <li><b>Player offline.</b> Upstream returns when {@code getPlayerByUUID(owner)} yields
 *       {@code null} (line 49). {@link #shouldScan} only knows that an owner is <em>recorded</em>;
 *       a station whose owner is set but who is not on the server must not be dispatched, so
 *       the caller has to resolve the player and stop when it cannot.</li>
 *   <li><b>{@code questDB == null}</b> (line 90): the caller stops before iterating.</li>
 *   <li><b>Task iteration.</b> Upstream walks {@code questDB.filterKeys(pInfo.getSharedQuests())}
 *       and then {@code quest.getTasks().getEntries()}, both in database order (lines 93-104).
 *       This class neither sorts nor flattens that order; the caller must guarantee it.</li>
 * </ul>
 */
public final class ObservationStationPump {

    /** Tick interval in world ticks, mirroring upstream {@code getTotalWorldTime() % 20} (line 46). */
    public static final long TICK_INTERVAL = 20L;

    private ObservationStationPump() {}

    /**
     * Decides whether a tick of the observation station does anything at all, reproducing the
     * first statement of upstream {@code updateEntity()} (lines 43-46):
     *
     * <pre>
     * if (this.owner == null || QuestSettings.INSTANCE.getProperty(NativeProps.EDIT_MODE)
     *     || this.worldObj == null || this.worldObj.isRemote
     *     || this.worldObj.getTotalWorldTime() % 20 != 0) return;
     * </pre>
     *
     * <p>The conditions are evaluated in upstream order: owner, edit mode, world present, server
     * side, 20-tick cadence. Any one of them failing makes the tick a no-op. Because every
     * argument is an already-evaluated boolean or long, the order has no observable effect; it is
     * kept only so the code reads like upstream.</p>
     *
     * <p><b>Time uses the plain Java {@code %} operator, as the upstream expression does.</b>
     * Negative values are deliberately <em>not</em> corrected with {@link Math#floorMod}: the
     * remainder keeps the sign of the dividend, so {@code -20 % 20 == 0} is a due tick while
     * {@code -30 % 20 == -10} is not. This class only claims to agree with the upstream
     * expression, whatever a negative world time would mean there.</p>
     *
     * <p>This is <em>not</em> the complete gate. A {@code true} result means "go on and resolve
     * the owner"; the caller still has to return when the player cannot be found (line 49). See
     * the class javadoc.</p>
     *
     * @param ownerPresent {@code owner != null}
     * @param editMode {@code QuestSettings.INSTANCE.getProperty(NativeProps.EDIT_MODE)}
     * @param worldPresent {@code worldObj != null}
     * @param clientSide {@code worldObj.isRemote}
     * @param totalWorldTime {@code worldObj.getTotalWorldTime()}
     * @return whether the tick passes the first gate
     */
    public static boolean shouldScan(boolean ownerPresent, boolean editMode, boolean worldPresent,
                                     boolean clientSide, long totalWorldTime) {
        return ownerPresent && !editMode && worldPresent && !clientSide && totalWorldTime % TICK_INTERVAL == 0;
    }

    /**
     * Decides whether a tick that has scanned the neighbouring tiles goes on to the quest
     * database, reproducing upstream line 85:
     *
     * <pre>
     * if (items.isEmpty() &#38;&#38; fluids.isEmpty()) return;
     * </pre>
     *
     * <p>This is the negation of that {@code &&}, so it is {@code true} as soon as <em>either</em>
     * list is non-empty. Both empty means nothing was found next to the station and the tick
     * ends here.</p>
     *
     * <p>Only the emptiness of the two lists matters. Upstream collects a stack only when it is
     * non-null with {@code 0 < stackSize} and a fluid only when it is non-null with
     * {@code 0 < amount} (lines 57-83); the caller applies those filters while scanning.</p>
     *
     * @param itemsPresent {@code !items.isEmpty()}
     * @param fluidsPresent {@code !fluids.isEmpty()}
     * @return whether the tick goes on to the quest database
     */
    public static boolean shouldDispatch(boolean itemsPresent, boolean fluidsPresent) {
        return itemsPresent || fluidsPresent;
    }

    /**
     * Decides whether one task receives the item stacks, reproducing the first half of upstream
     * line 98: {@code task instanceof IItemTask && !items.isEmpty()}.
     *
     * <p>The {@code instanceof} part is the caller's: the caller decides whether the task is an
     * item task. When both item and fluid lists are non-empty, an item task is dispatched with
     * the stacks and a fluid task with the fluids; a task may be both. The two dispatch
     * decisions never influence each other.</p>
     *
     * @param itemsPresent {@code !items.isEmpty()}
     * @return whether an item task gets the stacks
     */
    public static boolean dispatchItemTasks(boolean itemsPresent) {
        return itemsPresent;
    }

    /**
     * Decides whether one task receives the fluids, reproducing the second half of upstream
     * line 101: {@code task instanceof IFluidTask && !fluids.isEmpty()}.
     *
     * <p>The {@code instanceof} part is the caller's: the caller decides whether the task is a
     * fluid task. Independent of {@link #dispatchItemTasks}: a fluid task is dispatched whenever
     * fluids were found, regardless of whether any item stack was.</p>
     *
     * @param fluidsPresent {@code !fluids.isEmpty()}
     * @return whether a fluid task gets the fluids
     */
    public static boolean dispatchFluidTasks(boolean fluidsPresent) {
        return fluidsPresent;
    }
}
