plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.kotlin.multiplatform.library")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("org.jetbrains.compose")
}

kotlin {
    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    android {
        compileSdk {
            version = release(37) {
                minorApiLevel = 0
            }
        }
        minSdk = 26
        namespace = "erl.bilico.shared"
        androidResources.enable = true
        withHostTest {}
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
        }
    }

    listOf(
        iosArm64(),
        iosSimulatorArm64(),
    ).forEach { target ->
        target.binaries.framework {
            baseName = "shared"
            isStatic = true
            binaryOption("bundleId", "erl.bilico.shared")
        }
    }

    sourceSets {
        commonMain.dependencies {
            api("org.jetbrains.compose.runtime:runtime:1.12.2")
            api("org.jetbrains.compose.foundation:foundation:1.12.2")
            api("org.jetbrains.compose.ui:ui:1.12.2")
            api("org.jetbrains.compose.animation:animation:1.12.2")
            implementation("org.jetbrains.compose.components:components-resources:1.12.2")
            api(libs.kotlinx.coroutines.core)
            api(libs.kotlinx.serialization.json)
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.client.websockets)
            implementation(libs.ktor.serialization.json)
            api(libs.coui.ui)
            api(libs.coui.icons)
            api(libs.coui.preference)
            api(libs.coil.compose)
            api(libs.lifecycle.runtime.compose)
            api(libs.lifecycle.viewmodel.compose)
            api(libs.navigationevent.compose)
        }
        androidMain.dependencies {
            implementation(libs.ktor.client.okhttp)
            implementation(libs.coil.network.okhttp)
            implementation(libs.coil.gif)
            implementation(libs.kotlinx.coroutines.android)
            implementation(libs.androidx.core.ktx)
            implementation(libs.androidx.activity.compose)
            api(libs.media3.exoplayer)
            api(libs.media3.exoplayer.dash)
            api(libs.media3.exoplayer.hls)
            api(libs.media3.ui)
            implementation(libs.media3.effect)
            implementation(libs.media3.datasource.okhttp)
            implementation(libs.okhttp)
            implementation(libs.zxing.core)
            implementation(libs.brotli)
        }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
            implementation(libs.coil.network.ktor3)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

// C11: 编译前静态拦截“Card(modifier = ...clickable)”/“先描边圆角底色再点击却未裁切”等会让 COUIIndication 漏出直角阴影的写法。
abstract class VerifyCouiPressClippingTask : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val kotlinSources: ConfigurableFileCollection

    @TaskAction
    fun verify() {
        val cardPattern = Regex("""(?<![\w.])Card\s*\(""")
        val fabPattern = Regex("""(?<![\w.])FloatingActionButton\s*\(""")
        val modChainStartPattern = Regex("""(?:\bModifier|\bmodifier)\s*(?:\r?\n\s*)?\.""")
        val clickCallPattern = Regex("""\.(clickable|combinedClickable)\s*[\(\{]""")
        val indicationNullPattern = Regex("""indication\s*=\s*null""")
        val clipBeforePattern = Regex("""\.(clip|squircleClip|squircleSurface|squircleBackground|playerFloatingGlassCard|couiGlassSurface)\s*\(""")
        val shapedDrawPattern = Regex("""\.(border|squircleBorder)\s*\(""")
        val shapedBgPattern = Regex("""\.background\s*\([^,()]*,[^)]+\)""")
        val violations = mutableListOf<String>()

        fun stripCommentsAndStrings(src: String): String {
            val sb = StringBuilder(src.length)
            var i = 0
            val n = src.length
            while (i < n) {
                val ch = src[i]
                if (ch == '/' && i + 1 < n && src[i + 1] == '/') {
                    while (i < n && src[i] != '\n') {
                        sb.append(' ')
                        i++
                    }
                } else if (ch == '/' && i + 1 < n && src[i + 1] == '*') {
                    sb.append("  ")
                    i += 2
                    while (i < n && !(src[i] == '*' && i + 1 < n && src[i + 1] == '/')) {
                        sb.append(if (src[i] == '\n') '\n' else ' ')
                        i++
                    }
                    if (i < n) {
                        sb.append("  ")
                        i += 2
                    }
                } else if (ch == '"') {
                    sb.append('"')
                    i++
                    while (i < n) {
                        val c = src[i]
                        if (c == '\\' && i + 1 < n) {
                            sb.append("  ")
                            i += 2
                        } else if (c == '"') {
                            sb.append('"')
                            i++
                            break
                        } else {
                            sb.append(if (c == '\n') '\n' else ' ')
                            i++
                        }
                    }
                } else {
                    sb.append(ch)
                    i++
                }
            }
            return sb.toString()
        }

        fun findMatchingParen(s: String, openIdx: Int): Int {
            var depth = 0
            for (i in openIdx until s.length) {
                when (s[i]) {
                    '(' -> depth++
                    ')' -> {
                        depth--
                        if (depth == 0) return i
                    }
                }
            }
            return -1
        }

        fun splitTopLevelArgs(argStr: String): List<String> {
            val args = mutableListOf<String>()
            var depth = 0
            var brace = 0
            var start = 0
            for (i in argStr.indices) {
                when (argStr[i]) {
                    '(' -> depth++
                    ')' -> depth--
                    '{' -> brace++
                    '}' -> brace--
                    ',' -> if (depth == 0 && brace == 0) {
                        args += argStr.substring(start, i)
                        start = i + 1
                    }
                }
            }
            if (argStr.substring(start).isNotBlank()) args += argStr.substring(start)
            return args
        }

        kotlinSources.files.filter { it.isFile && it.extension == "kt" }.sortedBy { it.path }.forEach { file ->
            val clean = stripCommentsAndStrings(file.readText())
            for (m in cardPattern.findAll(clean)) {
                val openIdx = clean.indexOf('(', m.range.first)
                val closeIdx = if (openIdx >= 0) findMatchingParen(clean, openIdx) else -1
                if (closeIdx < 0) continue
                val args = splitTopLevelArgs(clean.substring(openIdx + 1, closeIdx))
                args.forEachIndexed { idx, rawArg ->
                    val arg = rawArg.trim()
                    val isModifierArg = Regex("""^modifier\s*=""").containsMatchIn(arg) || (idx == 0 && !arg.contains('='))
                    if (isModifierArg && clickCallPattern.containsMatchIn(arg) && !indicationNullPattern.containsMatchIn(arg)) {
                        val line = clean.substring(0, m.range.first).count { it == '\n' } + 1
                        violations += "C11 ${file.name}:$line: Card(modifier = ...) 禁止直接挂 .clickable/.combinedClickable；请改用 Card(onClick = ..., onLongPress = ...)。"
                    }
                }
            }
            if (file.name != "Common.kt") {
                for (m in fabPattern.findAll(clean)) {
                    val line = clean.substring(0, m.range.first).count { it == '\n' } + 1
                    violations += "C11 ${file.name}:$line: 请使用 CircularFloatingActionButton，避免圆形悬浮按钮漏出直角按压遮罩。"
                }
            }
            for (m in modChainStartPattern.findAll(clean)) {
                val pos = m.range.first
                var depth = 0
                var brace = 0
                var i = pos
                while (i < clean.length) {
                    val c = clean[i]
                    if (c == '(') depth++
                    else if (c == ')') {
                        if (depth == 0) break
                        depth--
                    } else if (c == '{') brace++
                    else if (c == '}') {
                        if (brace == 0) break
                        brace--
                    } else if (depth == 0 && brace == 0 && (c == ',' || c == ';' || c == '\n')) {
                        if (c == '\n') {
                            var j = i + 1
                            while (j < clean.length && (clean[j] == ' ' || clean[j] == '\t' || clean[j] == '\r')) j++
                            if (j < clean.length && clean[j] == '.') {
                                i++
                                continue
                            }
                        }
                        break
                    }
                    i++
                }
                val chain = clean.substring(pos, i)
                val clickMatch = clickCallPattern.find(chain) ?: continue
                val tail = chain.substring(clickMatch.range.first, minOf(chain.length, clickMatch.range.first + 220))
                if (indicationNullPattern.containsMatchIn(tail)) continue
                val prefix = chain.substring(0, clickMatch.range.first)
                val hasShapeDraw = shapedDrawPattern.containsMatchIn(prefix) || shapedBgPattern.containsMatchIn(prefix)
                if (hasShapeDraw && !clipBeforePattern.containsMatchIn(prefix)) {
                    val line = clean.substring(0, pos + clickMatch.range.first).count { it == '\n' } + 1
                    violations += "C11 ${file.name}:$line: 修饰链在圆角描边/异形底色之后调用了 .clickable，必须先 .clip(shape) 或显式传入 indication = null。"
                }
            }
        }
        if (violations.isNotEmpty()) {
            throw GradleException("检测到可能漏出直角按压阴影的写法:\n" + violations.joinToString("\n"))
        }
    }
}

val verifyCouiPressClipping = tasks.register<VerifyCouiPressClippingTask>("verifyCouiPressClipping") {
    kotlinSources.from(fileTree("src") { include("**/*.kt") })
}

tasks.configureEach {
    if (name != "verifyCouiPressClipping" &&
        (name == "compileAndroidMain" || (name.startsWith("compile") && name.contains("Kotlin")) || name == "check")
    ) {
        dependsOn(verifyCouiPressClipping)
    }
}
