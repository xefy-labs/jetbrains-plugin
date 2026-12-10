package io.xefy.project

import com.intellij.codeInsight.template.TemplateActionContext
import com.intellij.codeInsight.template.TemplateContextType
import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.execution.process.CapturingProcessHandler
import com.intellij.ide.fileTemplates.FileTemplateManager
import com.intellij.ide.fileTemplates.FileTemplateUtil
import com.intellij.ide.util.projectWizard.WizardContext
import com.intellij.ide.wizard.*
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.Messages
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VfsUtil
import com.intellij.psi.PsiDirectory
import com.intellij.psi.PsiManager
import com.intellij.ui.dsl.builder.bindItem
import com.intellij.ui.dsl.builder.bindText
import io.xefy.sdk.XefyIcons
import io.xefy.sdk.XefySdkService
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.util.Properties
import javax.swing.Icon

class XefyTemplateContext : TemplateContextType("Xefy") {
    override fun isInContext(context: TemplateActionContext): Boolean =
        context.file.name.endsWith(".psm")
}

class XefyNewProjectWizard : GeneratorNewProjectWizard {
    override val id: String = "io.xefy.project"
    override val name: String = "Xefy"
    override val icon: Icon = XefyIcons.XEFY
    override val description: String = "A Xefy desktop UI application with config.xf and src/main.psm"

    override fun createStep(context: WizardContext): NewProjectWizardStep {
        return NewProjectWizardChainStep(RootNewProjectWizardStep(context))
            .nextStep(::NewProjectWizardBaseStep)
            .nextStep(::GitNewProjectWizardStep)
            .nextStep(::XefyProjectStep)
    }
}

class XefyProjectStep(parent: NewProjectWizardStep) : AbstractNewProjectWizardStep(parent) {
    private val baseData = data.getUserData(NewProjectWizardBaseData.KEY)

    var bundleId: String = "com.example.app"
    var themePreset: String = "porcelain"

    override fun setupUI(builder: com.intellij.ui.dsl.builder.Panel) {
        builder.row("Bundle ID:") {
            textField().bindText(::bundleId)
        }
        builder.row("Theme preset:") {
            comboBox(listOf("porcelain", "graphite", "signal")).bindItem(
                { themePreset },
                { themePreset = it ?: "porcelain" }
            )
        }
    }

    override fun setupProject(project: Project) {
        val basePath = baseData?.path ?: project.basePath ?: return
        val name = baseData?.name ?: project.name
        val sanitized = name.lowercase().replace(Regex("[^a-z0-9_]"), "_")
        val id = if (bundleId == "com.example.app") "com.example.$sanitized" else bundleId

        val sdkHome = XefySdkService.detectInstalledSdkHome(basePath)
        val exe = XefySdkService.detectInstalledExecutable()
        val projectDir = Path.of(basePath, name)

        if (exe != null && sdkHome != null) {
            try {
                val cmd = GeneralCommandLine(exe.toString())
                    .withParameters("create", sanitized, "--id", id, "--theme", themePreset)
                    .withWorkDirectory(basePath)
                    .withEnvironment("XEFY_HOME", sdkHome.toString())
                    .withCharset(StandardCharsets.UTF_8)
                val out = CapturingProcessHandler(cmd).runProcess(15_000)
                if (out.exitCode == 0) {
                    val created = Path.of(basePath, sanitized)
                    openMainPsm(project, created.resolve("src/main.psm"))
                    return
                }
            } catch (_: Exception) {
                // Fall back to scaffolding minimal config.xf + src/main.psm below
            }
        }

        // Fallback scaffold if `xefy` CLI is not available yet
        ApplicationManager.getApplication().runWriteAction {
            Files.createDirectories(projectDir.resolve("src"))
            Files.createDirectories(projectDir.resolve("i18n"))
            Files.createDirectories(projectDir.resolve("assets"))
            Files.writeString(
                projectDir.resolve("config.xf"),
                """
                app {
                    name    = "$sanitized"
                    id      = "$id"
                    version = "0.1.0"
                    xefy    = "0.1"
                }

                theme {
                    preset = "$themePreset"
                    mode   = "system"
                }
                """.trimIndent() + "\n",
                StandardCharsets.UTF_8,
            )
            Files.writeString(
                projectDir.resolve("i18n/en.xf"),
                "strings {\n    greeting = \"Hello from $name\"\n}\n",
                StandardCharsets.UTF_8,
            )
            val mainFile = projectDir.resolve("src/main.psm")
            Files.writeString(
                mainFile,
                """
                import xefy.app
                import xefy.runtime
                import xefy.ui

                fn App(scope: Scope) {
                    Column(scope, "p-6 gap-3", |s: Scope| {
                        Text(s, "Hello from $name", "text-xl font-semibold")
                    })
                }

                fn main() -> Int {
                    return runApp(appConfig("$name", 960.0, 640.0), |s: Scope| { App(s) })
                }
                """.trimIndent() + "\n",
                StandardCharsets.UTF_8,
            )
            openMainPsm(project, mainFile)
        }
    }

    private fun openMainPsm(project: Project, mainFile: Path) {
        val vf = VfsUtil.findFileByIoFile(mainFile.toFile(), true) ?: return
        ApplicationManager.getApplication().invokeLater {
            if (!project.isDisposed) {
                FileEditorManager.getInstance(project).openFile(vf, true)
            }
        }
    }
}

abstract class BaseCreateXefyFileAction(
    title: String,
    description: String,
    private val templateName: String,
    private val promptLabel: String,
) : AnAction(title, description, XefyIcons.XEFY), DumbAware {

    override fun update(e: AnActionEvent) {
        val vf = e.getData(CommonDataKeys.VIRTUAL_FILE)
        e.presentation.isEnabledAndVisible = e.project != null && vf != null
    }

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        val vf = e.getData(CommonDataKeys.VIRTUAL_FILE) ?: return
        val dirVf = if (vf.isDirectory) vf else vf.parent ?: return
        val psiDir: PsiDirectory = PsiManager.getInstance(project).findDirectory(dirVf) ?: return

        val rawName = Messages.showInputDialog(project, promptLabel, templatePresentation.text, XefyIcons.XEFY)
            ?.trim()
            ?.removeSuffix(".psm")
            ?.takeIf { it.isNotEmpty() } ?: return

        val fileName = "${rawName.lowercase()}.psm"
        val props = Properties(FileTemplateManager.getInstance(project).defaultProperties).apply {
            setProperty("NAME", rawName)
        }
        val template = FileTemplateManager.getInstance(project).getInternalTemplate(templateName)
        WriteCommandAction.runWriteCommandAction(project) {
            val created = FileTemplateUtil.createFromTemplate(template, fileName, props, psiDir)
            val createdVf = created.containingFile?.virtualFile
            if (createdVf != null) {
                FileEditorManager.getInstance(project).openFile(createdVf, true)
            }
        }
    }
}

class CreateXefyComposableAction : BaseCreateXefyFileAction(
    "Xefy Composable",
    "Create a new Xefy composable file",
    "XefyComposable",
    "Composable name:",
)

class CreateXefyScreenAction : BaseCreateXefyFileAction(
    "Xefy Screen",
    "Create a new Xefy screen composable file",
    "XefyScreen",
    "Screen name:",
)
