package io.xefy.classes

import com.intellij.codeInsight.daemon.LineMarkerInfo
import com.intellij.codeInsight.daemon.LineMarkerProvider
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.editor.markup.GutterIconRenderer
import com.intellij.openapi.util.TextRange
import com.intellij.openapi.wm.WindowManager
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiPlainText
import com.intellij.ui.ColorChooserService
import io.xefy.sdk.XefyIcons
import io.xefy.sdk.XefyProjectService
import io.xefy.sdk.XefySdkService
import java.awt.Color
import javax.swing.JPanel

class XefyColorGutterProvider : LineMarkerProvider {

    private val argbRegex = Regex("^0[xX][0-9a-fA-F_]{8}$")
    private val inlineArgbRegex = Regex("""\b0[xX][0-9a-fA-F_]{8}\b""")

    override fun getLineMarkerInfo(element: PsiElement): LineMarkerInfo<*>? {
        val file = element.containingFile ?: return null
        if (!file.name.endsWith(".psm")) return null
        if (element.firstChild != null || element is PsiPlainText) return null

        val text = element.text
        if (argbRegex.matches(text)) {
            val color = XefyIcons.parseArgbLiteral(text) ?: return null
            return createArgbMarker(element, element.textRange, text, color, file)
        }

        if (text.startsWith("\"") && text.endsWith("\"") && text.length >= 2) {
            return createClassSwatchMarker(element, element.textRange, text.substring(1, text.length - 1), file)
        }
        return null
    }

    override fun collectSlowLineMarkers(
        elements: MutableList<out PsiElement>,
        result: MutableCollection<in LineMarkerInfo<*>>,
    ) {
        for (element in elements) {
            if (element !is PsiPlainText) continue
            val file = element.containingFile ?: continue
            if (!file.name.endsWith(".psm")) continue
            val text = element.text
            for (m in inlineArgbRegex.findAll(text)) {
                val color = XefyIcons.parseArgbLiteral(m.value) ?: continue
                val range = TextRange(
                    element.textRange.startOffset + m.range.first,
                    element.textRange.startOffset + m.range.last + 1,
                )
                result.add(createArgbMarker(element, range, m.value, color, file))
            }
            val doc = PsiDocumentManager.getInstance(file.project).getDocument(file) ?: continue
            val svc = XefyProjectService.getInstance(file.project)
            for (lit in svc.classLiteralsForFile(file.virtualFile)) {
                val sLine = (lit.range.startLine - 1).coerceIn(0, doc.lineCount - 1)
                val sOff = (doc.getLineStartOffset(sLine) + (lit.range.startColumn - 1)).coerceIn(0, doc.textLength)
                val eOff = (sOff + lit.value.length + 2).coerceAtMost(doc.textLength)
                val marker = createClassSwatchMarker(element, TextRange(sOff, eOff), lit.value, file)
                if (marker != null) result.add(marker)
            }
        }
    }

    private fun createArgbMarker(
        element: PsiElement,
        range: TextRange,
        literalText: String,
        color: Color,
        file: PsiFile,
    ): LineMarkerInfo<PsiElement> {
        return LineMarkerInfo(
            element,
            range,
            XefyIcons.swatchIcon(color),
            { "Xefy colour: $literalText (click to pick colour)" },
            { mouseEvent, elt ->
                val project = elt.project
                val parent = mouseEvent.component
                    ?: WindowManager.getInstance().suggestParentWindow(project)
                    ?: JPanel()
                val picked = ColorChooserService.getInstance().showDialog(
                    project,
                    parent,
                    "Pick ARGB Colour",
                    color,
                    true,
                )
                if (picked != null) {
                    val doc = PsiDocumentManager.getInstance(project).getDocument(file) ?: return@LineMarkerInfo
                    val replacement = XefyIcons.formatArgbLiteral(picked)
                    WriteCommandAction.runWriteCommandAction(project) {
                        doc.replaceString(range.startOffset, range.endOffset, replacement)
                    }
                }
            },
            GutterIconRenderer.Alignment.LEFT,
            { "Xefy colour literal" },
        )
    }

    private fun createClassSwatchMarker(
        element: PsiElement,
        range: TextRange,
        innerClasses: String,
        file: PsiFile,
    ): LineMarkerInfo<PsiElement>? {
        val project = file.project
        val svc = XefyProjectService.getInstance(project)
        val doc = PsiDocumentManager.getInstance(project).getDocument(file) ?: return null
        val (line1, col1) = XefyClassStrings.lineAndCol1Based(doc, range.startOffset + 1)
        svc.findClassLiteralAt(file.virtualFile, line1, col1) ?: return null
        val vocab = (svc.getVocabulary() as? XefySdkService.SdkResult.Ok)?.value ?: return null

        for (tok in innerClasses.split(Regex("\\s+"))) {
            if (tok.isEmpty()) continue
            val parsed = XefyClassStrings.parseToken(tok)
            val colors = XefyClassStrings.resolveColor(parsed, vocab) ?: continue
            val icon = XefyIcons.swatchIcon(colors.first, colors.second)
            val tip = XefyClassStrings.describeToken(tok, vocab) ?: tok
            return LineMarkerInfo(
                element,
                range,
                icon,
                { "$tok — $tip" },
                null,
                GutterIconRenderer.Alignment.LEFT,
                { "Tint colour swatch" },
            )
        }
        return null
    }
}
