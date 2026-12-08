package pl.lokaty.engine

import kotlin.system.exitProcess

private var failures = 0
private fun check(name: String, expected: Any?, actual: Any?) {
    if (expected != actual) { failures++; println("BŁĄD $name: oczekiwano $expected, jest $actual") } else println("ok   $name")
}

fun main() {
    check("brak strategii: śpi", MascotMood.SLEEPING, MascotModeler.mood(hasStrategy = false, online = true, loading = false))
    check("brak internetu: śpi", MascotMood.SLEEPING, MascotModeler.mood(hasStrategy = true, online = false, loading = false))
    check("brak obu: śpi", MascotMood.SLEEPING, MascotModeler.mood(false, false, false))
    check("strategia i internet: roślinka", MascotMood.GROWING, MascotModeler.mood(true, true, false))
    check("liczenie: aktywna", MascotMood.ACTIVE, MascotModeler.mood(false, false, true))
    check("liczenie ze strategią: aktywna", MascotMood.ACTIVE, MascotModeler.mood(true, true, true))
    if (failures > 0) { println("Błędów: $failures"); exitProcess(1) } else println("Wszystko ok")
}
