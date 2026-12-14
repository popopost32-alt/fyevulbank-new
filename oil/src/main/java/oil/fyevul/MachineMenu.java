package oil.fyevul;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ArrayPropertyDelegate;
import net.minecraft.screen.PropertyDelegate;
import net.minecraft.screen.ScreenHandler;

public final class MachineMenu extends ScreenHandler {
    static final int START = 0, LESS = 1, MORE = 2, VALVE = 3, TAKE = 4;
    static final int KIND = 0, OIL = 1, OUTPUT = 2, TEMP = 3, PRESSURE = 4, PROGRESS = 5, BURNER = 6, STATE = 7,
        RESULT = 8, SIZE = 9;

    private final PropertyDelegate values;
    private final MachineEntity machine; // на клиенте null

    MachineMenu(int syncId, PlayerInventory inventory) {
        super(Oil.MENU, syncId);
        machine = null;
        values = new ArrayPropertyDelegate(SIZE);
        addProperties(values);
    }

    MachineMenu(int syncId, MachineEntity machine) {
        super(Oil.MENU, syncId);
        this.machine = machine;
        values = new PropertyDelegate() {
            @Override public int get(int index) {
                Cooking c = machine.cooking;
                return switch (index) {
                    case KIND -> c.kind;
                    case OIL -> machine.oil;
                    case OUTPUT -> machine.output;
                    case TEMP -> Math.round(c.temp);
                    case PRESSURE -> Math.round(c.pressure);
                    case PROGRESS -> c.progress;
                    case BURNER -> c.burner;
                    case STATE -> c.state;
                    default -> c.result;
                };
            }
            @Override public void set(int index, int value) {}
            @Override public int size() { return SIZE; }
        };
        addProperties(values);
    }

    int get(int index) { return values.get(index); }

    @Override public boolean onButtonClick(PlayerEntity player, int button) {
        if (machine == null || !canUse(player)) return false;
        if (button == START) machine.start();
        else if (button == TAKE && machine.rubber()) {
            while (machine.output > 0) {
                ItemStack stack = new ItemStack(Oil.RUBBER, Math.min(64, machine.output));
                machine.output -= stack.getCount();
                player.getInventory().insertStack(stack);
                if (!stack.isEmpty()) player.dropItem(stack, false);
            }
            machine.markDirty();
        }
        else if (machine.cooking.state == Cooking.COOKING) {
            if (button == LESS) machine.cooking.burner(-1);
            else if (button == MORE) machine.cooking.burner(1);
            else if (button == VALVE) machine.cooking.valve();
        }
        return true;
    }

    @Override public boolean canUse(PlayerEntity player) {
        return machine == null || !machine.isRemoved()
            && player.squaredDistanceTo(machine.getPos().toCenterPos()) < 64;
    }

    @Override public ItemStack quickMove(PlayerEntity player, int slot) { return ItemStack.EMPTY; }
}
