/*
        Dungeon Crawl, a procedural dungeon generator for Minecraft 1.14 and later.
        Copyright (C) 2020

        This program is free software: you can redistribute it and/or modify
        it under the terms of the GNU General Public License as published by
        the Free Software Foundation, either version 3 of the License, or
        (at your option) any later version.

        This program is distributed in the hope that it will be useful,
        but WITHOUT ANY WARRANTY; without even the implied warranty of
        MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
        GNU General Public License for more details.

        You should have received a copy of the GNU General Public License
        along with this program.  If not, see <https://www.gnu.org/licenses/>.
*/

package xiroc.dungeoncrawl.dungeon.piece;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import xiroc.dungeoncrawl.DungeonCrawl;
import xiroc.dungeoncrawl.dungeon.DungeonBuilder;
import xiroc.dungeoncrawl.dungeon.PlacementConfiguration;
import xiroc.dungeoncrawl.dungeon.model.DungeonModel;
import xiroc.dungeoncrawl.dungeon.model.DungeonModels;
import xiroc.dungeoncrawl.dungeon.model.ModelSelector;
import xiroc.dungeoncrawl.init.ModStructurePieceTypes;

import java.util.List;

public class DungeonEntrance extends DungeonPiece {

    private static final String KEY_SURFACE_HEIGHT = "SurfaceHeight";
    private Integer surfaceHeight;

    public DungeonEntrance() {
        super(ModStructurePieceTypes.ENTRANCE.get());
    }

    public DungeonEntrance(CompoundTag nbt) {
        super(ModStructurePieceTypes.ENTRANCE.get(), nbt);
        if (nbt.contains(KEY_SURFACE_HEIGHT)) {
            this.surfaceHeight = nbt.getInt(KEY_SURFACE_HEIGHT);
        }
    }

    @Override
    public void setupModel(DungeonBuilder builder, ModelSelector modelSelector, List<DungeonPiece> pieces, RandomSource rand) {
    }

    @Override
    public void postProcess(WorldGenLevel worldIn, StructureManager p_230383_2_, ChunkGenerator p_230383_3_, RandomSource randomIn, BoundingBox structureBoundingBoxIn, ChunkPos p_230383_6_, BlockPos p_230383_7_) {
        if (model == null) {
            DungeonCrawl.LOGGER.warn("Missing model for {}", this);
            return;
        }

        if (this.surfaceHeight == null) {
            // Older starts measured the surface when their first chunk was placed.
            this.surfaceHeight = worldIn.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x + 4, z + 4);
        }
        int entranceY = Math.max(y, surfaceHeight);

        DungeonModel staircaseLayer = DungeonModels.KEY_TO_MODEL.get(DungeonModels.STAIRCASE_LAYER);
        for (int layerY = y; layerY < entranceY; layerY++) {
            buildModel(staircaseLayer, worldIn, structureBoundingBoxIn,
                    staircasePosition(layerY), randomIn, PlacementConfiguration.DEFAULT, theme, secondaryTheme,
                    stage, rotationAt(layerY), true, false);
        }

        Rotation layerRotation = rotationAt(entranceY);
        BlockPos pos = entrancePosition(entranceY, layerRotation);

        buildModel(model, worldIn, structureBoundingBoxIn, pos, randomIn, PlacementConfiguration.DEFAULT, theme, secondaryTheme, stage, layerRotation, true, true);
        placeFeatures(worldIn, structureBoundingBoxIn, theme, secondaryTheme, randomIn, stage);

        // Decorations are confined to the surface entrance.
        BoundingBox populationBox = model.createBoundingBox(pos, layerRotation);
        decorate(worldIn, pos, theme, randomIn, structureBoundingBoxIn, populationBox, model);
    }

    private static Vec3i rotatedOffset(Vec3i offset, Rotation rotation, DungeonModel model) {
        return switch (rotation) {
            case CLOCKWISE_90 -> new Vec3i(-model.length - offset.getZ() + 1, offset.getY(), offset.getX());
            case CLOCKWISE_180 -> new Vec3i(-model.width - offset.getX() + 1, offset.getY(), -model.length - offset.getZ() + 1);
            case COUNTERCLOCKWISE_90 -> new Vec3i(offset.getZ(), offset.getY(), -model.width - offset.getX() + 1);
            default -> offset;
        };
    }

    public void prepareBounds(Structure.GenerationContext context) {
        this.surfaceHeight = context.chunkGenerator().getFirstFreeHeight(x + 4, z + 4, Heightmap.Types.WORLD_SURFACE_WG,
                context.heightAccessor(), context.randomState());
        createBoundingBox();
    }

    @Override
    public void createBoundingBox() {
        // During loading, the superclass has already read the saved box.
        if (model == null || surfaceHeight == null) {
            return;
        }
        int entranceY = Math.max(y, surfaceHeight);
        Rotation entranceRotation = rotationAt(entranceY);
        BoundingBox bounds = model.createBoundingBox(entrancePosition(entranceY, entranceRotation), entranceRotation);
        DungeonModel staircaseLayer = DungeonModels.KEY_TO_MODEL.get(DungeonModels.STAIRCASE_LAYER);
        for (int layerY = y; layerY < entranceY; layerY++) {
            bounds.encapsulate(staircaseLayer.createBoundingBox(staircasePosition(layerY), rotationAt(layerY)));
        }
        this.boundingBox = bounds;
    }

    private Rotation rotationAt(int layerY) {
        return switch ((layerY - y) % 4) {
            case 1 -> Rotation.CLOCKWISE_90;
            case 2 -> Rotation.CLOCKWISE_180;
            case 3 -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.NONE;
        };
    }

    private BlockPos staircasePosition(int layerY) {
        return new BlockPos(x + 2, layerY, z + 2);
    }

    private BlockPos entrancePosition(int entranceY, Rotation rotation) {
        return new BlockPos(x + 4, entranceY, z + 4).offset(rotatedOffset(model.getOffset(), rotation, model));
    }

    @Override
    public int getDungeonPieceType() {
        return ENTRANCE;
    }

    @Override
    public void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tagCompound) {
        super.addAdditionalSaveData(context, tagCompound);
        if (this.surfaceHeight != null) {
            tagCompound.putInt(KEY_SURFACE_HEIGHT, this.surfaceHeight);
        }
    }

}