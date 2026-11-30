// Test-harness stubs: just enough android/compose/org.json surface for the
// pure TNA files to compile on a plain JVM. Never shipped.
@file:Suppress("unused")
package androidx.compose.ui
interface Alignment
data class BiasAlignment(val horizontalBias: Float, val verticalBias: Float) : Alignment
