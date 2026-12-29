package io.github.stephenjoy98.pulse.touch

/** Android's setting of which accessibility services are on: "package/class" of each, with colons between. */
object AccessibilityList {
    /** [list] (as `settings get` prints it, so "null" for none) with [service] in it, everything else as it was. */
    fun with(list: String, service: String): String {
        val on = list.trim().takeIf { it != "null" }.orEmpty().split(':').filter { it.isNotEmpty() }
        // Android also writes a class inside the package without the package's name: "a.b/.C".
        val short = service.substringBefore('/') + "/" + service.substringAfter('/').removePrefix(service.substringBefore('/'))
        return (if (service in on || short in on) on else on + service).joinToString(":")
    }
}
