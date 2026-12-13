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

package xiroc.dungeoncrawl.config;

import net.neoforged.neoforge.common.ModConfigSpec;

public class Config {

    public enum CaveIntegration {
        LEGACY, SOLID, ADAPTIVE, RANDOMIZED
    }

    public static final ModConfigSpec.EnumValue<CaveIntegration> CAVE_INTEGRATION;
    public static final ModConfigSpec.DoubleValue ROOM_ADAPTIVE_CHANCE, CHAMBER_ADAPTIVE_CHANCE, CORRIDOR_ADAPTIVE_CHANCE;

    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec CONFIG;

    public static final ModConfigSpec.IntValue SPAWNER_ENTITIES, SPAWNER_RANGE;

    public static final ModConfigSpec.BooleanValue
            CUSTOM_SPAWNERS,
            NO_NETHER_STUFF,
            SOLID,
            ERODE_EXPOSED_ROOMS,
            NATURAL_DESPAWN,
            EXTENDED_DEBUG,
            TICK_FALLING_BLOCKS,
            OVERWRITE_ENTITY_LOOT_TABLES,
            SECRET_ROOMS;

    private static final String SEPARATOR_LINE = "----------------------------------------------------------------------------------------------------+\n";

    static {
        BUILDER.push("Miscellaneous Settings");
        EXTENDED_DEBUG = BUILDER
                .comment(SEPARATOR_LINE +
                        " Enables extended debug logging to help detecting errors. Enabled by default.\n")
                .define("extended_debug", true);
        BUILDER.pop();

        BUILDER.push("World Generation");
        SOLID = BUILDER
                .comment(SEPARATOR_LINE +
                        " In legacy cave integration mode, determines whether dungeon pieces fill cave air.\n")
                .define("solid", false);
        CAVE_INTEGRATION = BUILDER
                .comment("How new dungeon pieces interact with caves. RANDOMIZED chooses per piece; LEGACY uses solid.")
                .defineEnum("cave_integration", CaveIntegration.RANDOMIZED);
        ROOM_ADAPTIVE_CHANCE = BUILDER
                .comment("Chance for a regular or side room to adapt to cave air in randomized mode.")
                .defineInRange("room_adaptive_chance", 0.20, 0.0, 1.0);
        CHAMBER_ADAPTIVE_CHANCE = BUILDER
                .comment("Chance for a chamber to adapt to cave air in randomized mode.")
                .defineInRange("chamber_adaptive_chance", 0.10, 0.0, 1.0);
        CORRIDOR_ADAPTIVE_CHANCE = BUILDER
                .comment("Chance for a corridor or chamber connector to adapt to cave air in randomized mode.")
                .defineInRange("corridor_adaptive_chance", 0.05, 0.0, 1.0);
        ERODE_EXPOSED_ROOMS = BUILDER
                .comment("Make exposed rooms and chambers adapt to terrain. Legacy cave integration bypasses this setting.")
                .define("erode_exposed_rooms", true);
        TICK_FALLING_BLOCKS = BUILDER
                .comment(SEPARATOR_LINE +
                        " Whether falling blocks like sand or gravel should drop down after being placed during dungeon generation.\n")
                .define("tick_falling_blocks", true);
        BUILDER.pop();

        BUILDER.push("Dungeon Settings");
        SECRET_ROOMS = BUILDER
                .comment(SEPARATOR_LINE +
                        " Whether the dungeons should have secret rooms or not.\n")
                .define("secret_rooms", true);
        OVERWRITE_ENTITY_LOOT_TABLES = BUILDER.
                comment(SEPARATOR_LINE +
                        " Whether loot tables of certain spawner entities should be overwritten.\n" +
                        " For example, wither skeletons from dungeon spawners will never drop skulls if this is enabled.\n")
                .define("overwrite_entity_loot_tables", true);
        NO_NETHER_STUFF = BUILDER
                .comment(SEPARATOR_LINE +
                        " Whether the hell stage should be built with blocks from the overworld instead from the nether.\n")
                .define("no_nether_blocks", false);
        SPAWNER_RANGE = BUILDER
                .comment(SEPARATOR_LINE +
                        " The activation range for the spawners in the dungeons.\n")
                .defineInRange("spawner_activation_range", 12, 1, 64);
        SPAWNER_ENTITIES = BUILDER
                .comment(SEPARATOR_LINE +
                        " The number of different entities per spawner. Increasing the number increases the diversity of the monster equipment.\n")
                .defineInRange("spawner_entities", 6, 1, 128);
        CUSTOM_SPAWNERS = BUILDER
                .comment(SEPARATOR_LINE +
                        " Whether custom mob spawners with equipment, etc.. should be used.\n")
                .define("custom_spawners", true);
        NATURAL_DESPAWN = BUILDER
                .comment(SEPARATOR_LINE +
                        " Whether mobs from spawners should despawn naturally or not.\n")
                .define("natural_despawn", true);
        BUILDER.pop();

        CONFIG = BUILDER.build();
    }
}
