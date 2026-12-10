package io.xefy.classes

import com.intellij.codeInsight.completion.*
import com.intellij.codeInsight.lookup.LookupElementBuilder
import com.intellij.patterns.PlatformPatterns
import com.intellij.psi.PsiDocumentManager
import com.intellij.util.ProcessingContext
import io.xefy.sdk.XefyIcons
import io.xefy.sdk.XefyProjectService
import io.xefy.sdk.XefySdkService

class XefyClassCompletionContributor : CompletionContributor() {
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
                    if (!svc.isXefyProject() && svc.checkReportOverride == null) return

                    val doc = PsiDocumentManager.getInstance(project).getDocument(file) ?: return
                    val offset = parameters.offset
                    val (line1, col1) = XefyClassStrings.lineAndCol1Based(doc, offset)
                    val literal = svc.findClassLiteralAt(file.virtualFile, line1, col1) ?: return
                    val vocab = (svc.getVocabulary() as? XefySdkService.SdkResult.Ok)?.value ?: return

                    val textBefore = doc.charsSequence.subSequence(
                        (offset - 64).coerceAtLeast(0),
                        offset
                    ).toString()
                    val currentToken = textBefore.substringAfterLast(' ').substringAfterLast('"')
                    val prefixResult = result.withPrefixMatcher(currentToken)

                    val variantPrefix = if (currentToken.contains(':')) {
                        currentToken.substringBeforeLast(':') + ":"
                    } else {
                        ""
                    }

                    // Variant prefixes
                    for (v in vocab.variants) {
                        val candidate = "$variantPrefix${v.name}:"
                        prefixResult.addElement(
                            LookupElementBuilder.create(candidate)
                                .withPresentableText("${v.name}:")
                                .withTypeText(v.category)
                                .withTailText("  ${v.description}", true)
                                .withIcon(XefyIcons.XEFY)
                        )
                    }

                    // Utilities applicable to this composable
                    for (u in vocab.utilities) {
                        if (literal.composable.isNotEmpty() && u.appliesTo.isNotEmpty() &&
                            literal.composable !in u.appliesTo
                        ) {
                            continue
                        }
                        if (u.values.isEmpty()) {
                            prefixResult.addElement(
                                LookupElementBuilder.create("$variantPrefix${u.name}")
                                    .withTypeText(literal.composable)
                                    .withTailText("  ${u.sets}", true)
                            )
                            continue
                        }
                        for (valToken in u.values) {
                            val cls = "$variantPrefix${u.name}-$valToken"
                            val color = vocab.findColor(valToken)?.let { tc ->
                                val l = XefyIcons.parseHexColor(tc.light)
                                val d = XefyIcons.parseHexColor(tc.dark)
                                if (l != null) XefyIcons.swatchIcon(l, d) else null
                            }
                            prefixResult.addElement(
                                LookupElementBuilder.create(cls)
                                    .withTypeText(u.valueKind)
                                    .withTailText("  ${u.sets}", true)
                                    .withIcon(color)
                            )
                        }
                    }
                }
            },
        )
    }
}
