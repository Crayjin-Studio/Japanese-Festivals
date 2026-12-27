package net.japanesefestivals;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.*;

final class BenchMenu extends AbstractContainerMenu {
    static final Festivals.Shell[] TYPES = Festivals.Shell.values();
    static final int STEPS = 3;
    private final ContainerLevelAccess access;
    private final Inventory inventory;
    // Selection, work stage and the available counts for dye, powder and paper.
    private final SimpleContainerData data = new SimpleContainerData(6);
    private long started;
    static int duration(int step) {
        return switch (step) {
            case 0 -> 32;
            case 1 -> 48;
            default -> 44;
        };
    }
    int elapsed() { return data.get(5); }
    boolean busy() { return elapsed()!=0; }

    BenchMenu(int id, Inventory inv) {
        this(id, inv, ContainerLevelAccess.NULL);
    }

    BenchMenu(int id, Inventory inv, ContainerLevelAccess access) {
        super(Festivals.BENCH_MENU.get(), id);
        this.access = access;
        inventory = inv;
        addDataSlots(data);
        refresh();
    }

    int design() { return data.get(0); }
    int stage() { return data.get(1); }
    int available(int i) { return data.get(2+i); }
    static int needed(int i) { return i==1 ? 1 : 2; }
    Item ingredient(int i) {
        return switch (i) {
            case 0 -> DyeItem.byColor(TYPES[design()].dye);
            case 1 -> Items.GUNPOWDER;
            case 2 -> Items.PAPER;
            default -> throw new IllegalArgumentException();
        };
    }

    // Bind each action to both the selected design and the expected step, so a stale
    // click cannot advance another design or finish a second shell.
    int action() { return TYPES.length + design()*STEPS + stage(); }

    private void refresh() {
        if (inventory.player.level().isClientSide) return;
        for (int i=0; i<3; i++) {
            Item item = ingredient(i);
            int count = 0;
            for (ItemStack stack : inventory.items) if (stack.is(item)) count += stack.getCount();
            data.set(2+i, count);
        }
    }

    @Override public void broadcastChanges() {
        if (!inventory.player.level().isClientSide) {
            refresh();
            updateWork(inventory.player.level().getGameTime());
        }
        super.broadcastChanges();
    }

    boolean ready() {
        if (inventory.player.hasInfiniteMaterials()) return true;
        for (int i=0; i<3; i++) if (available(i)<needed(i)) return false;
        return true;
    }

    @Override public boolean clickMenuButton(Player player, int button) {
        if (busy() || player != inventory.player || player.level().isClientSide || player.isSpectator() || !stillValid(player)) return false;
        if (button>=0 && button<TYPES.length) {
            if (button!=design()) {
                if (stage()!=0) cancel();
                data.set(0, button);
                data.set(1, 0);
                refresh();
            }
            return true;
        }
        if (button!=action()) return false;
        refresh();
        if (!ready()) return false;
        int step = stage();
        started = player.level().getGameTime();
        data.set(5,1);
        access.execute((world,pos) -> {
            world.blockEvent(pos,Festivals.BENCH.get(),design()*STEPS+step,1);
            world.playSound(null,pos,switch (step) {
                case 0 -> SoundEvents.GRINDSTONE_USE;
                case 1 -> SoundEvents.BUNDLE_INSERT;
                default -> SoundEvents.BOOK_PAGE_TURN;
            }, SoundSource.BLOCKS, .52f, 1.2f);
        });
        return true;
    }

    @Override public void removed(Player player) {
        if (!player.level().isClientSide && (busy() || stage()!=0)) cancel();
        super.removed(player);
    }

    private void cancel() {
        data.set(5,0);
        access.execute((world,pos) -> world.blockEvent(pos,Festivals.BENCH.get(),design()*STEPS+stage(),0));
    }

    // Server game time prevents additional clicks or inventory broadcasts from speeding up a step.
    void updateWork(long now) {
        if (!busy()) return;
        Player player=inventory.player;
        int step=stage();
        long age=now-started;
        if (age<duration(step)) {
            data.set(5,1+(int)Math.max(0,age));
            return;
        }
        refresh();
        if (!stillValid(player) || !player.isAlive() || player.isSpectator() || !ready()) {
            cancel();
            return;
        }
        data.set(5,0);
        if (step==STEPS-1) {
            // Nothing leaves the inventory until the wrapping is complete.
            if (!player.hasInfiniteMaterials()) {
                for (int i=0; i<3; i++) {
                    Item item = ingredient(i);
                    int left = needed(i);
                    for (ItemStack stack : inventory.items) {
                        if (!stack.is(item)) continue;
                        int take = Math.min(left, stack.getCount());
                        stack.shrink(take);
                        left -= take;
                        if (left==0) break;
                    }
                }
                inventory.setChanged();
            }
            ItemStack shell = new ItemStack(Festivals.SHELLS.get(design()).get());
            shell.onCraftedBy(player.level(), player, 1);
            inventory.placeItemBackInInventory(shell, false);
            player.inventoryMenu.broadcastChanges();
            refresh();
        }
        data.set(1, (step+1)%STEPS);
        if (step==STEPS-1) access.execute((world,pos) -> world.playSound(null,pos,
                SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT,SoundSource.BLOCKS,.6f,1.1f));
    }

    @Override public ItemStack quickMoveStack(Player player,int index) { return ItemStack.EMPTY; }
    @Override public boolean stillValid(Player player) {
        return stillValid(access,player,Festivals.BENCH.get());
    }
}
