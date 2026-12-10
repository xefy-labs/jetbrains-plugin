package io.xefy.sdk

import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.Service
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.util.Alarm
import java.nio.file.Files
import java.nio.file.Path

@Service(Service.Level.PROJECT)
class XefyProjectService(private val project: Project) : Disposable {

    private val alarm = Alarm(Alarm.ThreadToUse.POOLED_THREAD, this)

    @Volatile
    var latestCheckReport: XefyCheckReport? = null
        private set

    @Volatile
    var latestAssetsReport: XefyAssetsReport? = null
        private set

    @Volatile
    var lastCheckError: String? = null
        private set

    @Volatile
    var schemaOverride: XefyConfigSchema? = null

    @Volatile
    var vocabularyOverride: XefyVocabulary? = null

    @Volatile
    var checkReportOverride: XefyCheckReport? = null

    @Volatile
    var assetsReportOverride: XefyAssetsReport? = null

    fun isXefyProject(): Boolean {
        val base = project.basePath ?: return false
        return Files.isRegularFile(Path.of(base, "config.xf"))
    }

    fun getSchema(): XefySdkService.SdkResult<XefyConfigSchema> {
        schemaOverride?.let { return XefySdkService.SdkResult.Ok(it) }
        return XefySdkService.getInstance(project).getSchema()
    }

    fun getVocabulary(): XefySdkService.SdkResult<XefyVocabulary> {
        vocabularyOverride?.let { return XefySdkService.SdkResult.Ok(it) }
        return XefySdkService.getInstance(project).getVocabulary()
    }

    fun getCheckReport(): XefyCheckReport? {
        return checkReportOverride ?: latestCheckReport
    }

    fun getAssetsReport(): XefyAssetsReport? {
        assetsReportOverride?.let { return it }
        if (latestAssetsReport == null && isXefyProject()) {
            when (val res = XefySdkService.getInstance(project).runAssets()) {
                is XefySdkService.SdkResult.Ok -> latestAssetsReport = res.value
                is XefySdkService.SdkResult.Unavailable -> {}
            }
        }
        return latestAssetsReport
    }

    fun refreshNow() {
        if (!isXefyProject()) return
        val sdk = XefySdkService.getInstance(project)
        when (val res = sdk.runCheck()) {
            is XefySdkService.SdkResult.Ok -> {
                latestCheckReport = res.value
                lastCheckError = null
            }
            is XefySdkService.SdkResult.Unavailable -> {
                lastCheckError = res.reason
            }
        }
        when (val ares = sdk.runAssets()) {
            is XefySdkService.SdkResult.Ok -> latestAssetsReport = ares.value
            is XefySdkService.SdkResult.Unavailable -> {}
        }
    }

    fun scheduleRefresh() {
        if (!isXefyProject()) return
        alarm.cancelAllRequests()
        alarm.addRequest({
            if (!project.isDisposed) {
                refreshNow()
            }
        }, 350)
    }

    fun findClassLiteralAt(file: VirtualFile?, line1Based: Int, col1Based: Int): XefyClassLiteral? {
        val report = getCheckReport() ?: return null
        val path = relativePath(file) ?: file?.name ?: return null
        for (lit in report.classLiterals) {
            if (!pathsMatch(lit.file, path)) continue
            if (overlaps(lit.range, line1Based, col1Based)) {
                return lit
            }
        }
        return null
    }

    fun classLiteralsForFile(file: VirtualFile?): List<XefyClassLiteral> {
        val report = getCheckReport() ?: return emptyList()
        val path = relativePath(file) ?: file?.name ?: return emptyList()
        return report.classLiterals.filter { pathsMatch(it.file, path) }
    }

    fun relativePath(file: VirtualFile?): String? {
        if (file == null) return null
        val base = project.basePath ?: return file.path
        val normBase = Path.of(base).normalize()
        val normFile = Path.of(file.path).normalize()
        return if (normFile.startsWith(normBase)) {
            normBase.relativize(normFile).toString().replace('\\', '/')
        } else {
            file.path.replace('\\', '/')
        }
    }

    override fun dispose() {
        alarm.cancelAllRequests()
    }

    companion object {
        fun getInstance(project: Project): XefyProjectService =
            project.getService(XefyProjectService::class.java)

        fun pathsMatch(a: String, b: String): Boolean {
            val na = a.replace('\\', '/').trimStart('.', '/')
            val nb = b.replace('\\', '/').trimStart('.', '/')
            return na == nb || na.endsWith("/$nb") || nb.endsWith("/$na")
        }

        fun overlaps(range: XefyTextRange, line1: Int, col1: Int): Boolean {
            if (line1 < range.startLine || line1 > range.endLine) return false
            if (line1 == range.startLine && col1 < range.startColumn) return false
            if (line1 == range.endLine && col1 > range.endColumn) return false
            return true
        }
    }
}
