package io.xefy.sdk

import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.openapi.project.Project

@Service(Service.Level.PROJECT)
@State(name = "XefySdkSettings", storages = [Storage("xefy.xml")])
class XefySdkSettings : PersistentStateComponent<XefySdkSettings.State> {

    data class State(
        var sdkPath: String = "",
        var xefyExecutablePath: String = "",
    )

    private var myState = State()

    override fun getState(): State = myState

    override fun loadState(state: State) {
        myState = state
    }

    companion object {
        fun getInstance(project: Project): XefySdkSettings =
            project.getService(XefySdkSettings::class.java)
    }
}
