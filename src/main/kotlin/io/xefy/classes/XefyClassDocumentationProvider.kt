package io.xefy.classes

import com.intellij.lang.documentation.AbstractDocumentationProvider
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import io.xefy.sdk.XefyProjectService
import io.xefy.sdk.XefySdkService

class XefyClassDocumentationProvider : AbstractDocumentationProvider() {

    override fun getQuickNavigateInfo(element: PsiElement?, originalElement: PsiElement?): String? {
        return generateDoc(element, originalElement)
    }

    override fun generateDoc(element: PsiElement?, originalElement: PsiElement?): String? {
        val target = originalElement ?: element ?: return null
        val file: PsiFile = target.containingFile ?: return null
        if (!file.name.endsWith(".psm")) return null

        val project = file.project
        val svc = XefyProjectService.getInstance(project)
        val doc = PsiDocumentManager.getInstance(project).getDocument(file) ?: return null
        val offset = target.textRange.startOffset
        val (line1, col1) = XefyClassStrings.lineAndCol1Based(doc, offset)
        val literal = svc.findClassLiteralAt(file.virtualFile, line1, col1) ?: return null
        val vocab = (svc.getVocabulary() as? XefySdkService.SdkResult.Ok)?.value ?: return null

        val rawText = target.text.trim('"')
        val offsetInToken = (offset - target.textRange.startOffset).coerceAtLeast(0)
        val (_, tok) = XefyClassStrings.tokenAtOffset(rawText, offsetInToken) ?: return null
        val desc = XefyClassStrings.describeToken(tok, vocab) ?: return null

        return buildString {
            append("<div class='definition'><pre><b>")
            append(escapeHtml(tok))
            append("</b>  <i>(")
            append(escapeHtml(literal.composable))
            append(")</i></pre></div><div class='content'><p>")
            append(escapeHtml(desc).replace("\n", "<br/>"))
            append("</p></div>")
        }
    }

    private fun escapeHtml(s: String): String =
        s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}
