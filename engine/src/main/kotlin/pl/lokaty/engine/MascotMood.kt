package pl.lokaty.engine

enum class MascotMood { SLEEPING, ACTIVE, GROWING }

/**
 * Nastrój maskotki Piggo: śpi, gdy nie ma wybranej strategii albo brak internetu (pokazujemy zapisane dane);
 * aktywna z roślinką z monet, gdy strategia jest wybrana i dane są świeże; sama aktywna, gdy aplikacja właśnie liczy.
 */
object MascotModeler {
    fun mood(hasStrategy: Boolean, online: Boolean, loading: Boolean): MascotMood = when {
        loading -> MascotMood.ACTIVE
        !online || !hasStrategy -> MascotMood.SLEEPING
        else -> MascotMood.GROWING
    }
}
