package io.xefy.run

import com.intellij.execution.ExecutionException
import com.intellij.execution.Executor
import com.intellij.execution.RunManager
import com.intellij.execution.actions.ConfigurationContext
import com.intellij.execution.actions.LazyRunConfigurationProducer
import com.intellij.execution.configurations.*
import com.intellij.execution.filters.Filter
import com.intellij.execution.filters.OpenFileHyperlinkInfo
import com.intellij.execution.lineMarker.ExecutorAction
import com.intellij.execution.lineMarker.RunLineMarkerContributor
import com.intellij.execution.process.OSProcessHandler
import com.intellij.execution.process.ProcessHandler
import com.intellij.execution.process.ProcessHandlerFactory
import com.intellij.execution.process.ProcessTerminatedListener
import com.intellij.execution.runners.ExecutionEnvironment
import com.intellij.icons.AllIcons
import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.options.SettingsEditor
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.guessProjectDir
import com.intellij.openapi.startup.ProjectActivity
import com.intellij.openapi.ui.Messages
import com.intellij.openapi.util.Ref
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiElement
import com.intellij.ui.components.JBCheckBox
import com.intellij.ui.components.JBTextField
import com.intellij.util.execution.ParametersListUtil
import com.intellij.util.ui.FormBuilder
import io.xefy.sdk.XefyIcons
import io.xefy.sdk.XefyProjectService
import io.xefy.sdk.XefySdkService
import org.jdom.Element
import java.nio.file.Path
import javax.swing.Icon
import javax.swing.JComboBox
import javax.swing.JComponent

class XefyRunConfigurationType : ConfigurationType {
    override fun getDisplayName(): String = "Xefy"
    override fun getConfigurationTypeDescription(): String = "Run, build, or bundle a Xefy application"
    override fun getIcon(): Icon = XefyIcons.XEFY
    override fun getId(): String = "XefyRunConfiguration"
    override fun getConfigurationFactories(): Array<ConfigurationFactory> = arrayOf(XefyConfigurationFactory(this))
}

class XefyConfigurationFactory(type: ConfigurationType) : ConfigurationFactory(type) {
    override fun getId(): String = "Xefy"
    override fun createTemplateConfiguration(project: Project): RunConfiguration =
        XefyRunConfiguration(project, this, "Xefy")
}

class XefyRunConfiguration(
    project: Project,
    factory: ConfigurationFactory,
    name: String?,
) : LocatableConfigurationBase<XefyRunProfileState>(project, factory, name) {

    var command: String = CMD_RUN
    var release: Boolean = false
    var target: String = ""
    var programArgs: String = ""
    var workingDirectory: String = ""

    override fun getIcon(): Icon {
        return when (command) {
            CMD_BUILD -> AllIcons.Actions.Compile
            CMD_BUNDLE -> AllIcons.Nodes.Artifact
            else -> XefyIcons.XEFY
        }
    }

    override fun getConfigurationEditor(): SettingsEditor<out RunConfiguration> = XefyRunConfigurationEditor()

    override fun getState(executor: Executor, environment: ExecutionEnvironment): RunProfileState =
        XefyRunProfileState(environment, this)

    override fun writeExternal(element: Element) {
        super.writeExternal(element)
        element.setAttribute("command", command)
        element.setAttribute("release", release.toString())
        element.setAttribute("target", target)
        element.setAttribute("programArgs", programArgs)
        element.setAttribute("workingDirectory", workingDirectory)
    }

    override fun readExternal(element: Element) {
        super.readExternal(element)
        command = element.getAttributeValue("command") ?: CMD_RUN
        release = element.getAttributeValue("release")?.toBoolean() ?: false
        target = element.getAttributeValue("target") ?: ""
        programArgs = element.getAttributeValue("programArgs") ?: ""
        workingDirectory = element.getAttributeValue("workingDirectory") ?: ""
    }

    companion object {
        const val CMD_RUN = "run"
        const val CMD_BUILD = "build"
        const val CMD_BUNDLE = "bundle"
    }
}

class XefyRunConfigurationEditor : SettingsEditor<XefyRunConfiguration>() {
    private val commandBox = JComboBox(arrayOf("run", "build", "bundle"))
    private val releaseBox = JBCheckBox("Release mode (--release)")
    private val targetField = JBTextField()
    private val argsField = JBTextField()
    private val workDirField = JBTextField()

    override fun resetEditorFrom(s: XefyRunConfiguration) {
        commandBox.selectedItem = s.command
        releaseBox.isSelected = s.release
        targetField.text = s.target
        argsField.text = s.programArgs
        workDirField.text = s.workingDirectory
    }

    override fun applyEditorTo(s: XefyRunConfiguration) {
        s.command = (commandBox.selectedItem as? String) ?: XefyRunConfiguration.CMD_RUN
        s.release = releaseBox.isSelected
        s.target = targetField.text.trim()
        s.programArgs = argsField.text.trim()
        s.workingDirectory = workDirField.text.trim()
    }

    override fun createEditor(): JComponent {
        return FormBuilder.createFormBuilder()
            .addLabeledComponent("Command:", commandBox)
            .addComponent(releaseBox)
            .addLabeledComponent("Target (optional):", targetField)
            .addLabeledComponent("Program arguments:", argsField)
            .addLabeledComponent("Working directory:", workDirField)
            .panel
    }
}

class XefyRunProfileState(
    environment: ExecutionEnvironment,
    private val config: XefyRunConfiguration,
) : CommandLineState(environment) {

    init {
        addConsoleFilters(XefyConsoleFilter(environment.getProject()))
    }

    override fun startProcess(): ProcessHandler {
        val sdk = XefySdkService.getInstance(config.project)
        val exe = sdk.resolveExecutable()?.toString()
            ?: throw ExecutionException("Xefy CLI not found: configure XEFY_HOME under Languages & Frameworks | Xefy")

        val cmd = GeneralCommandLine(exe)
        cmd.addParameters(buildArguments(config.command, config.release, config.target, config.programArgs))

        val workDir = config.workingDirectory.ifBlank { config.project.basePath }
        if (!workDir.isNullOrBlank()) {
            cmd.withWorkDirectory(workDir)
        }
        sdk.resolveSdkHome()?.let { cmd.withEnvironment("XEFY_HOME", it.toString()) }

        val handler: OSProcessHandler = ProcessHandlerFactory.getInstance().createColoredProcessHandler(cmd)
        ProcessTerminatedListener.attach(handler)
        return handler
    }

    companion object {
        fun buildArguments(command: String, release: Boolean, target: String, programArgs: String): List<String> {
            val cmdName = command.ifBlank { XefyRunConfiguration.CMD_RUN }
            val args = mutableListOf(cmdName)
            if (release && (cmdName == XefyRunConfiguration.CMD_RUN || cmdName == XefyRunConfiguration.CMD_BUILD)) {
                args.add("--release")
            }
            if (target.isNotBlank() && cmdName == XefyRunConfiguration.CMD_BUNDLE) {
                args.add("--target")
                args.add(target.trim())
            }
            if (programArgs.isNotBlank() && cmdName == XefyRunConfiguration.CMD_RUN) {
                args.add("--")
                args.addAll(ParametersListUtil.parse(programArgs))
            }
            return args
        }
    }
}

class XefyConsoleFilter(private val project: Project) : Filter {
    private val locationRegex = Regex("""(?:^|[\s(\[])(?<path>[a-zA-Z0-9_./\\-]+\.(?:psm|xf)):(?<line>\d+):(?<col>\d+)""")

    override fun applyFilter(line: String, entireLength: Int): Filter.Result? {
        val textStart = entireLength - line.length
        val items = mutableListOf<Filter.ResultItem>()
        for (m in locationRegex.findAll(line)) {
            val pathGroup = m.groups["path"] ?: continue
            val lineNum = m.groups["line"]?.value?.toIntOrNull() ?: continue
            val colGroup = m.groups["col"] ?: continue
            val colNum = colGroup.value.toIntOrNull() ?: continue
            val vf = resolveFile(pathGroup.value) ?: continue
            val link = OpenFileHyperlinkInfo(project, vf, (lineNum - 1).coerceAtLeast(0), (colNum - 1).coerceAtLeast(0))
            items.add(Filter.ResultItem(textStart + pathGroup.range.first, textStart + colGroup.range.last + 1, link))
        }
        return if (items.isEmpty()) null else Filter.Result(items)
    }

    private fun resolveFile(pathStr: String): VirtualFile? {
        project.guessProjectDir()?.findFileByRelativePath(pathStr)?.takeIf { it.isValid }?.let { return it }
        val p = Path.of(pathStr)
        if (p.isAbsolute) {
            return LocalFileSystem.getInstance().findFileByNioFile(p)?.takeIf { it.isValid }
        }
        val base = project.basePath ?: return null
        return LocalFileSystem.getInstance().findFileByNioFile(Path.of(base).resolve(pathStr))?.takeIf { it.isValid }
    }
}

class XefyRunLineMarkerContributor : RunLineMarkerContributor(), DumbAware {
    override fun getInfo(element: PsiElement): Info? {
        val file = element.containingFile ?: return null
        if (!file.name.endsWith(".psm")) return null
        if (element.firstChild != null || element.text != "main") return null
        if (!XefyProjectService.getInstance(element.project).isXefyProject()) return null

        var prev = element.prevSibling
        while (prev != null && prev.text.isBlank()) prev = prev.prevSibling
        if (prev?.text != "fn") return null

        return Info(
            XefyIcons.XEFY,
            ExecutorAction.getActions(0),
        ) { "Run Xefy app" }
    }
}

class XefyRunConfigurationProducer : LazyRunConfigurationProducer<XefyRunConfiguration>() {
    override fun getConfigurationFactory(): ConfigurationFactory =
        ConfigurationTypeUtil.findConfigurationType(XefyRunConfigurationType::class.java).configurationFactories[0]

    override fun setupConfigurationFromContext(
        configuration: XefyRunConfiguration,
        context: ConfigurationContext,
        sourceElement: Ref<PsiElement>,
    ): Boolean {
        val file = context.psiLocation?.containingFile ?: return false
        if (!file.name.endsWith(".psm")) return false
        if (!XefyProjectService.getInstance(context.project).isXefyProject()) return false
        configuration.command = XefyRunConfiguration.CMD_RUN
        configuration.name = "Xefy Run"
        return true
    }

    override fun isConfigurationFromContext(
        configuration: XefyRunConfiguration,
        context: ConfigurationContext,
    ): Boolean = configuration.command == XefyRunConfiguration.CMD_RUN &&
        XefyProjectService.getInstance(context.project).isXefyProject()
}

class XefyStartupActivity : ProjectActivity {
    override suspend fun execute(project: Project) {
        val svc = XefyProjectService.getInstance(project)
        if (!svc.isXefyProject()) return
        svc.scheduleRefresh()

        ApplicationManager.getApplication().invokeLater {
            if (project.isDisposed) return@invokeLater
            val runManager = RunManager.getInstance(project)
            val factory = ConfigurationTypeUtil
                .findConfigurationType(XefyRunConfigurationType::class.java)
                .configurationFactories[0]

            val defaults = listOf(
                "Xefy Run" to XefyRunConfiguration.CMD_RUN,
                "Xefy Build" to XefyRunConfiguration.CMD_BUILD,
                "Xefy Bundle" to XefyRunConfiguration.CMD_BUNDLE,
            )
            val existing = runManager.allSettings.map { it.name }.toSet()
            for ((name, cmd) in defaults) {
                if (name !in existing) {
                    val settings = runManager.createConfiguration(name, factory)
                    (settings.configuration as XefyRunConfiguration).command = cmd
                    runManager.addConfiguration(settings)
                    if (cmd == XefyRunConfiguration.CMD_RUN && runManager.selectedConfiguration == null) {
                        runManager.selectedConfiguration = settings
                    }
                }
            }
        }
    }
}

class XefyDoctorAction : AnAction("Xefy Doctor", "Run xefy doctor and show environment status", XefyIcons.XEFY), DumbAware {
    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        ApplicationManager.getApplication().executeOnPooledThread {
            val (code, output) = XefySdkService.getInstance(project).runDoctor()
            ApplicationManager.getApplication().invokeLater {
                if (project.isDisposed) return@invokeLater
                val type = if (code == 0) NotificationType.INFORMATION else NotificationType.WARNING
                NotificationGroupManager.getInstance()
                    .getNotificationGroup("Xefy")
                    ?.createNotification("xefy doctor (exit $code)", output, type)
                    ?.notify(project)
                    ?: Messages.showInfoMessage(project, output, "Xefy Doctor (exit $code)")
            }
        }
    }
}
