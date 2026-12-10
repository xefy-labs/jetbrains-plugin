package io.xefy

import io.xefy.classes.XefyClassStrings
import io.xefy.config.XfLexer
import io.xefy.config.XfTypes
import io.xefy.run.XefyRunProfileState
import io.xefy.sdk.XefyIcons
import io.xefy.sdk.XefyJsonParser
import io.xefy.sdk.XefyProtocolException
import org.junit.Assert.*
import org.junit.Test
import java.awt.Color

class XefyUnitTests {

    private fun readFixture(name: String): String {
        val stream = javaClass.classLoader.getResourceAsStream("ide/$name")
            ?: error("Missing test fixture ide/$name")
        return stream.bufferedReader().use { it.readText() }
    }

    @Test
    fun parsesRecordedIdeInfoSchemaVocabularyAssetsAndCheck() {
        val info = XefyJsonParser.parseInfo(readFixture("info.json"))
        assertEquals(1, info.protocol)
        assertEquals("0.1.0", info.version)
        assertTrue(info.features.contains("vocabulary"))

        val schema = XefyJsonParser.parseSchema(readFixture("schema.json"))
        assertEquals(1, schema.protocol)
        val app = schema.findBlock("app")
        assertNotNull(app)
        assertTrue(app!!.required)
        assertNotNull(schema.findBlockPath(listOf("targets", "macos", "signing")))

        val vocab = XefyJsonParser.parseVocabulary(readFixture("vocabulary.json"))
        assertEquals(1, vocab.protocol)
        assertEquals("porcelain", vocab.theme.preset)
        assertEquals(15, vocab.theme.colors.size)
        assertEquals("#2D68FA", vocab.findColor("primary")?.light)
        assertTrue(vocab.utilities.any { it.name == "p" && it.valueKind == "spacing" })

        val assets = XefyJsonParser.parseAssetsReport(readFixture("assets.json"))
        assertEquals(1, assets.assets.size)
        assertEquals("assets/logo.png", assets.assets[0].key)
        assertEquals(2, assets.strings.size)
        assertEquals("greeting", assets.strings[0].key)

        val check = XefyJsonParser.parseCheckReport(readFixture("check.json"))
        assertEquals(3, check.diagnostics.size)
        assertEquals("bg-primary", check.diagnostics[2].replacement)
        assertEquals(7, check.classLiterals.size)
        assertEquals("Column", check.classLiterals[0].composable)
    }

    @Test(expected = XefyProtocolException::class)
    fun rejectsUnsupportedProtocolMajorVersion() {
        XefyJsonParser.parseInfo("""{"protocol":2,"version":"2.0.0","sdkPath":"","features":[]}""")
    }

    @Test
    fun resolvesTintClassesColorsAndCanonicalSortOrder() {
        val vocab = XefyJsonParser.parseVocabulary(readFixture("vocabulary.json"))

        val padDesc = XefyClassStrings.describeToken("p-4", vocab)
        assertNotNull(padDesc)
        assertTrue(padDesc!!.contains("16px"))

        val bgDesc = XefyClassStrings.describeToken("hover:bg-primary-hover", vocab)
        assertNotNull(bgDesc)
        assertTrue(bgDesc!!.contains("#1F5AEB"))
        assertTrue(bgDesc.contains("#8AAEFF"))

        val arbColor = XefyClassStrings.resolveColor(XefyClassStrings.parseToken("bg-[#7D73FF]"), vocab)
        assertNotNull(arbColor)
        assertEquals(Color(0x7D, 0x73, 0xFF), arbColor!!.first)
        assertNull(arbColor.second)

        val sorted = XefyClassStrings.sortClasses(
            "hover:bg-primary-hover text-sm p-4 w-full bg-primary p-4 rounded-lg",
            vocab,
        )
        assertEquals("w-full p-4 bg-primary rounded-lg text-sm hover:bg-primary-hover", sorted)
    }

    @Test
    fun parsesAndFormatsArgbLiterals() {
        val c = XefyIcons.parseArgbLiteral("0x802D68FA")
        assertNotNull(c)
        assertEquals(0x80, c!!.alpha)
        assertEquals(0x2D, c.red)
        assertEquals(0x68, c.green)
        assertEquals(0xFA, c.blue)
        assertEquals("0x802D68FA", XefyIcons.formatArgbLiteral(c))
        assertNull(XefyIcons.parseArgbLiteral("0x1234"))
    }

    @Test
    fun lexesConfigXfTokens() {
        val src = """
            // header
            # hash comment
            app {
                name = "demo"
                width = 960
                resizable = true
            }
        """.trimIndent()
        val lexer = XfLexer()
        lexer.start(src, 0, src.length, 0)
        val tokens = mutableListOf<Pair<String, String>>()
        while (lexer.tokenType != null) {
            val tt = lexer.tokenType!!
            if (tt != com.intellij.psi.TokenType.WHITE_SPACE) {
                tokens.add(tt.toString() to src.substring(lexer.tokenStart, lexer.tokenEnd))
            }
            lexer.advance()
        }
        assertEquals(XfTypes.COMMENT.toString(), tokens[0].first)
        assertEquals(XfTypes.COMMENT.toString(), tokens[1].first)
        assertTrue(tokens.any { it.first == XfTypes.STRING.toString() && it.second == "\"demo\"" })
        assertTrue(tokens.any { it.first == XfTypes.NUMBER.toString() && it.second == "960" })
        assertTrue(tokens.any { it.first == XfTypes.BOOLEAN.toString() && it.second == "true" })
    }

    @Test
    fun buildsRunArgumentsForRunBuildAndBundle() {
        assertEquals(
            listOf("run", "--release", "--", "--frames", "10"),
            XefyRunProfileState.buildArguments("run", true, "", "--frames 10"),
        )
        assertEquals(
            listOf("build", "--release"),
            XefyRunProfileState.buildArguments("build", true, "", ""),
        )
        assertEquals(
            listOf("bundle", "--target", "macos"),
            XefyRunProfileState.buildArguments("bundle", false, "macos", ""),
        )
    }
}
