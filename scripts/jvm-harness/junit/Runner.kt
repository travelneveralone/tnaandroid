import java.lang.reflect.InvocationTargetException

fun main(args: Array<String>) {
    var pass = 0; var fail = 0
    for (name in args) {
        val cls = Class.forName(name)
        val befores = cls.methods.filter { it.isAnnotationPresent(org.junit.Before::class.java) }
        for (m in cls.methods.filter { it.isAnnotationPresent(org.junit.Test::class.java) }.sortedBy { it.name }) {
            val inst = cls.getDeclaredConstructor().newInstance()
            try { befores.forEach { it.invoke(inst) }; m.invoke(inst); pass++ }
            catch (e: InvocationTargetException) { fail++; println("FAIL ${cls.simpleName}.${m.name}: ${e.targetException}") }
        }
    }
    println("pass=$pass fail=$fail")
    if (fail > 0) System.exit(1)
}
