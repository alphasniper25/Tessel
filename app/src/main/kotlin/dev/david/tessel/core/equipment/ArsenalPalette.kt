package dev.david.tessel.core.equipment

import dev.david.tessel.design.mix

/** Stable visual IDs shared by individual equipment and Featured rotations. */
enum class ArsenalPalette(val id: Int, val color: Int) {
    RED(0, 0xFFF04A56.toInt()),
    ORANGE(1, 0xFFFF893F.toInt()),
    YELLOW(2, 0xFFFFCE44.toInt()),
    LIME(3, 0xFF9AE842.toInt()),
    GREEN(4, 0xFF35D483.toInt()),
    BLUE(5, 0xFF5289FF.toInt()),
    CYAN(6, 0xFF29D8EC.toInt()),
    PINK(7, 0xFFF577C8.toInt()),
    PURPLE(8, 0xFFB36FFF.toInt()),
    IVORY(9, 0xFFF1E7D5.toInt()),
    SILVER(10, 0xFFB6C5D6.toInt()),
    SLATE(11, 0xFF778399.toInt());

    val facet: Int = mix(color, 0xFFFFFFFF.toInt(), .25f)
    val shadow: Int = mix(color, 0xFF253139.toInt(), .37f)

    companion object {
        const val SIZE = 12

        fun fromId(id: Int): ArsenalPalette? = entries.getOrNull(id)?.takeIf { it.id == id }

        fun forItem(item: ArsenalItem): ArsenalPalette {
            item.paletteId?.let { fromId(it) }?.let { return it }
            val number = item.id - 1
            // Mix adjacent IDs and more significant digits while keeping old items stable across reloads.
            val index = ((number % SIZE) * 5 + (number / SIZE % SIZE) * 7) % SIZE
            return entries[index.toInt()]
        }
    }
}
