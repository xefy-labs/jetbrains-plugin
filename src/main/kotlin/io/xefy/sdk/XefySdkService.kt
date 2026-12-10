package io.xefy.sdk

import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.execution.process.CapturingProcessHandler
import com.intellij.ide.trustedProjects.TrustedProjects
import com.intellij.openapi.components.Service
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.SystemInfo
import com.intellij.util.EnvironmentUtil
import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap

@Service(Service.Level.PROJECT)
class XefySdkService(private val project: Project) {

    sealed class SdkResult<out T> {
        data class Ok<T>(val value: T) : SdkResult<T>()
        data class Unavailable(val reason: String) : SdkResult<Nothing>()
    }

    private data class CachedEntry<T>(val key: String, val value: T)

    private val schemaCache = ConcurrentHashMap<String, XefyConfigSchema>()
    private val vocabularyCache = ConcurrentHashMap<String, XefyVocabulary>()
    @Volatile
    private var lastInfo: CachedEntry<XefyIdeInfo>? = null

    fun resolveSdkHome(): Path? {
        val configured = XefySdkSettings.getInstance(project).state.sdkPath.trim()
        if (configured.isNotEmpty()) {
            val p = Path.of(configured)
            if (isValidSdkHome(p)) return p
        }
        return detectInstalledSdkHome(project.basePath)
    }

    fun resolveExecutable(): Path? {
        val configured = XefySdkSettings.getInstance(project).state.xefyExecutablePath.trim()
        if (configured.isNotEmpty()) {
            val p = Path.of(configured)
            if (isValidExecutable(p)) return p
        }
        val home = resolveSdkHome()
        val binName = if (SystemInfo.isWindows) "xefy.exe" else "xefy"
        if (home != null && TrustedProjects.isProjectTrusted(project)) {
            val candidates = listOf(
                home.resolve("cli/.prismio/build/release").resolve(binName),
                home.resolve("cli/.prismio/build/debug").resolve(binName),
                home.resolve("bin").resolve(binName),
            )
            for (c in candidates) {
                if (isValidExecutable(c)) return c
            }
        }
        return detectInstalledExecutable()
    }

    fun getInfo(): SdkResult<XefyIdeInfo> {
        val exe = resolveExecutable()
            ?: return SdkResult.Unavailable("Xefy SDK not found: set XEFY_HOME or configure Languages & Frameworks | Xefy")
        val key = exe.toString()
        lastInfo?.takeIf { it.key == key }?.let { return SdkResult.Ok(it.value) }
        return try {
            val raw = runTool(exe, listOf("ide", "info"), project.basePath, null)
            val parsed = XefyJsonParser.parseInfo(raw)
            lastInfo = CachedEntry(key, parsed)
            SdkResult.Ok(parsed)
        } catch (e: XefyProtocolException) {
            SdkResult.Unavailable(e.message ?: "Unsupported Xefy IDE protocol version")
        } catch (e: Exception) {
            SdkResult.Unavailable("Failed to run 'xefy ide info': ${e.message}")
        }
    }

    fun getSchema(): SdkResult<XefyConfigSchema> {
        val exe = resolveExecutable()
            ?: return SdkResult.Unavailable("Xefy SDK not found: set XEFY_HOME or configure Languages & Frameworks | Xefy")
        val infoRes = getInfo()
        val versionKey = when (infoRes) {
            is SdkResult.Ok -> "${exe}:${infoRes.value.version}"
            is SdkResult.Unavailable -> return infoRes
        }
        schemaCache[versionKey]?.let { return SdkResult.Ok(it) }
        return try {
            val raw = runTool(exe, listOf("ide", "schema"), project.basePath, null)
            val parsed = XefyJsonParser.parseSchema(raw)
            schemaCache[versionKey] = parsed
            SdkResult.Ok(parsed)
        } catch (e: XefyProtocolException) {
            SdkResult.Unavailable(e.message ?: "Unsupported Xefy IDE protocol version")
        } catch (e: Exception) {
            SdkResult.Unavailable("Failed to load config.xf schema: ${e.message}")
        }
    }

    fun getVocabulary(): SdkResult<XefyVocabulary> {
        val exe = resolveExecutable()
            ?: return SdkResult.Unavailable("Xefy SDK not found: set XEFY_HOME or configure Languages & Frameworks | Xefy")
        val infoRes = getInfo()
        val versionKey = when (infoRes) {
            is SdkResult.Ok -> "${exe}:${infoRes.value.version}"
            is SdkResult.Unavailable -> return infoRes
        }
        vocabularyCache[versionKey]?.let { return SdkResult.Ok(it) }
        return try {
            val raw = runTool(exe, listOf("ide", "vocabulary"), project.basePath, null)
            val parsed = XefyJsonParser.parseVocabulary(raw)
            vocabularyCache[versionKey] = parsed
            SdkResult.Ok(parsed)
        } catch (e: XefyProtocolException) {
            SdkResult.Unavailable(e.message ?: "Unsupported Xefy IDE protocol version")
        } catch (e: Exception) {
            SdkResult.Unavailable("Failed to load Tint vocabulary: ${e.message}")
        }
    }

    fun runCheck(relativeOrAbsPath: String? = null, stdinContent: String? = null): SdkResult<XefyCheckReport> {
        val exe = resolveExecutable()
            ?: return SdkResult.Unavailable("Xefy SDK not found: set XEFY_HOME or configure Languages & Frameworks | Xefy")
        val args = mutableListOf("check", "--format", "json")
        if (relativeOrAbsPath != null && stdinContent != null) {
            args.add("--stdin")
            args.add(relativeOrAbsPath)
        }
        val basePath = project.basePath
        if (basePath != null) {
            args.add(basePath)
        }
        return try {
            val raw = runTool(exe, args, basePath, stdinContent, allowExitCodes = setOf(0, 1))
            SdkResult.Ok(XefyJsonParser.parseCheckReport(raw))
        } catch (e: XefyProtocolException) {
            SdkResult.Unavailable(e.message ?: "Unsupported Xefy IDE protocol version")
        } catch (e: Exception) {
            SdkResult.Unavailable("Failed to run 'xefy check': ${e.message}")
        }
    }

    fun runAssets(): SdkResult<XefyAssetsReport> {
        val exe = resolveExecutable()
            ?: return SdkResult.Unavailable("Xefy SDK not found: set XEFY_HOME or configure Languages & Frameworks | Xefy")
        val args = mutableListOf("ide", "assets")
        val basePath = project.basePath
        if (basePath != null) {
            args.add(basePath)
        }
        return try {
            val raw = runTool(exe, args, basePath, null)
            SdkResult.Ok(XefyJsonParser.parseAssetsReport(raw))
        } catch (e: XefyProtocolException) {
            SdkResult.Unavailable(e.message ?: "Unsupported Xefy IDE protocol version")
        } catch (e: Exception) {
            SdkResult.Unavailable("Failed to run 'xefy ide assets': ${e.message}")
        }
    }

    fun runDoctor(): Pair<Int, String> {
        val exe = resolveExecutable()
            ?: return -1 to "Xefy SDK not found: set XEFY_HOME or configure Languages & Frameworks | Xefy"
        return try {
            val cmd = buildCommandLine(exe, listOf("doctor"), project.basePath)
            val handler = CapturingProcessHandler(cmd)
            val out = handler.runProcess(15_000)
            val text = buildString {
                if (out.stdout.isNotBlank()) append(out.stdout.trim())
                if (out.stderr.isNotBlank()) {
                    if (isNotEmpty()) append('\n')
                    append(out.stderr.trim())
                }
            }
            out.exitCode to text.ifBlank { "xefy doctor exited with status ${out.exitCode}" }
        } catch (e: Exception) {
            -1 to "Failed to run 'xefy doctor': ${e.message}"
        }
    }

    fun clearCaches() {
        lastInfo = null
        schemaCache.clear()
        vocabularyCache.clear()
    }

    private fun buildCommandLine(exe: Path, args: List<String>, workDir: String?): GeneralCommandLine {
        val cmd = GeneralCommandLine(exe.toString())
        cmd.addParameters(args)
        cmd.charset = StandardCharsets.UTF_8
        if (workDir != null && Files.isDirectory(Path.of(workDir))) {
            cmd.withWorkDirectory(workDir)
        }
        resolveSdkHome()?.let { home ->
            cmd.withEnvironment("XEFY_HOME", home.toString())
        }
        return cmd
    }

    private fun runTool(
        exe: Path,
        args: List<String>,
        workDir: String?,
        stdinContent: String?,
        allowExitCodes: Set<Int> = setOf(0),
    ): String {
        val cmd = buildCommandLine(exe, args, workDir)
        val process = cmd.createProcess()
        if (stdinContent != null) {
            process.outputStream.use { os ->
                os.write(stdinContent.toByteArray(StandardCharsets.UTF_8))
                os.flush()
            }
        } else {
            process.outputStream.close()
        }
        val stdout = process.inputStream.readBytes().toString(StandardCharsets.UTF_8)
        val stderr = process.errorStream.readBytes().toString(StandardCharsets.UTF_8)
        val rc = process.waitFor()
        if (rc !in allowExitCodes) {
            throw IllegalStateException("exit $rc: ${stderr.ifBlank { stdout }}".trim())
        }
        return stdout
    }

    companion object {
        fun getInstance(project: Project): XefySdkService =
            project.getService(XefySdkService::class.java)

        fun isValidSdkHome(dir: Path): Boolean {
            return Files.isDirectory(dir.resolve("framework/xefy")) &&
                Files.isDirectory(dir.resolve("templates/app"))
        }

        fun isValidExecutable(path: Path): Boolean {
            return Files.isRegularFile(path) && (SystemInfo.isWindows || Files.isExecutable(path))
        }

        fun detectInstalledSdkHome(projectBasePath: String? = null): Path? {
            val envHome = EnvironmentUtil.getValue("XEFY_HOME")
            if (!envHome.isNullOrBlank()) {
                val p = Path.of(envHome)
                if (isValidSdkHome(p)) return p
            }
            if (projectBasePath != null) {
                var cur: Path? = Path.of(projectBasePath)
                for (i in 0 until 5) {
                    if (cur == null) break
                    if (isValidSdkHome(cur)) return cur
                    val sibling = cur.parent?.resolve("xefy")
                    if (sibling != null && isValidSdkHome(sibling)) return sibling
                    cur = cur.parent
                }
            }
            val home = Path.of(System.getProperty("user.home"), ".xefy")
            if (isValidSdkHome(home)) return home
            return null
        }

        fun detectInstalledExecutable(): Path? {
            val binName = if (SystemInfo.isWindows) "xefy.exe" else "xefy"
            val envHome = EnvironmentUtil.getValue("XEFY_HOME")
            if (!envHome.isNullOrBlank()) {
                val home = Path.of(envHome)
                val candidates = listOf(
                    home.resolve("cli/.prismio/build/release").resolve(binName),
                    home.resolve("cli/.prismio/build/debug").resolve(binName),
                    home.resolve("bin").resolve(binName),
                )
                for (c in candidates) {
                    if (isValidExecutable(c)) return c
                }
            }
            val pathEnv = EnvironmentUtil.getValue("PATH") ?: ""
            for (dir in pathEnv.split(File.pathSeparator)) {
                if (dir.isBlank()) continue
                val c = Path.of(dir, binName)
                if (isValidExecutable(c)) return c
            }
            val userBin = Path.of(System.getProperty("user.home"), ".xefy", "bin", binName)
            if (isValidExecutable(userBin)) return userBin
            return null
        }
    }
}
