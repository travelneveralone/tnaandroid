package androidx.compose.runtime
import kotlin.reflect.KProperty
interface State<T> { val value: T }
interface MutableState<T> : State<T> { override var value: T }
private class Box<T>(override var value: T) : MutableState<T>
fun <T> mutableStateOf(value: T): MutableState<T> = Box(value)
operator fun <T> State<T>.getValue(thisObj: Any?, property: KProperty<*>): T = value
operator fun <T> MutableState<T>.setValue(thisObj: Any?, property: KProperty<*>, value: T) { this.value = value }
