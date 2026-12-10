package io.xefy

import com.intellij.codeInsight.completion.CompletionType
import com.intellij.codeInsight.template.impl.TemplateSettings
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.psi.codeStyle.CodeStyleManager
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.xefy.classes.XefyClassDocumentationProvider
import io.xefy.classes.XefyColorGutterProvider
import io.xefy.classes.XefySortClassesIntention
import io.xefy.config.XfBlockElement
import io.xefy.config.XfFile
import io.xefy.config.XfFoldingBuilder
import io.xefy.config.XefyExternalAnnotator
import io.xefy.run.XefyConsoleFilter
import io.xefy.sdk.XefyJsonParser
import io.xefy.sdk.XefyProjectService
import io.xefy.sdk.XefySdkService
import java.nio.file.Path

class XefyPlatformTests : BasePlatformTestCase() {

    private fun readFixture(name: String): String {
        val stream = javaClass.classLoader.getResourceAsStream("ide/$name")
            ?: error("Missing test fixture ide/$name")
        return stream.bufferedReader().use { it.readText() }
    }

    override fun setUp() {
        super.setUp()
        val svc = XefyProjectService.getInstance(project)
        svc.schemaOverride = XefyJsonParser.parseSchema(readFixture("schema.json"))
        svc.vocabularyOverride = XefyJsonParser.parseVocabulary(readFixture("vocabulary.json"))
        svc.checkReportOverride = XefyJsonParser.parseCheckReport(readFixture("check.json"))
        svc.assetsReportOverride = XefyJsonParser.parseAssetsReport(readFixture("assets.json"))
    }

    fun testConfigXfParsingFormattingFoldingAndSchemaCompletion() {
        val file = myFixture.configureByText(
            "config.xf",
            """
            app {
            name="notes"
            }
            theme {
                preset = <caret>
            }
            """.trimIndent(),
        )
        assertTrue(file is XfFile)
        val blocks = com.intellij.psi.util.PsiTreeUtil.findChildrenOfType(file, XfBlockElement::class.java)
        assertEquals(2, blocks.size)

        val regions = XfFoldingBuilder().buildFoldRegions(file, myFixture.editor.document, false)
        assertEquals(2, regions.size)

        val items = myFixture.complete(CompletionType.BASIC)
        val strings = items?.map { it.lookupString } ?: emptyList()
        assertTrue(strings.contains("\"porcelain\""))
        assertTrue(strings.contains("\"graphite\""))
        assertTrue(strings.contains("\"signal\""))

        WriteCommandAction.runWriteCommandAction(project) {
            CodeStyleManager.getInstance(project).reformat(file)
        }
        assertTrue(file.text.contains("    name = \"notes\""))
    }

    fun testClassStringCompletionDocSortIntentionAndColorGutter() {
        val psmFile = myFixture.configureByText(
            "main.psm",
            """
            // Sample Xefy screen used for recording E4 IDE JSON outputs.

            let CARD = "p-4 bg-surface <caret>rounded-lg border"

            fn SampleScreen(scope: Scope) {
                Column(scope, CARD, |scope: Scope| {
                    Image(scope, "assets/logo.png", "w-8 h-8")
                    Image(scope, "assets/missing.png", "w-8 h-8")
                    Text(scope, tr(scope, "greeting"), "text-lg font-semibold")
                    Text(scope, tr(scope, "missing_title"), "text-sm text-muted")
                    Row(scope, "gap-2 justify-end", |scope: Scope| {
                        Button(scope, "Save", "bg-primry text-on-primary")
                    })
                })
            }
            """.trimIndent(),
        )

        // Check line 3 (CARD) has class literal match and completion
        val report = XefyProjectService.getInstance(project).getCheckReport()!!
        assertEquals("Column", report.classLiterals[0].composable)
        val completionItems = myFixture.complete(CompletionType.BASIC)?.map { it.lookupString } ?: emptyList()
        assertTrue(
            "Expected Tint completions, got: $completionItems",
            completionItems.any { it.startsWith("p-") || it == "hover:" },
        )

        // Check external annotator maps recorded diagnostics into range
        val range = XefyExternalAnnotator.toTextRange(
            myFixture.getDocument(psmFile),
            report.diagnostics[2].range,
        )
        assertNotNull(range)
        assertTrue(range!!.endOffset > range.startOffset)

        // Check hover doc on p-4
        val elt = psmFile.findElementAt(psmFile.text.indexOf("p-4"))
        val doc = XefyClassDocumentationProvider().generateDoc(elt, elt)
        assertNotNull(doc)
        assertTrue(doc!!.contains("16px"))

        // Sort intention availability check
        val sortAction = XefySortClassesIntention()
        assertEquals("Sort Tint classes into canonical order", sortAction.text)
        assertTrue(sortAction.isAvailable(project, myFixture.editor, psmFile))

        // Color gutter marker for 0xAARRGGBB literal
        myFixture.configureByText("colors.psm", "let C = 0xFF2D68FA\n")
        val markers = myFixture.findAllGutters()
        assertTrue("Expected gutter colour swatch for 0xFF2D68FA", markers.isNotEmpty())
    }

    fun testConsoleFilterCreatesHyperlinkForPsmAndXfLocations() {
        myFixture.addFileToProject("src/main.psm", "fn main() {}\n")
        myFixture.addFileToProject("config.xf", "app {\n  name = \"demo\"\n}\n")
        val filter = XefyConsoleFilter(project)

        val r1 = filter.applyFilter("error[P4001]: bad call\n  --> src/main.psm:1:4\n", 45)
        assertNotNull(r1)
        assertEquals(1, r1!!.resultItems.size)

        val r2 = filter.applyFilter("config.xf:2:3: error", 20)
        assertNotNull(r2)
        assertEquals(1, r2!!.resultItems.size)
    }

    fun testLiveTemplatesIncludeXefyComposables() {
        val settings = TemplateSettings.getInstance()
        for (name in listOf("col", "row", "box", "btn", "txt", "comp")) {
            assertNotNull("Expected live template '$name'", settings.getTemplate(name, "Xefy"))
        }
    }

    fun testOptionalLiveSdkIntegrationWhenXefyHomeSet() {
        val xefyHome = System.getProperty("xefy.home") ?: return
        val sdk = XefySdkService.getInstance(project)
        assertTrue(XefySdkService.isValidSdkHome(Path.of(xefyHome)))
        if (sdk.resolveExecutable() != null) {
            val info = sdk.getInfo()
            assertTrue(info is XefySdkService.SdkResult.Ok)
        }
    }
}
