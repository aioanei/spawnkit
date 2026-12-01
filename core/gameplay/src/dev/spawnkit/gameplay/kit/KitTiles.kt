package dev.spawnkit.gameplay.kit

/** The kit's side-view tiles and backdrops. Tiles repeat seamlessly side by side. */
internal object KitTiles {
    /** Ground with grass on top, over [dirt]. */
    val grassGround: PixelSheet =
        kitSheet(
            "grass-ground",
            "Grass ground",
            16,
            16,
            // Grass over dirt.
            """
            nnnnnnnnnnnnnnnn
            nnnkknnnnnnnkknn
            kkkllkkkkkkkllkk
            llllllllllllllll
            lllgllllllglllll
            gggggglggggggggl
            ggfgggggggfggggg
            fgfffgfgffffgfff
            nfnnnfnnnnnfnnnf
            nnnnnnnnnnnnnnnn
            snnnnnnnnnnnnnns
            SNnnnnnNnnnnnnsS
            NnnnnnnnnnnnnnnN
            nnnnnnnnnnNnnnnn
            nnnnnnnnnnnnnnnn
            nnnnnnNnnnnnnnnn
            """,
        )

    /** Dirt with pebbles; repeats in both directions. */
    val dirt: PixelSheet =
        kitSheet(
            "dirt",
            "Dirt",
            16,
            16,
            // Dirt.
            """
            nnnnnnnnnnnnnnnn
            nnnNnnnnnnnnnnnn
            nnnnnnnnnnsnnnnn
            nnnnnnnnnsSNnnnn
            nnnnnnnNnnNnnnnN
            nNnnnnnnnnnnnnnn
            nnnnnnnnnnnnnnnn
            nnnnnnnnnnnnNnnn
            nnnnNnnnnnnnnnnn
            nnnnnnnnnnnnnnnn
            snnnnnnnnnnnnnns
            SNnnnnnNnnnnnnsS
            NnnnnnnnnnnnnnnN
            nnnnnnnnnnNnnnnn
            nnnnnnnnnnnnnnnn
            nnnnnnNnnnnnnnnn
            """,
        )

    /** Red bricks in offset courses. */
    val brick: PixelSheet =
        kitSheet(
            "brick",
            "Brick",
            16,
            16,
            // Bricks.
            """
            oooooorNoooooorN
            rrrorrrNrrrrrrrN
            rrrmmmmNrrrmmmmN
            NNNNNNNNNNNNNNNN
            oorNoooooorNoooo
            rrrNrrrrrrmNrrrr
            mmmNrrrmmmmNrrrm
            NNNNNNNNNNNNNNNN
            oooooorNoooooorN
            rrrrrrrNrrrrrorN
            rrrmmmmNrrrmmmmN
            NNNNNNNNNNNNNNNN
            oorNoooooorNoooo
            rrrNrrorrrrNrrrr
            mmmNrrrmmmmNrrrm
            NNNNNNNNNNNNNNNN
            """,
        )

    /** A thin wooden platform (16 × 8). */
    val plank: PixelSheet =
        kitSheet(
            "plank",
            "Plank",
            16,
            8,
            // Plank.
            """
            kkkkkkkkkkkkkkkk
            eeeeeeeeeeeeeeek
            nnnnnnnnnnnnnnNk
            nNNNnnnnsnnnnnNk
            nnnnnnnnnnnNNNNk
            NNNNNNNNNNNNNNNk
            kkkkkkkkkkkkkkkk
            ................
            """,
        )

    /** A ladder; repeats upwards. */
    val ladder: PixelSheet =
        kitSheet(
            "ladder",
            "Ladder",
            16,
            16,
            // Ladder.
            """
            .kek.......kek..
            .knk.......knk..
            .knkkkkkkkkknk..
            .kneeeeeeeeenk..
            .knNNNNNNNNNNk..
            .knkkkkkkkkkNk..
            .knk.......kNk..
            .knk.......kNk..
            .knk.......kNk..
            .knk.......kNk..
            .knkkkkkkkkkNk..
            .kneeeeeeeeenk..
            .knNNNNNNNNNNk..
            .knkkkkkkkkkNk..
            .knk.......kNk..
            .knk.......kNk..
            """,
        )

    /** A row of spikes. */
    val spikes: PixelSheet =
        kitSheet(
            "spikes",
            "Spikes",
            16,
            16,
            // Spikes.
            """
            ................
            ................
            ................
            ................
            ................
            ................
            ...kk......kk...
            ...kk......kk...
            ..kwsk....kwsk..
            ..kwsk....kwsk..
            .kwsSSk..kwsSSk.
            .kssSSk..kssSSk.
            kssSSSSkkssSSSSk
            kkkkkkkkkkkkkkkk
            ssssssssssssssss
            SSSSSSSSSSSSSSSS
            """,
        )

    /** Water whose highlights drift (two frames). */
    val water: PixelSheet =
        kitSheet(
            "water",
            "Water",
            16,
            16,
            // Ripple: highlights shift half a tile.
            """
            uuuuuuuuuuuuuuuu uucccuuuuuuuuuuu
            uuuuuuuuuuuuuuuu ucuuuwcuuuuuuuuu
            uucccuuuuuuuuuuu uuuuuuuccuuuuuuu
            ucuuuwcuuuuuuuuu uuuuuuuuuuuuuuuu
            uuuuuuucuuuuuuuu uuuuuuuuuuuuuuuu
            uuuuuuuuuuuuuuuu uuuuuuuuuuuuucuu
            uuuuuuuuuuuuuuuu uuuuuuuuuuuuuucc
            uuuuuuuuuuuuuuuu uuuuuuuuuuuuuuuu
            uuuuuuuuuucccuuu uuuuuuuuuuuuuuuu
            uuuuuuuuucuuuwcu uuuuuuuuuuuuuuuu
            cuuuuuuuuuuuuuuc uuuuuuuuuucccuuu
            uuuuuuuuuuuuuuuu uuuuuuuuucuuuwcu
            uuuuuuuuuuuuuuuu uuuuuuuuuuuuuuuc
            uuuuucuuuuuuuuuu uuuuuuuuuuuuuuuu
            uuuuuuccuuuuuuuu uuuuuuuuuuuuuuuu
            uuuuuuuuuuuuuuuu uuuuuuuuuuuuuuuu
            """,
        )

    /** A wooden crate. */
    val crate: PixelSheet =
        kitSheet(
            "crate",
            "Crate",
            16,
            16,
            // Crate.
            """
            kkkkkkkkkkkkkkkk
            kooooooooooooonk
            koskkkkkkkkkksNk
            koknnnnnnnnoekNk
            koknnnnnnnoenkNk
            koknnnnnnoenNkNk
            kokNNNNNoenNNkNk
            koknnnnoenNnnkNk
            koknnnoenNnnnkNk
            koknnoenNnnnnkNk
            kokNoenNNNNNNkNk
            kokoenNnnnnnnkNk
            kokenNnnnnnnnkNk
            koskkkkkkkkkksNk
            knNNNNNNNNNNNNNk
            kkkkkkkkkkkkkkkk
            """,
        )

    /** A cloud (32 × 16). */
    val cloud: PixelSheet =
        kitSheet(
            "cloud",
            "Cloud",
            32,
            16,
            // Cloud.
            """
            ................................
            .............kkkk...............
            ...........kkwwwwkk.............
            ..........kwwwwwwwwk............
            ..........kwwwwwwwwwkkkkk.......
            .........kwwwwwwwwwwwwwwwk......
            ......kkkwwwwwwwwwwwwwwwwwk.....
            .....kwwwwwwwwwwwwwwwwwwwwwk....
            ....kwwwwwwwwwwwwwwwwwwwwwwwkk..
            ...kwwwwwwwwwwwwwwwwwwwwwwwwwk..
            ..kwwwwwwwwwwwwwwwwwwwwwwwwwwwk.
            ..kswsswswsssswssssssswswsswssk.
            ..ksssssssskksssskkksssssssssk..
            ..ksssssssk..kkkk...kkkkkksskk..
            ...kkkkkkk................kk....
            ................................
            """,
        )

    /** Rolling hills for a backdrop (32 × 16); repeats side by side. */
    val hills: PixelSheet =
        kitSheet(
            "hills",
            "Hills",
            32,
            16,
            // Hills.
            """
            ................................
            ................................
            ................................
            ................................
            kkk............................k
            llgkk.........................kl
            llgggkkkkkkkkk...............kll
            gggggglllllllgkk............kllg
            gggggglllllllgggk..........kllgg
            gggggggggggggggggk.........klggg
            ggggggggggggggggggk.......kfgggg
            gggggggggggggfgggggk.....klggggg
            gggggffgggggggggggggkk.kkllggggg
            ggggggggggggggggggggffklllgggggg
            gggggggggfgggggggggggggllggggfgg
            ggfgggggggggggggfggggggggggggggg
            """,
        )
}
