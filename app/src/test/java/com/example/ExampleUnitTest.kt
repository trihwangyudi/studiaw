package com.example

import org.junit.Assert.*
import org.junit.Test

/**
 * Example local unit test, which will execute on the development machine (host).
 *
 * See [testing documentation](http://d.android.com/tools/testing).
 */
class ExampleUnitTest {
  @Test
  fun addition_isCorrect() {
    assertEquals(4, 2 + 2)
  }

  @Test
  fun defaultLottieJson_isBalancedAnd40Seconds() {
    val file = java.io.File("src/main/assets/engine/default_lottie.json")
    assertTrue("default_lottie.json missing at ${file.absolutePath}", file.exists())
    val text = file.readText()
    assertTrue(text.contains("\"fr\": 30"))
    assertTrue(text.contains("\"op\": 1200"))
    assertTrue(text.contains("\"w\": 1280"))
    assertTrue(text.contains("\"h\": 720"))
    // Verify balanced braces/brackets outside strings
    var inStr = false
    var escaped = false
    val stack = ArrayDeque<Char>()
    for (ch in text) {
      if (escaped) { escaped = false; continue }
      if (ch == '\\' && inStr) { escaped = true; continue }
      if (ch == '"') { inStr = !inStr; continue }
      if (inStr) continue
      when (ch) {
        '{', '[' -> stack.addLast(ch)
        '}' -> {
          assertFalse("Unexpected }", stack.isEmpty())
          assertEquals('{', stack.removeLast())
        }
        ']' -> {
          assertFalse("Unexpected ]", stack.isEmpty())
          assertEquals('[', stack.removeLast())
        }
      }
    }
    assertTrue("Unclosed JSON delimiters: $stack", stack.isEmpty())
  }
}
