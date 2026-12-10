package io.xefy.classes

import com.intellij.codeInsight.intention.IntentionAction
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.TextRange
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.PsiFile
import io.xefy.sdk.XefyProjectService
import io.xefy.sdk.XefySdkService

class XefySortClassesIntention : IntentionAction {

    override fun getText(): String = "Sort Tint classes into canonical order"

    override fun getFamilyName(): String = "Xefy"

    override fun isAvailable(project: Project, editor: Editor?, file: PsiFile?): Boolean {
        if (editor == null || file == null || !file.name.endsWith(".psm")) return false
        val svc = XefyProjectService.getInstance(project)
        val doc = editor.document
        val (line1, col1) = XefyClassStrings.lineAndCol1Based(doc, editor.caretModel.offset)
        val lit = svc.findClassLiteralAt(file.virtualFile, line1, col1) ?: return false
        val vocab = (svc.getVocabulary() as? XefySdkService.SdkResult.Ok)?.value
        return XefyClassStrings.sortClasses(lit.value, vocab) != lit.value.trim()
    }

    override fun invoke(project: Project, editor: Editor?, file: PsiFile?) {
        if (editor == null || file == null) return
        val doc = editor.document
        val svc = XefyProjectService.getInstance(project)
        val (line1, col1) = XefyClassStrings.lineAndCol1Based(doc, editor.caretModel.offset)
        val lit = svc.findClassLiteralAt(file.virtualFile, line1, col1) ?: return
        val vocab = (svc.getVocabulary() as? XefySdkService.SdkResult.Ok)?.value
        val sorted = XefyClassStrings.sortClasses(lit.value, vocab)

        val sLine = (lit.range.startLine - 1).coerceIn(0, doc.lineCount - 1)
        val eLine = (lit.range.endLine - 1).coerceIn(0, doc.lineCount - 1)
        val sOff = (doc.getLineStartOffset(sLine) + (lit.range.startColumn - 1)).coerceIn(0, doc.textLength)
        val eOff = (doc.getLineStartOffset(eLine) + (lit.range.endColumn - 1)).coerceIn(sOff, doc.textLength)
        val raw = doc.getText(TextRange(sOff, eOff))
        val replacement = if (raw.startsWith("\"") && raw.endsWith("\"")) "\"$sorted\"" else sorted
        doc.replaceString(sOff, eOff, replacement)
        PsiDocumentManager.getInstance(project).commitDocument(doc)
    }

    override fun startInWriteAction(): Boolean = true
}
