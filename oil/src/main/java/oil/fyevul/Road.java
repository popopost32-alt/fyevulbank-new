package oil.fyevul;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.IntProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.math.Direction;

/** Асфальт с разметкой. Рисунок разметки повёрнут туда, куда смотрел рисующий. */
final class Road extends Block {
    static final IntProperty MARK = IntProperty.of("mark", 0, 7);
    static final int NONE = 0, LINE = 1, DASHED = 2, EDGE = 3, CORNER = 4, ZEBRA = 5, ARROW = 6, PARKING = 7;
    static final String[] TITLES = {"стереть", "сплошная", "прерывистая", "по краю", "угол", "переход", "стрелка",
        "парковка"};

    Road(Settings settings) {
        super(settings);
        setDefaultState(getDefaultState().with(MARK, NONE).with(Properties.HORIZONTAL_FACING, Direction.NORTH));
    }

    @Override protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(MARK, Properties.HORIZONTAL_FACING);
    }

    @Override protected BlockState rotate(BlockState state, BlockRotation rotation) {
        return state.with(Properties.HORIZONTAL_FACING, rotation.rotate(state.get(Properties.HORIZONTAL_FACING)));
    }
}
