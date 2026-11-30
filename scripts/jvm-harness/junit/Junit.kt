// Test-harness only (scripts/jvm-tests.sh): a minimal org.junit for a plain JVM.
package org.junit

@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.FUNCTION)
annotation class Test

@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.FUNCTION)
annotation class Before

object Assert {
    @JvmStatic fun fail(message: String? = null): Nothing = throw AssertionError(message ?: "fail")
    @JvmStatic fun assertTrue(c: Boolean) { if (!c) throw AssertionError("expected true") }
    @JvmStatic fun assertTrue(m: String?, c: Boolean) { if (!c) throw AssertionError(m) }
    @JvmStatic fun assertFalse(c: Boolean) { if (c) throw AssertionError("expected false") }
    @JvmStatic fun assertFalse(m: String?, c: Boolean) { if (c) throw AssertionError(m) }
    @JvmStatic fun assertNull(v: Any?) { if (v != null) throw AssertionError("expected null, was $v") }
    @JvmStatic fun assertNull(m: String?, v: Any?) { if (v != null) throw AssertionError("$m: expected null, was $v") }
    @JvmStatic fun assertNotNull(v: Any?) { if (v == null) throw AssertionError("expected not null") }
    @JvmStatic fun assertNotNull(m: String?, v: Any?) { if (v == null) throw AssertionError(m) }
    @JvmStatic fun assertEquals(e: Any?, a: Any?) { if (e != a) throw AssertionError("expected <$e> but was <$a>") }
    @JvmStatic fun assertEquals(m: String?, e: Any?, a: Any?) { if (e != a) throw AssertionError("$m: expected <$e> but was <$a>") }
    @JvmStatic fun assertEquals(e: Double, a: Double, d: Double) { if (Math.abs(e - a) > d) throw AssertionError("expected <$e> but was <$a>") }
    @JvmStatic fun assertEquals(e: Float, a: Float, d: Float) { if (Math.abs(e - a) > d) throw AssertionError("expected <$e> but was <$a>") }
    @JvmStatic fun assertEquals(m: String?, e: Float, a: Float, d: Float) { if (Math.abs(e - a) > d) throw AssertionError("$m: expected <$e> but was <$a>") }
    @JvmStatic fun assertEquals(m: String?, e: Double, a: Double, d: Double) { if (Math.abs(e - a) > d) throw AssertionError("$m: expected <$e> but was <$a>") }
    @JvmStatic fun assertEquals(e: Long, a: Long) { if (e != a) throw AssertionError("expected <$e> but was <$a>") }
    @JvmStatic fun assertEquals(m: String?, e: Long, a: Long) { if (e != a) throw AssertionError("$m: expected <$e> but was <$a>") }
    @JvmStatic fun assertNotEquals(e: Any?, a: Any?) { if (e == a) throw AssertionError("expected not <$e>") }
    @JvmStatic fun assertNotEquals(m: String?, e: Any?, a: Any?) { if (e == a) throw AssertionError("$m: expected not <$e>") }
}
