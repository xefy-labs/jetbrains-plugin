package io.xefy.config

import com.intellij.codeInsight.intention.IntentionAction
import com.intellij.lang.annotation.AnnotationHolder
import com.intellij.lang.annotation.ExternalAnnotator
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.openapi.editor.Document
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.TextRange
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.PsiFile
import io.xefy.sdk.XefyCheckReport
import io.xefy.sdk.XefyDiagnostic
import io.xefy.sdk.XefyProjectService
import io.xefy.sdk.XefySdkService
import io.xefy.sdk.XefyTextRange

data class XfCheckInput(
    val file: PsiFile,
    val relativePath: String,
    val text: String,
)

class XefyExternalAnnotator : ExternalAnnotator<XfCheckInput, XefyCheckReport>() {

    override fun collectInformation(file: PsiFile): XfCheckInput? {
        val project = file.project
        val svc = XefyProjectService.getInstance(project)
        if (!svc.isXefyProject()) return null
        val name = file.name
        if (!name.endsWith(".xf") && !name.endsWith(".psm")) return null
        val rel = svc.relativePath(file.virtualFile) ?: name
        return XfCheckInput(file, rel, file.text)
    }

    override fun doAnnotate(collectedInfo: XfCheckInput): XefyCheckReport? {
        val project = collectedInfo.file.project
        val svc = XefyProjectService.getInstance(project)
        svc.checkReportOverride?.let { return it }
        return when (val res = XefySdkService.getInstance(project).runCheck(collectedInfo.relativePath, collectedInfo.text)) {
            is XefySdkService.SdkResult.Ok -> {
                svc.scheduleRefresh()
                res.value
            }
            is XefySdkService.SdkResult.Unavailable -> null
        }
    }

    override fun apply(file: PsiFile, annotationResult: XefyCheckReport?, holder: AnnotationHolder) {
        if (annotationResult == null) return
        val doc = PsiDocumentManager.getInstance(file.project).getDocument(file) ?: return
        val svc = XefyProjectService.getInstance(file.project)
        val rel = svc.relativePath(file.virtualFile) ?: file.name

        for (diag in annotationResult.diagnostics) {
            if (!XefyProjectService.pathsMatch(diag.file, rel)) continue
            val range = toTextRange(doc, diag.range) ?: continue
            val sev = when (diag.severity.lowercase()) {
                "error" -> HighlightSeverity.ERROR
                "warning" -> HighlightSeverity.WARNING
                else -> HighlightSeverity.WEAK_WARNING
            }
            val builder = holder.newAnnotation(sev, "${diag.message} [${diag.code}]").range(range)
            if (!diag.replacement.isNullOrEmpty()) {
                builder.withFix(XefyReplaceDiagnosticQuickFix(diag))
            }
            builder.create()
        }
    }

    companion object {
        fun toTextRange(doc: Document, r: XefyTextRange): TextRange? {
            if (doc.lineCount == 0) return null
            val sLine = (r.startLine - 1).coerceIn(0, doc.lineCount - 1)
            val eLine = (r.endLine - 1).coerceIn(0, doc.lineCount - 1)
            val sOff = (doc.getLineStartOffset(sLine) + (r.startColumn - 1)).coerceIn(0, doc.textLength)
            val eOff = (doc.getLineStartOffset(eLine) + (r.endColumn - 1)).coerceIn(sOff, doc.textLength)
            return if (eOff > sOff) TextRange(sOff, eOff) else TextRange(sOff, (sOff + 1).coerceAtMost(doc.textLength))
        }
    }
}

class XefyReplaceDiagnosticQuickFix(private val diagnostic: XefyDiagnostic) : IntentionAction {
    override fun getText(): String = "Replace with '${diagnostic.replacement}'"
    override fun getFamilyName(): String = "Xefy"
    override fun isAvailable(project: Project, editor: Editor?, file: PsiFile?): Boolean =
        !diagnostic.replacement.isNullOrEmpty() && file != null

    override fun invoke(project: Project, editor: Editor?, file: PsiFile?) {
        val rep = diagnostic.replacement ?: return
        val doc = editor?.document ?: PsiDocumentManager.getInstance(project).getDocument(file ?: return) ?: return
        val range = XefyExternalAnnotator.toTextRange(doc, diagnostic.range) ?: return
        doc.replaceString(range.startOffset, range.endOffset, rep)
    }

    override fun startInWriteAction(): Boolean = true
}
