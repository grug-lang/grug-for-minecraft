package net.grug.minecraft.forge1122.block;

import net.grug.minecraft.forge1122.block.entity.GrugBlockEntity;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugBlockData;
import net.grug.minecraft.grug.GrugDeclarations;
import net.grug.minecraft.grug.GrugEntities;
import net.grug.minecraft.grug.GrugGenerated;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.Random;

/**
 * A dynamic block backed by a grug block script (#3168). Its script data lives in {@link
 * GrugDeclarations#blockDataByFileId}. The block's other exports, its shape and its rendering land
 * with the tests that read them.
 */
public class GrugBlock extends BlockContainer {
    public final long blockFileId;

    /**
     * False while the superclass constructor runs, which asks {@link #isOpaqueCube} before {@link
     * #blockFileId} is assigned.
     */
    private boolean constructed = false;

    public GrugBlock(long blockFileId, Material material) {
        super(material);
        this.blockFileId = blockFileId;

        GrugBlockData data = blockData();
        setHardness(data.hardness);
        setLightLevel(data.light);
        // setResistance stores three times its argument and the game reports a fifth of that.
        if (data.explosionResistance != null) {
            setResistance(data.explosionResistance * 5.0F / 3.0F);
        }
        if (data.seeThrough()) {
            this.fullBlock = false;
            setLightOpacity(0);
        }
        this.constructed = true;
    }

    @GrugGenerated("block data lookup: a GrugBlock always has data")
    private GrugBlockData blockData() {
        return GrugDeclarations.blockDataByFileId.get(this.blockFileId);
    }

    @Override
    public boolean isOpaqueCube(IBlockState state) {
        return !constructed || !blockData().seeThrough();
    }

    @Override
    public boolean isFullCube(IBlockState state) {
        return !constructed || !blockData().seeThrough();
    }

    /** A {@code BlockContainer} is invisible unless it says otherwise. */
    @Override
    public EnumBlockRenderType getRenderType(IBlockState state) {
        return EnumBlockRenderType.MODEL;
    }

    public long getEntityFileId() {
        GrugBlockData data = blockData();
        if (data.blockEntityString == null) return Grug.INVALID_GRUG_FILE_ID;

        // "grug:foo_block_entity" -> "foo_block_entity"
        String cleanName =
                data.blockEntityString.substring(data.blockEntityString.lastIndexOf(':') + 1);
        Long fileId = GrugEntities.entityFileIdsByName.get(cleanName);
        return fileId == null ? Grug.INVALID_GRUG_FILE_ID : fileId.longValue();
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new GrugBlockEntity();
    }

    @Override
    public void onBlockAdded(World world, BlockPos pos, IBlockState state) {
        super.onBlockAdded(world, pos, state);
        TileEntity tile = world.getTileEntity(pos);
        if (tile instanceof GrugBlockEntity) {
            ((GrugBlockEntity) tile).onRegistered();
        }
    }

    /** Its own item, unless set_drops_nothing declared that it leaves none. */
    @Override
    public Item getItemDropped(IBlockState state, Random random, int fortune) {
        return blockData().dropsNothing ? Items.AIR : super.getItemDropped(state, random, fortune);
    }
}
