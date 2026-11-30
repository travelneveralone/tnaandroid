package android.content
import java.io.InputStream
open class AssetManager { open fun open(name: String): InputStream = throw UnsupportedOperationException() }
interface SharedPreferences {
    fun getStringSet(k: String, d: Set<String>?): Set<String>?
    fun edit(): Editor
    interface Editor { fun putStringSet(k: String, v: Set<String>): Editor; fun clear(): Editor; fun apply() }
}
open class Context {
    open val assets: AssetManager = AssetManager()
    open fun getSharedPreferences(name: String, mode: Int): SharedPreferences = throw UnsupportedOperationException()
    companion object { const val MODE_PRIVATE = 0 }
}
