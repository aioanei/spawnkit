package dev.spawnkit.gameplay.kit

/** The kit's top-down floors and walls and its nature and buildings. */
internal object KitNature {
    /** Grass seen from above; repeats in both directions. */
    val grassFloor: PixelSheet =
        kitSheet(
            "grass-floor",
            "Grass floor",
            16,
            16,
            // Grass.
            """
            gggggggggggggggg
            gggggggggglggggg
            gglgggggglfggggg
            glfggggggfgggggg
            gfgggggggggggggg
            gggggggggggggglg
            ggggggglggggglfg
            gggggglfgggggfgg
            ggggggfggggggggg
            gggggggggggggggg
            gglggggggggggggg
            glfgggggggglgggg
            gfggggggggglfggg
            gggggggggggfgggg
            gggggggggggggggg
            gggggglggggggggg
            """,
        )

    /** A sandy path seen from above. */
    val path: PixelSheet =
        kitSheet(
            "path",
            "Path",
            16,
            16,
            // Path.
            """
            eeeeeeeeeeeeeeee
            eeeeeeeneeeeeeee
            eeeeeeeeeeeeeswe
            eeneeeeeeeeeesSe
            eeeeeeeeeeeeeeee
            eeeeeeeeeneeeeee
            eeeeeeeeeeeeeeee
            eeeeseeeeeeeeeee
            eeeeSeeeeeeneeee
            eeeeeeeeeeeeeeee
            eeeeeeeeeeeeeeee
            neeeeeeeeeeeeeen
            eeeeeeeneeeeeeee
            eeeeeeeeeeeswees
            eeeeeeeeeeeeSeeS
            eeeeeeeeeeeeeeee
            """,
        )

    /** Stone flags seen from above. */
    val stoneFloor: PixelSheet =
        kitSheet(
            "stone-floor",
            "Stone floor",
            16,
            16,
            // Stone flags.
            """
            wwwwwwwSwwwwwwwS
            wssssssSwssssssS
            wssssssSwssssssS
            wssssssSwsssSssS
            wssssssSwssSsssS
            wssssssSwssssssS
            wssssssSwssssssS
            SSSSSSSSSSSSSSSS
            wwwSwwwwwwwSwwww
            sssSwssssssSwsss
            sssSwssssssSwsss
            ssSSwssssssSwsss
            sssSwssSsssSwsss
            sssSwsssSssSwsss
            sssSwssssssSwsss
            SSSSSSSSSSSSSSSS
            """,
        )

    /** A stone wall in offset courses. */
    val wall: PixelSheet =
        kitSheet(
            "wall",
            "Wall",
            16,
            16,
            // Wall.
            """
            wwwwwwsSwwwwwwsS
            sssssssSsssssssS
            sssssssSsssssssS
            SSSSSSSSSSSSSSSS
            wwsSwwwwwwsSwwww
            sssSssssssswssss
            sssSsssssssSssss
            SSSSSSSSSSSSSSSS
            wwwwwwsSwwwwwwsS
            ssssswsSsssssssS
            sssssssSsssssssS
            SSSSSSSSSSSSSSSS
            wwsSwwwwwwsSwwww
            sssSsssssssSSSss
            sssSsssssssSssss
            SSSSSSSSSSSSSSSS
            """,
        )

    /** A tree (16 × 32): canopy on top, trunk below. */
    val tree: PixelSheet =
        kitSheet(
            "tree",
            "Tree",
            16,
            32,
            // Tree.
            """
            ................
            .....kkkkkk.....
            ...kklllllgkk...
            ..kllllgggglgk..
            ..kllgggggggfk..
            .kllllggggggggk.
            .klggwgggllggfk.
            klgggggglggggggk
            klgggffggggffgfk
            kggllgggggggggfk
            .klggggggggllfk.
            .klggggggggggfk.
            klggggllgggggggk
            kggggfggggggfgfk
            .klgggfggfgggfk.
            .kgfggggggffffk.
            ..kkfggggggfkk..
            ....kggffgfk....
            .....kgfffk.....
            .....kknNkk.....
            .....knnNNk.....
            .....knnnNk.....
            .....knnnNk.....
            .....knnnNk.....
            .....knnnNk.....
            .....knnnNk.....
            .....knnnNk.....
            ....knnnnNNk....
            ...kknnnkNNkk...
            ..kNkkkk.kkkNk..
            ...k.......k....
            ................
            """,
        )

    /** A boulder. */
    val rock: PixelSheet =
        kitSheet(
            "rock",
            "Rock",
            16,
            16,
            // Rock.
            """
            ................
            ................
            ................
            ................
            .....kkkkk......
            ....kwwssskk....
            ...kwssssssSk...
            ..kwsssssssSSk..
            ..kssssSssssSk..
            .kwssssSSsssSSk.
            .ksssssssssSSSk.
            .kssssssssSSSSk.
            .kSsssssssSSSSk.
            ..kSSSSSSSSSSk..
            ...kkkkkkkkkk...
            ................
            """,
        )

    /** A berry bush. */
    val bush: PixelSheet =
        kitSheet(
            "bush",
            "Bush",
            16,
            16,
            // Bush.
            """
            ................
            ................
            ................
            ......kkkk......
            .....klllgk.....
            ....klllgggk....
            ....klggggfk....
            ..kklwgggrggkk..
            ..klgggggggllk..
            .kllggfgggggggk.
            .klggggfgggggfk.
            .kggrgggggfgrfk.
            ..kggfgrggggfk..
            ..kkgffggfffkk..
            ....kkkgfkkk....
            .......kk.......
            """,
        )

    /** Flowers swaying in the wind (two frames). */
    val flowers: PixelSheet =
        kitSheet(
            "flowers",
            "Flowers",
            16,
            16,
            // Sway: left, right.
            """
            ................ ................
            ................ ................
            ................ ................
            ...k............ ....k...........
            ..kyk......k.... ...kyk......k...
            .kyoyk....kwk... ..kyoyk....kwk..
            ..kyk....kwrwk.. ...kyk....kwrwk.
            ...f......kwk... ...f.......kwk..
            ...f..k....f.... ...f...k...f....
            ...fgkrk...f.... ...fg.krk..f....
            ...fgkrwk..f.... ...fgkrwk..f....
            ..gf..kk..gf.... ..gf..kk..gf....
            ..fg...f..fgg... ..fg...f..fgg...
            ...f...f..f..... ...f...f..f.....
            ...f..gf..f..... ...f..gf..f.....
            ...f...f..f..... ...f...f..f.....
            """,
        )

    /** A wooden fence; repeats side by side. */
    val fence: PixelSheet =
        kitSheet(
            "fence",
            "Fence",
            16,
            16,
            // Fence.
            """
            ................
            ................
            .....kkk........
            ....knnNk.......
            ....knnNk.......
            kkkkknnNkkkkkkkk
            eeeeknnNkeeeeeee
            nnnnknnNknnnnnnn
            kkkkknnNkkkkkkkk
            ....knnNk.......
            kkkkknnNkkkkkkkk
            eeeeknnNkeeeeeee
            nnnnknnNknnnnnnn
            kkkkknnNkkkkkkkk
            ....knNNk.......
            ....kkkkk.......
            """,
        )

    /** A cottage (32 × 32) with a roof, a door and windows. */
    val house: PixelSheet =
        kitSheet(
            "house",
            "House",
            32,
            32,
            // House.
            """
            ................................
            ...............kk...............
            .........kk..kkrrkk.............
            ........kSSkkrrrrrrkk...........
            ........kSskrrrrrrrrrkk.........
            ........kSkrrrrrrrrrrrrkk.......
            .......kkkrrrrrrrrrrrrrrrkk.....
            .......krrrrrrrrrrrrrrrrrrrkk...
            ......krrrrrrrrrrrrrrrrrrrrrrk..
            .....krrrrrrrrrrrrrrrrrrrrrrrmk.
            ....krrrrrrrrrrrrrrrrrrrrrrrmmk.
            ...krrrrrrrrrrrrrrrrrrrrrrrmmmk.
            ..kkkkkkkkkkkkkkkkkkkkkkkkkkkkkk
            ..kNNNNNNNNNNNNNNNNNNNNNNNNNNNk.
            ..kkkkkkkkkkkkkkkkkkkkkkkkkkkkk.
            ...kwwwwwwwwwwwwwwwwwwwwwwwwsk..
            ...kwwwwwwwwwwwwwwwwwwwwwwwwsk..
            ...kwwkkkkkkwwwwwwwkkkkkkwwwsk..
            ...kwwkcwccckwwwwwwkcwccckwwsk..
            ...kwwkwcccukwwwwwwkwcccukwwsk..
            ...kwwkkkkkkkwwkkkkkkkkkkkwwsk..
            ...kwwkcccuukwkNNNNkcccuukwwsk..
            ...kwwkccuuukwkNnnNkccuuukwwsk..
            ...kwwkkkkkkkwkNnnNkkkkkkkwwsk..
            ...kwwwwwwwwwwkNnnNkwwwwwwwwsk..
            ...kwwwwwwwwwwkNnnNkwwwwwwwwsk..
            ...kwwwwwwwwwwkNnynkwwwwwwwwsk..
            ...kwwwwwwwwwwkNnnNkwwwwwwwwsk..
            ...kssssssssssknnnNkssssssssSk..
            ...kkkkkkkkkkkkkkkkkkkkkkkkkkk..
            ................................
            ................................
            """,
        )

    /** Twinkling stars for a night sky. */
    val stars: PixelSheet =
        kitSheet(
            "stars",
            "Stars",
            16,
            16,
            // Stars.
            """
            ................
            ...y............
            ..ywy.......c...
            ...y............
            ................
            .........w......
            ................
            .............y..
            ......c.....ywy.
            .............y..
            ................
            ..w.............
            ................
            ........y.......
            .......ywy......
            ........y.......
            """,
        )
}
