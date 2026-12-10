package io.xefy.sdk

import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory
import com.intellij.openapi.options.Configurable
import com.intellij.openapi.options.SearchableConfigurable
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.TextFieldWithBrowseButton
import com.intellij.ui.components.JBLabel
import com.intellij.util.ui.FormBuilder
import java.awt.FlowLayout
import javax.swing.JButton
import javax.swing.JComponent
import javax.swing.JPanel

class XefySdkConfigurable(private val project: Project) : SearchableConfigurable, Configurable.NoScroll {

    private val sdkPathField = TextFieldWithBrowseButton()
    private val exePathField = TextFieldWithBrowseButton()
    private val statusLabel = JBLabel()

    override fun getId(): String = "io.xefy.settings"

    override fun getDisplayName(): String = "Xefy"

    override fun createComponent(): JComponent {
        sdkPathField.addBrowseFolderListener(
            project,
            FileChooserDescriptorFactory.createSingleFolderDescriptor()
                .withTitle("Select Xefy SDK Directory (XEFY_HOME)")
        )
        exePathField.addBrowseFolderListener(
            project,
            FileChooserDescriptorFactory.createSingleFileOrExecutableAppDescriptor()
                .withTitle("Select xefy CLI Executable")
        )

        val autoDetectBtn = JButton("Auto-Detect")
        autoDetectBtn.addActionListener {
            val home = XefySdkService.detectInstalledSdkHome(project.basePath)
            val exe = XefySdkService.detectInstalledExecutable()
            if (home != null) sdkPathField.text = home.toString()
            if (exe != null) exePathField.text = exe.toString()
            updateStatus()
        }

        val checkBtn = JButton("Check SDK")
        checkBtn.addActionListener { updateStatus() }

        val buttonRow = JPanel(FlowLayout(FlowLayout.LEFT, 8, 0)).apply {
            add(autoDetectBtn)
            add(checkBtn)
        }

        reset()
        updateStatus()

        return FormBuilder.createFormBuilder()
            .addLabeledComponent("Xefy SDK (XEFY_HOME):", sdkPathField)
            .addLabeledComponent("xefy CLI executable:", exePathField)
            .addComponent(buttonRow)
            .addComponent(statusLabel)
            .addComponentFillVertically(JPanel(), 0)
            .panel
    }

    private fun updateStatus() {
        val sdk = XefySdkService.getInstance(project)
        val info = sdk.getInfo()
        statusLabel.text = when (info) {
            is XefySdkService.SdkResult.Ok ->
                "Xefy SDK ${info.value.version} (protocol ${info.value.protocol}, features: ${info.value.features.joinToString(", ")})"
            is XefySdkService.SdkResult.Unavailable -> info.reason
        }
    }

    override fun isModified(): Boolean {
        val state = XefySdkSettings.getInstance(project).state
        return sdkPathField.text.trim() != state.sdkPath ||
            exePathField.text.trim() != state.xefyExecutablePath
    }

    override fun apply() {
        val state = XefySdkSettings.getInstance(project).state
        state.sdkPath = sdkPathField.text.trim()
        state.xefyExecutablePath = exePathField.text.trim()
        val sdk = XefySdkService.getInstance(project)
        sdk.clearCaches()
        XefyProjectService.getInstance(project).scheduleRefresh()
        updateStatus()
    }

    override fun reset() {
        val state = XefySdkSettings.getInstance(project).state
        sdkPathField.text = state.sdkPath
        exePathField.text = state.xefyExecutablePath
    }
}
