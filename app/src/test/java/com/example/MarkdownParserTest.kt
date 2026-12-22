package com.example

import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import com.example.ui.components.cleanMathNotation
import com.example.ui.components.parseMarkdown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownParserTest {

    @Test
    fun `cleanMathNotation strips LaTeX delimiters while keeping currency`() {
        assertEquals("Na^+ and K^+", cleanMathNotation("\$Na^+\$ and \$K^+\$"))
        assertEquals("x → y ≥ 0", cleanMathNotation("\$x\$ \\rightarrow \$y\$ \\geq 0"))
        assertEquals("a + b = c", cleanMathNotation("\$\$a + b = c\$\$"))
        assertEquals("Costs \$50 to \$100", cleanMathNotation("Costs \$50 to \$100"))
    }

    @Test
    fun `parseMarkdown handles headings bullets bold italic and unclosed markers`() {
        val parsed = parseMarkdown("# Title\n- **Bold** and *italic* and *unclosed")
        val text = parsed.text

        assertTrue(text.contains("Title"))
        assertTrue(text.contains("• Bold and italic and *unclosed"))
        assertEquals(
            FontWeight.Bold,
            parsed.spanStyles.first { it.start == 0 }.item.fontWeight
        )
        assertTrue(parsed.spanStyles.any { it.item.fontWeight == FontWeight.SemiBold })
        assertTrue(parsed.spanStyles.any { it.item.fontStyle == FontStyle.Italic })
    }
}
