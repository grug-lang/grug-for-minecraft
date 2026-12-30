package net.grug.minecraft.forge.block;

import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;

/**
 * A grug block that declared set_face_metadata. This version has no block metadata, so the clicked
 * face is a property of the block's state. It is its own class because the state definition is
 * built inside the {@code Block} constructor, before a block can read what it declared.
 */
public class GrugFacedBlock extends GrugBlock {
    public static final DirectionProperty FACE = BlockStateProperties.FACING;

    public GrugFacedBlock(Properties properties, long blockFileId) {
        super(properties, blockFileId);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACE);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACE, context.getClickedFace());
    }
}
