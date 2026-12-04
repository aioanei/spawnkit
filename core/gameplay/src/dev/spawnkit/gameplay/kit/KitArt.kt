package dev.spawnkit.gameplay.kit

/**
 * The SpawnKit pixel kit (C20): original pixel art drawn for SpawnKit and shipped under Apache-2.0, in the shared
 * [KitPalette]. Cells are 16 × 16 pixels unless a sheet says otherwise, 16 pixels to a world unit.
 */
public object KitArt {
    /** Every sheet of the kit: characters, items, side-view tiles, then top-down tiles and nature. */
    public val all: List<PixelSheet> =
        listOf(
            KitCharacters.heroSide,
            KitCharacters.heroTop,
            KitCharacters.villagerTop,
            KitCharacters.slime,
            KitCharacters.bat,
            KitCharacters.ghost,
            KitItems.coin,
            KitItems.gem,
            KitItems.heart,
            KitItems.key,
            KitItems.star,
            KitItems.chest,
            KitItems.flag,
            KitItems.door,
            KitItems.hourglass,
            KitItems.note,
            KitTiles.grassGround,
            KitTiles.dirt,
            KitTiles.brick,
            KitTiles.plank,
            KitTiles.ladder,
            KitTiles.spikes,
            KitTiles.water,
            KitTiles.crate,
            KitTiles.cloud,
            KitTiles.hills,
            KitNature.grassFloor,
            KitNature.path,
            KitNature.stoneFloor,
            KitNature.wall,
            KitNature.tree,
            KitNature.rock,
            KitNature.bush,
            KitNature.flowers,
            KitNature.fence,
            KitNature.house,
            KitNature.stars,
        )

    private val byId: Map<String, PixelSheet> = all.associateBy { it.id }

    /** The sheet called [id], such as `hero-side`; throws [IllegalArgumentException] when the kit has none. */
    public fun sheet(id: String): PixelSheet = requireNotNull(byId[id]) { "The pixel kit has no sheet called $id" }
}
