package io.xefy.classes

import com.intellij.codeInsight.completion.*
import com.intellij.codeInsight.lookup.LookupElementBuilder
import com.intellij.codeInsight.navigation.actions.GotoDeclarationHandler
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.fileEditor.OpenFileDescriptor
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.patterns.PlatformPatterns
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiManager
import com.intellij.util.ProcessingContext
import io.xefy.sdk.XefyIcons
import io.xefy.sdk.XefyProjectService
import java.nio.file.Path

class XefyAssetAndStringCompletionContributor : CompletionContributor() {
    init {
        extend(
            CompletionType.BASIC,
            PlatformPatterns.psiElement(),
            object : CompletionProvider<CompletionParameters>() {
                override fun addCompletions(
                    parameters: CompletionParameters,
                    context: ProcessingContext,
                    result: CompletionResultSet,
                ) {
                    val file = parameters.originalFile
                    if (!file.name.endsWith(".psm")) return
                    val project = file.project
                    val svc = XefyProjectService.getInstance(project)
                    if (!svc.isXefyProject() && svc.assetsReportOverride == null) return
                    val report = svc.getAssetsReport() ?: return

                    val doc = PsiDocumentManager.getInstance(project).getDocument(file) ?: return
                    val line0 = doc.getLineNumber(parameters.offset)
                    val lineStart = doc.getLineStartOffset(line0)
                    val before = doc.charsSequence.subSequence(lineStart, parameters.offset).toString()

                    if (before.contains("tr(") || before.contains("trWith(")) {
                        for (s in report.strings) {
                            result.addElement(
                                LookupElementBuilder.create(s.key)
                                    .withTypeText(s.locale)
                                    .withTailText("  \"${s.value}\"", true)
                                    .withIcon(XefyIcons.XF_FILE)
                            )
                        }
                    }
                    if (before.contains("Image(") || before.contains("asset") || before.contains("\"assets/")) {
                        for (a in report.assets) {
                            result.addElement(
                                LookupElementBuilder.create(a.key)
                                    .withTypeText(a.kind)
                                    .withTailText("  ${a.file}:${a.line}", true)
                                    .withIcon(XefyIcons.XEFY)
                            )
                        }
                    }
                }
            },
        )
    }
}

class XefyAssetAndStringGotoHandler : GotoDeclarationHandler {
    override fun getGotoDeclarationTargets(
        sourceElement: PsiElement?,
        offset: Int,
        editor: Editor?,
    ): Array<PsiElement>? {
        val elt = sourceElement ?: return null
        val file = elt.containingFile ?: return null
        if (!file.name.endsWith(".psm")) return null

        val text = elt.text.trim('"')
        if (text.isEmpty() || text == elt.text) return null
        val project = file.project
        val base = project.basePath ?: return null
        val svc = XefyProjectService.getInstance(project)
        val report = svc.getAssetsReport() ?: return null

        val strEntry = report.strings.firstOrNull { it.key == text }
        if (strEntry != null) {
            val targetPath = Path.of(base).resolve(strEntry.file)
            val vf = LocalFileSystem.getInstance().findFileByNioFile(targetPath) ?: return null
            val psiFile = PsiManager.getInstance(project).findFile(vf) ?: return null
            val doc = PsiDocumentManager.getInstance(project).getDocument(psiFile)
            val targetOffset = if (doc != null && strEntry.line in 1..doc.lineCount) {
                doc.getLineStartOffset(strEntry.line - 1)
            } else {
                0
            }
            val nav = psiFile.findElementAt(targetOffset) ?: psiFile
            return arrayOf(nav)
        }

        val assetEntry = report.assets.firstOrNull { it.key == text }
        if (assetEntry != null) {
            val assetFile = Path.of(base).resolve(assetEntry.key)
            val vf = LocalFileSystem.getInstance().findFileByNioFile(assetFile)
                ?: LocalFileSystem.getInstance().findFileByNioFile(Path.of(base).resolve(assetEntry.file))
                ?: return null
            val psiFile = PsiManager.getInstance(project).findFile(vf) ?: return null
            return arrayOf(psiFile)
        }
        return null
    }
}
