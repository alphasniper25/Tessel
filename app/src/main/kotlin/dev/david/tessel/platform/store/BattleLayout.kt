package dev.david.tessel.platform.store

data class ButtonPlacement(val x:Float,val y:Float,val scale:Float=1f) {
    companion object {
        const val MIN_SCALE=.85f
        const val MAX_SCALE=1.8f
        fun encode(layout:Map<BattleButton,ButtonPlacement>) = layout.map { (id,p) -> "${id.name},${p.x},${p.y},${p.scale}" }.toSet()
        fun decode(rows:Set<String>):Map<BattleButton,ButtonPlacement> = buildMap {
            for(row in rows){
                val fields=row.split(',')
                if(fields.size!=4)continue
                val id=BattleButton.entries.find{it.name==fields[0]} ?: continue
                val x=fields[1].toFloatOrNull() ?: continue
                val y=fields[2].toFloatOrNull() ?: continue
                val scale=fields[3].toFloatOrNull() ?: continue
                if(x in 0f..1f && y in 0f..1f && scale in MIN_SCALE..MAX_SCALE) put(id,ButtonPlacement(x,y,scale))
            }
        }
    }
}

enum class BattleButton(val title:String,val default:ButtonPlacement){
    PAUSE("Pause",ButtonPlacement(.98f,.02f)),
    ABILITY("Ability",ButtonPlacement(.98f,.24f)),
    TANK("Tank mode",ButtonPlacement(.80f,.04f)),
    DRONES("Drone mode",ButtonPlacement(.64f,.04f))
}
