package com.meyouww.core.designsystem.component

/** One drawn part, in hundredths of the head's radius around the middle of the head: filled, or a line. */
internal class SnowPiece(val path: String, val fill: Long = 0, val line: Long = 0, val width: Float = 0f)

/** What the snowman wears. scripts/web_pet.mjs copies these shapes to the website, so keep one piece on each line. */
enum class SnowHat(internal val behind: List<SnowPiece>, internal val pieces: List<SnowPiece>, /** Sits this much higher. */ internal val up: Float = 0f) {
    None(emptyList(), emptyList()),
    TopHat(
        emptyList(),
        listOf(
            SnowPiece("M-62 -78 L-56 -172 C-30 -182 30 -182 56 -172 L62 -78 C30 -66 -30 -66 -62 -78Z", 0xFF43303F),
            SnowPiece("M-62 -80 L-60 -108 C-30 -98 30 -98 60 -108 L62 -80 C30 -69 -30 -69 -62 -80Z", 0xFFE0476F),
            SnowPiece("M-98 -70 C-100 -84 -84 -88 -66 -84 C-30 -72 30 -72 66 -84 C84 -88 100 -84 98 -70 C60 -44 -60 -44 -98 -70Z", 0xFF533E4E),
            SnowPiece("M-42 -160 L-46 -116", line = 0x40FFFFFF, width = 9f),
        ),
    ),
    Beanie(
        emptyList(),
        listOf(
            SnowPiece("M-86 -52 C-92 -132 -42 -162 0 -162 C42 -162 92 -132 86 -52 C40 -32 -40 -32 -86 -52Z", 0xFF8F7BE8),
            SnowPiece("M-86 -96 C-40 -78 40 -78 86 -96 L89 -74 C40 -56 -40 -56 -89 -74Z", 0xFFFF9DBE),
            SnowPiece("M-94 -62 C-40 -40 40 -40 94 -62 L96 -32 C40 -8 -40 -8 -96 -32Z", 0xFFB3A3F5),
            SnowPiece("M-62 -46 L-64 -24 M-31 -40 L-32 -17 M0 -38 L0 -15 M31 -40 L32 -17 M62 -46 L64 -24", line = 0xFF8F7BE8, width = 5f),
            SnowPiece("M0 -196 C17 -196 29 -184 29 -168 C29 -152 17 -140 0 -140 C-17 -140 -29 -152 -29 -168 C-29 -184 -17 -196 0 -196Z", 0xFFFFF3FA),
        ),
        up = 20f,
    ),
    Santa(
        emptyList(),
        listOf(
            SnowPiece("M-86 -50 C-74 -124 -20 -182 44 -170 C92 -160 118 -126 124 -82 C104 -104 88 -110 74 -108 C88 -88 90 -68 86 -50 C40 -32 -40 -32 -86 -50Z", 0xFFE23B4B),
            SnowPiece("M74 -108 C60 -128 42 -138 26 -140", line = 0xFFB82536, width = 6f),
            SnowPiece("M-96 -62 C-40 -40 40 -40 96 -62 C104 -50 104 -40 96 -30 C40 -8 -40 -8 -96 -30 C-104 -40 -104 -50 -96 -62Z", 0xFFFFFFFF),
            SnowPiece("M124 -100 C139 -100 149 -90 149 -76 C149 -62 139 -52 124 -52 C109 -52 99 -62 99 -76 C99 -90 109 -100 124 -100Z", 0xFFFFFFFF),
        ),
        up = 20f,
    ),
    Whity(
        listOf(
            SnowPiece("M-84 -40 C-124 -100 -116 -178 -82 -184 C-48 -176 -22 -120 -16 -80Z", 0xFFFCF6EC),
            SnowPiece("M84 -40 C124 -100 116 -178 82 -184 C48 -176 22 -120 16 -80Z", 0xFFFCF6EC),
            SnowPiece("M-74 -70 C-98 -112 -96 -150 -80 -158 C-60 -150 -42 -114 -38 -88Z", 0xFFF6BABA),
            SnowPiece("M74 -70 C98 -112 96 -150 80 -158 C60 -150 42 -114 38 -88Z", 0xFFF6BABA),
        ),
        emptyList(),
    ),
}

/** The colours of the scarf: its cloth, and its folds. */
enum class SnowScarf(internal val cloth: Long, internal val fold: Long) {
    Pink(0xFFF0647F, 0xFFC93F5E),
    Blue(0xFF5B86E0, 0xFF3A62B8),
    Green(0xFF5FB36E, 0xFF3E8C4E),
    Yellow(0xFFF3BE48, 0xFFCF9420),
}

internal object SnowmanArt {
    /** On the head. */
    val face = listOf(
        SnowPiece("M-56 12 C-46 4 -30 4 -26 14 C-30 26 -50 26 -56 12Z", 0x66FF8FAF),
        SnowPiece("M56 12 C46 4 30 4 26 14 C30 26 50 26 56 12Z", 0x66FF8FAF),
        SnowPiece("M-30 -26 C-24 -26 -20 -20 -20 -13 C-20 -6 -24 0 -30 0 C-36 0 -40 -6 -40 -13 C-40 -20 -36 -26 -30 -26Z", 0xFF33262F),
        SnowPiece("M30 -26 C36 -26 40 -20 40 -13 C40 -6 36 0 30 0 C24 0 20 -6 20 -13 C20 -20 24 -26 30 -26Z", 0xFF33262F),
        SnowPiece("M-34 -19 L-33 -18 M26 -19 L27 -18", line = 0xFFFFFFFF, width = 7f),
        SnowPiece("M-30 34 C-16 48 16 48 30 34", line = 0xFF33262F, width = 7f),
        SnowPiece("M-6 6 C4 -6 16 -2 92 20 C22 30 2 28 -6 20 C-10 15 -10 10 -6 6Z", 0xFFFF9440),
        SnowPiece("M22 5 L20 14 M42 10 L40 18", line = 0xFFE0701E, width = 4f),
    )

    /** Round the neck; the end that hangs down moves in the wind. */
    const val SCARF = "M-80 58 C-40 92 40 92 80 58 C90 66 92 80 86 90 C44 126 -44 126 -86 90 C-92 80 -90 66 -80 58Z"
    const val SCARF_FOLD = "M-70 78 C-34 104 34 104 70 78"
    const val SCARF_END = "M26 98 L62 90 L78 172 L40 180Z"
    const val SCARF_FRINGE = "M46 176 L49 194 M59 174 L62 192 M72 171 L75 189"

    /** On the middle ball, in hundredths of its radius. */
    const val ARM_LEFT = "M-84 -14 L-186 -82 M-146 -55 L-182 -42 M-158 -63 L-162 -102"
    const val ARM_RIGHT = "M84 -14 L186 -82 M146 -55 L182 -42 M158 -63 L162 -102"
    const val WOOD = 0xFF8A5A3C
    const val COAL = 0xFF33262F
}
