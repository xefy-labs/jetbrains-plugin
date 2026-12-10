package io.xefy.config

import com.intellij.codeInsight.completion.*
import com.intellij.codeInsight.lookup.LookupElementBuilder
import com.intellij.patterns.PlatformPatterns
import com.intellij.psi.PsiElement
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.util.ProcessingContext
import io.xefy.sdk.XefyConfigBlock
import io.xefy.sdk.XefyIcons
import io.xefy.sdk.XefyProjectService
import io.xefy.sdk.XefySdkService

class XfCompletionContributor : CompletionContributor() {
    init {
        extend(
            CompletionType.BASIC,
            PlatformPatterns.psiElement().withLanguage(XfLanguage),
            object : CompletionProvider<CompletionParameters>() {
                override fun addCompletions(
                    parameters: CompletionParameters,
                    context: ProcessingContext,
                    result: CompletionResultSet,
                ) {
                    val pos = parameters.position
                    val project = pos.project
                    val res = XefyProjectService.getInstance(project).getSchema()
                    val schema = (res as? XefySdkService.SdkResult.Ok)?.value ?: return

                    val setting = PsiTreeUtil.getParentOfType(pos, XfSettingElement::class.java)
                    val path = enclosingBlockPath(pos)
                    val currentBlock: XefyConfigBlock? = if (path.isEmpty()) null else schema.findBlockPath(path)

                    if (setting != null && isAfterEquals(pos, setting)) {
                        val key = setting.keyName() ?: return
                        val spec = currentBlock?.settings?.firstOrNull { it.name == key } ?: return
                        val inQuotes = pos.node.elementType == XfTypes.STRING
                        for (v in spec.allowedValues) {
                            val insertText = if (spec.type == "string" && !inQuotes) "\"$v\"" else v
                            result.addElement(
                                LookupElementBuilder.create(insertText)
                                    .withPresentableText(v)
                                    .withTypeText(spec.type)
                                    .withTailText("  ${spec.description}", true)
                                    .withIcon(XefyIcons.XF_FILE)
                            )
                        }
                        return
                    }

                    if (currentBlock == null) {
                        for (blk in schema.blocks) {
                            if (blk.name == "strings" && pos.containingFile.name == "config.xf") continue
                            result.addElement(
                                LookupElementBuilder.create("${blk.name} {\n    \n}")
                                    .withPresentableText(blk.name)
                                    .withTypeText("block")
                                    .withTailText("  ${blk.description}", true)
                                    .withIcon(XefyIcons.XF_FILE)
                            )
                        }
                        return
                    }

                    for (s in currentBlock.settings) {
                        val defText = s.defaultValue?.let { "default: $it" } ?: s.type
                        val snippet = if (s.type == "string") "${s.name} = \"\"" else "${s.name} = "
                        result.addElement(
                            LookupElementBuilder.create(snippet)
                                .withPresentableText(s.name)
                                .withTypeText(defText)
                                .withTailText("  ${s.description}", true)
                        )
                    }
                    for (c in currentBlock.calls) {
                        val snippet = if (c.hasBlock) "${c.name}(\"\") {\n    \n}" else "${c.name}(\"\")"
                        result.addElement(
                            LookupElementBuilder.create(snippet)
                                .withPresentableText("${c.name}(...)")
                                .withTypeText("call")
                                .withTailText("  ${c.description}", true)
                        )
                    }
                    for (b in currentBlock.blocks) {
                        result.addElement(
                            LookupElementBuilder.create("${b.name} {\n    \n}")
                                .withPresentableText(b.name)
                                .withTypeText("block")
                                .withTailText("  ${b.description}", true)
                        )
                    }
                }
            },
        )
    }

    private fun enclosingBlockPath(element: PsiElement): List<String> {
        val names = mutableListOf<String>()
        var cur = PsiTreeUtil.getParentOfType(element, XfBlockElement::class.java)
        while (cur != null) {
            cur.headerName()?.let { names.add(it) }
            cur = PsiTreeUtil.getParentOfType(cur, XfBlockElement::class.java)
        }
        return names.reversed()
    }

    private fun isAfterEquals(pos: PsiElement, setting: XfSettingElement): Boolean {
        val eq = setting.node.findChildByType(XfTypes.EQUALS) ?: return false
        return pos.textRange.startOffset > eq.startOffset
    }
}
