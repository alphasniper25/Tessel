package dev.david.tessel.platform.store

enum class ButtonForm(val title:String){CIRCLE("Circle"),RECTANGLE("Rectangle"),PILL("Pill"),BENT("Bent pill")}
data class ButtonPlacement(val x:Float,val y:Float,val scale:Float=1f,val form:ButtonForm=ButtonForm.CIRCLE,val angle:Int=0) {
    fun nextForm()=copy(form=ButtonForm.entries[(form.ordinal+1)%ButtonForm.entries.size],angle=0)
    fun rotate()=copy(angle=(angle+1)%8)
    fun doubleTap()=if(form==ButtonForm.BENT && angle<7)rotate() else nextForm()

    companion object {
        const val MIN_SCALE=.85f
        const val MAX_SCALE=1.8f
        fun encode(layout:Map<BattleButton,ButtonPlacement>) = layout.map { (id,p) -> "${id.name},${p.x},${p.y},${p.scale},${p.form.name},${p.angle}" }.toSet()
        fun decode(rows:Set<String>):Map<BattleButton,ButtonPlacement> = buildMap {
            for(row in rows){
                val fields=row.split(',')
                if(fields.size!=4 && fields.size!=6)continue
                val id=BattleButton.entries.find{it.name==fields[0]} ?: continue
                val x=fields[1].toFloatOrNull() ?: continue
                val y=fields[2].toFloatOrNull() ?: continue
                val scale=fields[3].toFloatOrNull() ?: continue
                val form=if(fields.size==4)ButtonForm.CIRCLE else ButtonForm.entries.find{it.name==fields[4]} ?: continue
                val angle=if(fields.size==4)0 else fields[5].toIntOrNull()?.takeIf{it in 0..7} ?: continue
                if(x in 0f..1f && y in 0f..1f && scale in MIN_SCALE..MAX_SCALE) put(id,ButtonPlacement(x,y,scale,form,angle))
            }
        }
    }
}

enum class BattleButton(val title:String,val default:ButtonPlacement){
    PAUSE("Pause",ButtonPlacement(.98f,.02f)),
    ABILITY("Ability",ButtonPlacement(.98f,.24f)),
    ATTACK("Attack",ButtonPlacement(.76f,.38f)),
    FOCUS("Focus",ButtonPlacement(.86f,.31f)),
    GUARD("Guard",ButtonPlacement(.96f,.42f))
}
