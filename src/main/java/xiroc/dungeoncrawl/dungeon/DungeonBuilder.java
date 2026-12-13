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

package xiroc.dungeoncrawl.dungeon;

import com.google.common.collect.Lists;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import xiroc.dungeoncrawl.DungeonCrawl;
import xiroc.dungeoncrawl.config.Config;
import xiroc.dungeoncrawl.dungeon.generator.DefaultDungeonGenerator;
import xiroc.dungeoncrawl.dungeon.generator.DungeonGenerator;
import xiroc.dungeoncrawl.dungeon.model.DungeonModels;
import xiroc.dungeoncrawl.dungeon.model.ModelSelector;
import xiroc.dungeoncrawl.dungeon.piece.DungeonEntrance;
import xiroc.dungeoncrawl.dungeon.piece.DungeonPiece;
import xiroc.dungeoncrawl.dungeon.piece.room.DungeonNodeRoom;
import xiroc.dungeoncrawl.dungeon.treasure.Loot;
import xiroc.dungeoncrawl.theme.SecondaryTheme;
import xiroc.dungeoncrawl.theme.Theme;
import xiroc.dungeoncrawl.util.Position2D;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class DungeonBuilder {

    public Position2D start;

    public DungeonLayer[] layers;
    public BlockPos groundPos;
    public BlockPos startPos;

    public Structure.GenerationContext generationContext;
    public Biome biome;

    public Theme theme, catacombsTheme, lowerCatacombsTheme, bottomTheme;
    public SecondaryTheme secondaryTheme, catacombsSecondaryTheme, lowerCatacombsSecondaryTheme, bottomSecondaryTheme;

    private static final long CAVE_INTEGRATION_SALT = 0x5D1B77816E7C3A4FL;
    private static final int GRID_SIZE = 17;
    private static final int HALF_GRID_SIZE = GRID_SIZE >> 1;

    /**
     * Instantiates a Dungeon Builder for usage during world gen.
     */
    public DungeonBuilder(Structure.GenerationContext generationContext, int startHeight, BlockPos groundPos) {
        this.generationContext = generationContext;
        this.groundPos = groundPos;
        this.startPos = new BlockPos(generationContext.chunkPos().x * 16 - HALF_GRID_SIZE * 9 - 4, startHeight,
                generationContext.chunkPos().z * 16 - HALF_GRID_SIZE * 9 - 4);

        DungeonCrawl.LOGGER.debug("Creating a dungeon at (" + startPos.getX() + " | " + startPos.getY() + " | "
                + startPos.getZ() + ").");
    }

    public List<DungeonPiece> build() {
        if (startPos.getY() < 16) {
            return Lists.newArrayList();
        }
        this.biome = this.generationContext.chunkGenerator().getBiomeSource()
                .getNoiseBiome(QuartPos.fromBlock(groundPos.getX()), QuartPos.fromBlock(groundPos.getY()), QuartPos.fromBlock(groundPos.getZ()),
                        generationContext.randomState().sampler()).value();

        DungeonType type = DungeonType.randomType(this.generationContext.registryAccess().registryOrThrow(Registries.BIOME).getKey(this.biome), this.generationContext.random());
        generateLayout(type, new DefaultDungeonGenerator());

        List<DungeonPiece> pieces = Lists.newArrayList();
        DungeonEntrance entrance = new DungeonEntrance();
        entrance.setWorldPosition(startPos.getX() + layers[0].start.x * 9, startPos.getY() + 9,
                startPos.getZ() + layers[0].start.z * 9);
        entrance.stage = 0;

        entrance.model = type.entrances().roll(generationContext.random());
        entrance.prepareBounds(generationContext);

        determineThemes();

        entrance.theme = this.theme;
        entrance.secondaryTheme = this.secondaryTheme;

        Config.CaveIntegration caveIntegration = Config.CAVE_INTEGRATION.get();
        PositionalRandomFactory caveRandom = RandomSource.create(generationContext.seed() ^ CAVE_INTEGRATION_SALT).forkPositional();
        entrance.setSolidPlacement(chooseSolidPlacement(entrance, caveIntegration, caveRandom));
        pieces.add(entrance);

        postProcessDungeon(pieces, type, this.generationContext.random(), caveIntegration, caveRandom);
        return pieces;
    }

    private void generateLayout(DungeonType type, DungeonGenerator generator) {
        generator.initializeDungeon(type, this, this.generationContext.chunkPos(), this.generationContext.random());

        this.start = new Position2D(HALF_GRID_SIZE, HALF_GRID_SIZE);

        int layerCount = generator.layerCount(this.generationContext.random(), startPos.getY() - this.generationContext.chunkGenerator().getMinY());

        this.layers = new DungeonLayer[layerCount];

        for (int layer = 0; layer < layers.length; layer++) {
            this.layers[layer] = new DungeonLayer(GRID_SIZE);
        }

        for (int layer = 0; layer < layers.length; layer++) {

            if (layer > 0 && layers[layer - 1].end == null) {
                // This is an abnormal state and means that the previous layer is unfinished.
                // Layer generation cannot continue at this point.
                break;
            }
            generator.initializeLayer(type.getLayer(layer).settings(), this, this.generationContext.random(), layer, layer == layerCount - 1);
            generator.generateLayer(this, layers[layer], layer, this.generationContext.random(), (layer == 0) ? this.start : layers[layer - 1].end);
        }

        for (int layer = 0; layer < layers.length; layer++) {
            processCorridors(layers[layer], layer);
        }
    }

    private void processCorridors(DungeonLayer layer, int lyr) {
        int stage = Math.min(lyr, 4);
        for (int x = 0; x < layer.width; x++) {
            for (int z = 0; z < layer.length; z++) {
                if (layer.grid[x][z] != null) {
                    if (!layer.grid[x][z].hasFlag(Tile.Flag.PLACEHOLDER)) {
                        layer.grid[x][z].piece.stage = stage;
                        if (layer.grid[x][z].piece.getDungeonPieceType() == DungeonPiece.CORRIDOR)
                            DungeonFeatures.processCorridor(this, layer, x, z, this.generationContext.random(), lyr, stage, startPos);
                    }
                }
            }
        }
    }

    private void determineThemes() {
        ResourceLocation registryName = this.generationContext.registryAccess().registryOrThrow(Registries.BIOME).getKey(biome);

        if (registryName != null) {
            if (this.theme == null) this.theme = Theme.randomTheme(registryName.toString(), this.generationContext.random());
        } else {
            if (this.theme == null) this.theme = Theme.getBuiltinDefaultTheme();
        }

        if (secondaryTheme == null) {
            if (theme.secondaryTheme != null) {
                this.secondaryTheme = theme.secondaryTheme.roll(this.generationContext.random());
            } else {
                this.secondaryTheme = registryName != null ? Theme.randomSecondaryTheme(registryName.toString(), this.generationContext.random()) : Theme.getBuiltinDefaultSecondaryTheme();
            }
        }

        if (this.catacombsTheme == null) {
            this.catacombsTheme = Theme.randomCatacombsTheme(this.generationContext.random());
        }

        if (catacombsSecondaryTheme == null) {
            if (catacombsTheme.secondaryTheme != null) {
                this.catacombsSecondaryTheme = catacombsTheme.secondaryTheme.roll(this.generationContext.random());
            } else {
                this.catacombsSecondaryTheme = Theme.randomCatacombsSecondaryTheme(this.generationContext.random());
            }
        }

        if (this.lowerCatacombsTheme == null) {
            this.lowerCatacombsTheme = Theme.randomLowerCatacombsTheme(this.generationContext.random());
        }

        if (lowerCatacombsSecondaryTheme == null) {
            if (lowerCatacombsTheme.secondaryTheme != null) {
                this.lowerCatacombsSecondaryTheme = lowerCatacombsTheme.secondaryTheme.roll(this.generationContext.random());
            } else {
                this.lowerCatacombsSecondaryTheme = Theme.randomLowerCatacombsSecondaryTheme(this.generationContext.random());
            }
        }

        if (this.bottomTheme == null) {
            this.bottomTheme = Config.NO_NETHER_STUFF.get() ? Theme.getTheme(Theme.PRIMARY_HELL_MOSSY) : Theme.randomHellTheme(this.generationContext.random());
        }

        if (bottomTheme.secondaryTheme != null && this.bottomSecondaryTheme == null) {
            this.bottomSecondaryTheme = bottomTheme.secondaryTheme.roll(this.generationContext.random());
        } else {
            this.bottomSecondaryTheme = Theme.randomHellSecondaryTheme(this.generationContext.random());
        }
    }

    private void postProcessDungeon(List<DungeonPiece> pieces, DungeonType type, RandomSource rand,
                                    Config.CaveIntegration caveIntegration, PositionalRandomFactory caveRandom) {
        boolean erodeExposedRooms = caveIntegration != Config.CaveIntegration.LEGACY && Config.ERODE_EXPOSED_ROOMS.get();
        Map<Long, Integer> surfaceHeights = new HashMap<>();
        for (int i = 0; i < layers.length; i++) {
            DungeonLayer layer = layers[i];
            ModelSelector modelSelector = type.getLayer(i).modelSelector();
            for (int x = 0; x < layer.width; x++)
                for (int z = 0; z < layer.length; z++) {
                    Tile tile = layer.grid[x][z];
                    if (tile != null && !tile.hasFlag(Tile.Flag.PLACEHOLDER)) {
                        switch (i) {
                            case 2 -> {
                                tile.piece.theme = catacombsTheme;
                                tile.piece.secondaryTheme = catacombsSecondaryTheme;
                            }
                            case 3 -> {
                                tile.piece.theme = lowerCatacombsTheme;
                                tile.piece.secondaryTheme = lowerCatacombsSecondaryTheme;
                            }
                            default -> {
                                if (i >= 4) {
                                    tile.piece.theme = bottomTheme;
                                    tile.piece.secondaryTheme = bottomSecondaryTheme;
                                } else {
                                    tile.piece.theme = theme;
                                    tile.piece.secondaryTheme = secondaryTheme;
                                }
                            }
                        }

                        if (!tile.hasFlag(Tile.Flag.FIXED_MODEL)) {
                            tile.piece.setupModel(this, modelSelector, pieces, rand);
                        }

                        if (!tile.hasFlag(Tile.Flag.FIXED_POSITION)) {
                            tile.piece.setWorldPosition(startPos.getX() + x * 9,
                                    startPos.getY() - i * 9, startPos.getZ() + z * 9);
                        }

                        DungeonPiece piece = tile.piece;
                        if (piece.getDungeonPieceType() == DungeonPiece.NODE_ROOM) {
                            layer.rotateNode(tile, rand);
                        }
                        piece.createBoundingBox();

                        boolean solid = chooseSolidPlacement(piece, caveIntegration, caveRandom);
                        int firstChild = pieces.size();
                        if (piece.hasChildPieces()) {
                            piece.addChildPieces(pieces, this, type, modelSelector, i, rand);
                        }
                        if (solid && erodeExposedRooms && canErode(piece) && isRoomExposed(piece, pieces, firstChild, surfaceHeights)) {
                            solid = false;
                        }
                        piece.setSolidPlacement(solid);
                        for (int childIndex = firstChild; childIndex < pieces.size(); childIndex++) {
                            DungeonPiece child = pieces.get(childIndex);
                            boolean childSolid = child.getDungeonPieceType() == DungeonPiece.MULTIPART_PIECE
                                    ? solid
                                    : chooseSolidPlacement(child, caveIntegration, caveRandom);
                            child.setSolidPlacement(childSolid);
                        }

                        tile.piece.setup(rand);
                        pieces.add(tile.piece);
                    }
                }
        }
    }

    private static boolean canErode(DungeonPiece piece) {
        return piece.model != null && switch (piece.getDungeonPieceType()) {
            case DungeonPiece.ROOM, DungeonPiece.SIDE_ROOM, DungeonPiece.NODE_ROOM, DungeonPiece.MEGA_NODE_PART ->
                    !isTreasureRoom(piece);
            default -> false;
        };
    }

    private boolean isRoomExposed(DungeonPiece piece, List<DungeonPiece> pieces, int firstChild, Map<Long, Integer> surfaceHeights) {
        if (isRoofExposed(piece.getBoundingBox(), surfaceHeights)) {
            return true;
        }
        for (int index = firstChild; index < pieces.size(); index++) {
            DungeonPiece child = pieces.get(index);
            if (child.getDungeonPieceType() == DungeonPiece.MULTIPART_PIECE
                    && isRoofExposed(child.getBoundingBox(), surfaceHeights)) {
                return true;
            }
        }
        return false;
    }

    private boolean isRoofExposed(BoundingBox roof, Map<Long, Integer> surfaceHeights) {
        int[] sampleX = {roof.minX(), roof.minX() + (roof.maxX() - roof.minX()) / 2, roof.maxX()};
        int[] sampleZ = {roof.minZ(), roof.minZ() + (roof.maxZ() - roof.minZ()) / 2, roof.maxZ()};
        for (int x : sampleX) {
            for (int z : sampleZ) {
                int surfaceY = surfaceHeights.computeIfAbsent(BlockPos.asLong(x, 0, z), key ->
                        generationContext.chunkGenerator().getFirstOccupiedHeight(x, z,
                                Heightmap.Types.WORLD_SURFACE_WG, generationContext.heightAccessor(), generationContext.randomState()));
                if (surfaceY <= roof.maxY()) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean chooseSolidPlacement(DungeonPiece piece, Config.CaveIntegration mode, PositionalRandomFactory random) {
        return switch (mode) {
            case LEGACY -> Config.SOLID.get();
            case SOLID -> true;
            case ADAPTIVE -> false;
            case RANDOMIZED -> {
                if (isTreasureRoom(piece)) {
                    yield true;
                }
                double adaptiveChance = switch (piece.getDungeonPieceType()) {
                    case DungeonPiece.ROOM, DungeonPiece.SIDE_ROOM -> Config.ROOM_ADAPTIVE_CHANCE.get();
                    case DungeonPiece.NODE_ROOM, DungeonPiece.MEGA_NODE_PART -> Config.CHAMBER_ADAPTIVE_CHANCE.get();
                    case DungeonPiece.CORRIDOR -> piece.model != null && DungeonModels.SECRET_ROOM_ENTRANCE.equals(piece.model.getKey())
                            ? 0.0 : Config.CORRIDOR_ADAPTIVE_CHANCE.get();
                    case DungeonPiece.NODE_CONNECTOR -> Config.CORRIDOR_ADAPTIVE_CHANCE.get();
                    default -> 0.0;
                };
                yield adaptiveChance <= 0.0 || random.at(piece.x, piece.y, piece.z).nextDouble() >= adaptiveChance;
            }
        };
    }

    private static boolean isTreasureRoom(DungeonPiece piece) {
        return piece instanceof DungeonNodeRoom room && room.lootRoom
                || piece.model != null && (DungeonModels.LOOT_ROOM.equals(piece.model.getKey())
                || Loot.CHEST_TREASURE.equals(piece.model.getLootTable()));
    }

    public static boolean isBlockProtected(LevelAccessor world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        return state.getDestroySpeed(world, pos) < 0;
    }

}
