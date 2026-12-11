package dev.david.tessel.core.equipment

import dev.david.tessel.core.rng.Rng
import dev.david.tessel.design.mix

/** Stable visual IDs shared by individual equipment and Featured rotations. */
enum class ArsenalPalette(val id: Int, val color: Int, val title: String) {
    // Existing Arsenal paints
    RED(0, 0xFFF04A56.toInt(), "Red"),
    ORANGE(1, 0xFFFF893F.toInt(), "Orange"),
    YELLOW(2, 0xFFFFCE44.toInt(), "Yellow"),
    LIME(3, 0xFF9AE842.toInt(), "Lime"),
    GREEN(4, 0xFF35D483.toInt(), "Green"),
    BLUE(5, 0xFF5289FF.toInt(), "Blue"),
    CYAN(6, 0xFF29D8EC.toInt(), "Cyan"),
    PINK(7, 0xFFF577C8.toInt(), "Pink"),
    PURPLE(8, 0xFFB36FFF.toInt(), "Purple"),
    IVORY(9, 0xFFF1E7D5.toInt(), "Ivory"),
    SILVER(10, 0xFFB6C5D6.toInt(), "Silver"),
    SLATE(11, 0xFF778399.toInt(), "Slate"),
    // Recovered Garage paints
    GARAGE_ORIGINAL(12, 0xFFCFD0D1.toInt(), "Original"),
    GARAGE_MINT(13, 0xFF76CF8A.toInt(), "Mint"),
    GARAGE_BLUE(14, 0xFF8EB5FF.toInt(), "Blue"),
    GARAGE_AMBER(15, 0xFFF2C14E.toInt(), "Amber"),
    GARAGE_PURPLE(16, 0xFFCBA1FA.toInt(), "Purple"),
    GARAGE_GRAPHITE(17, 0xFF8995A1.toInt(), "Graphite"),
    GARAGE_COPPER(18, 0xFFC78962.toInt(), "Copper"),
    GARAGE_ICE(19, 0xFFA8DFEC.toInt(), "Ice"),
    GARAGE_CRIMSON(20, 0xFFE88088.toInt(), "Crimson"),
    GARAGE_LIME(21, 0xFFC5D779.toInt(), "Lime"),
    GARAGE_IVORY(22, 0xFFE3DCC9.toInt(), "Ivory"),
    GARAGE_INDIGO(23, 0xFF888DD9.toInt(), "Indigo"),
    GARAGE_ROSE(24, 0xFFD59AB4.toInt(), "Rose"),
    // Recovered Workshop paints
    WORKSHOP_VERMILION(25, 0xFFE94A41.toInt(), "Vermilion"),
    WORKSHOP_TANGERINE(26, 0xFFF39747.toInt(), "Tangerine"),
    WORKSHOP_SAFFRON(27, 0xFFEAB431.toInt(), "Saffron"),
    WORKSHOP_LEMON(28, 0xFFF2E560.toInt(), "Lemon"),
    WORKSHOP_CHARTREUSE(29, 0xFFB9DA4F.toInt(), "Chartreuse"),
    WORKSHOP_MOSS(30, 0xFF739650.toInt(), "Moss"),
    WORKSHOP_MINT(31, 0xFF8BDFAC.toInt(), "Mint"),
    WORKSHOP_JADE(32, 0xFF37BD89.toInt(), "Jade"),
    WORKSHOP_SEAFOAM(33, 0xFF79C6AD.toInt(), "Seafoam"),
    WORKSHOP_TURQUOISE(34, 0xFF3CC6CF.toInt(), "Turquoise"),
    WORKSHOP_ICE(35, 0xFFAEDEF4.toInt(), "Ice"),
    WORKSHOP_SKY(36, 0xFF71B9EB.toInt(), "Sky"),
    WORKSHOP_COBALT(37, 0xFF5287DE.toInt(), "Cobalt"),
    WORKSHOP_INDIGO(38, 0xFF706CC7.toInt(), "Indigo"),
    WORKSHOP_VIOLET(39, 0xFFA57DEC.toInt(), "Violet"),
    WORKSHOP_ORCHID(40, 0xFFCE85D6.toInt(), "Orchid"),
    WORKSHOP_ROSE(41, 0xFFED98BD.toInt(), "Rose"),
    WORKSHOP_BERRY(42, 0xFFC95C86.toInt(), "Berry"),
    WORKSHOP_PEARL(43, 0xFFDDE0D9.toInt(), "Pearl"),
    WORKSHOP_GRAPHITE(44, 0xFF75808F.toInt(), "Graphite"),
    // Recovered Dusk Workshop paints
    DUSK_VERMILION(45, 0xFF717F6C.toInt(), "Dusk Vermilion"),
    DUSK_TANGERINE(46, 0xFF76928C.toInt(), "Dusk Tangerine"),
    DUSK_SAFFRON(47, 0xFF699493.toInt(), "Dusk Saffron"),
    DUSK_LEMON(48, 0xFF82A1B0.toInt(), "Dusk Lemon"),
    DUSK_CHARTREUSE(49, 0xFF7088A9.toInt(), "Dusk Chartreuse"),
    DUSK_MOSS(50, 0xFF655F8E.toInt(), "Dusk Moss"),
    DUSK_MINT(51, 0xFF9777BD.toInt(), "Dusk Mint"),
    DUSK_JADE(52, 0xFF774EA9.toInt(), "Dusk Jade"),
    DUSK_SEAFOAM(53, 0xFF946BB3.toInt(), "Dusk Seafoam"),
    DUSK_TURQUOISE(54, 0xFF9B52BA.toInt(), "Dusk Turquoise"),
    DUSK_ICE(55, 0xFFC185CB.toInt(), "Dusk Ice"),
    DUSK_SKY(56, 0xFFB265BB.toInt(), "Dusk Sky"),
    DUSK_COBALT(57, 0xFFA64EA4.toInt(), "Dusk Cobalt"),
    DUSK_INDIGO(58, 0xFFA05595.toInt(), "Dusk Indigo"),
    DUSK_VIOLET(59, 0xFFBB6EA3.toInt(), "Dusk Violet"),
    DUSK_ORCHID(60, 0xFFB780A2.toInt(), "Dusk Orchid"),
    DUSK_ROSE(61, 0xFFB090A4.toInt(), "Dusk Rose"),
    DUSK_BERRY(62, 0xFF8E7581.toInt(), "Dusk Berry"),
    DUSK_PEARL(63, 0xFFBB98C7.toInt(), "Dusk Pearl"),
    DUSK_GRAPHITE(64, 0xFF855B91.toInt(), "Dusk Graphite"),
    // Classic effect colors
    CLASSIC_COPPER(65, 0xFFFFBC60.toInt(), "Copper"),
    CLASSIC_GLACIER(66, 0xFF83D6FF.toInt(), "Glacier"),
    CLASSIC_JADE(67, 0xFF75E3B9.toInt(), "Jade"),
    CLASSIC_LILAC(68, 0xFFD4ACFF.toInt(), "Lilac"),
    // Dusk classic effect colors
    DUSK_CLASSIC_COPPER(69, 0xFF849EA0.toInt(), "Dusk Copper"),
    DUSK_CLASSIC_GLACIER(70, 0xFFBF72CA.toInt(), "Dusk Glacier"),
    DUSK_CLASSIC_JADE(71, 0xFF9A6FC1.toInt(), "Dusk Jade"),
    DUSK_CLASSIC_LILAC(72, 0xFFCC8AB9.toInt(), "Dusk Lilac");

    val facet: Int = mix(color, 0xFFFFFFFF.toInt(), .25f)
    val shadow: Int = mix(color, 0xFF253139.toInt(), .37f)

    companion object {
        private const val LEGACY_SIZE = 12
        private const val PAINT_SALT = 0x415253454E414C50L
        val SIZE: Int get() = entries.size
        private val byId = entries.associateBy { it.id }

        fun fromId(id: Int): ArsenalPalette? = byId[id]

        fun roll(seed: Long): ArsenalPalette = entries[Rng(seed xor PAINT_SALT).int(0, entries.lastIndex)]

        fun forItem(item: ArsenalItem): ArsenalPalette {
            item.paletteId?.let { fromId(it) }?.let { return it }
            val number = item.id - 1
            // Freeze Build 98's derivation for old inventory and campaign snapshots.
            val index = ((number % LEGACY_SIZE) * 5 + (number / LEGACY_SIZE % LEGACY_SIZE) * 7) % LEGACY_SIZE
            return byId.getValue(index.toInt())
        }
    }
}
