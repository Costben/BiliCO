package androidx.media3.effect

import android.content.Context
import android.opengl.GLES20
import android.opengl.GLES30
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.Locale

internal data class Anime4KEffect(private val quality: Boolean) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        Anime4KShaderProgram(context, quality)
}

private data class ParsedPass(
    val binds: List<String>,
    val saveTarget: String,
    val scaleFactor: Int,
    val highPrecision: Boolean,
    val body: String,
)

private data class CompiledPass(
    val pass: ParsedPass,
    val program: Int,
    val positionLoc: Int,
    val texCoordLoc: Int,
    val samplerLocs: Map<String, Int>,
    val sizeLocs: Map<String, Int>,
    val ptLocs: Map<String, Int>,
)

private data class TextureSlot(
    val name: String,
    val texId: Int,
    val fboId: Int,
    val width: Int,
    val height: Int,
)

private class Anime4KShaderProgram(
    context: Context,
    quality: Boolean,
) : BaseGlShaderProgram(false, 1) {
    private val vertexBuffer: FloatBuffer = createFloatBuffer(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f))
    private val texCoordBuffer: FloatBuffer = createFloatBuffer(floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f))

    private val basePasses: List<CompiledPass>
    private val upscalePasses: List<CompiledPass>
    private var activePasses: List<CompiledPass> = emptyList()

    private val slots = LinkedHashMap<String, TextureSlot>()
    private var inputWidth = 1
    private var inputHeight = 1
    private var outputWidth = 1
    private var outputHeight = 1
    private var supportsHalfFloatFbo: Boolean? = null

    init {
        val baseFiles = if (quality) {
            listOf("Anime4K_Clamp_Highlights.glsl", "Anime4K_Restore_CNN_M.glsl")
        } else {
            listOf("Anime4K_Clamp_Highlights.glsl", "Anime4K_Restore_CNN_S.glsl")
        }
        val upscaleFile = if (quality) {
            "Anime4K_Upscale_CNN_x2_M.glsl"
        } else {
            "Anime4K_Upscale_CNN_x2_S.glsl"
        }

        basePasses = baseFiles.flatMap { loadAndCompile(context, it) }
        upscalePasses = loadAndCompile(context, upscaleFile)
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        this.inputWidth = inputWidth.coerceAtLeast(1)
        this.inputHeight = inputHeight.coerceAtLeast(1)
        val enableUpscale = maxOf(this.inputWidth, this.inputHeight) <= MAX_UPSCALE_INPUT_EDGE &&
            upscalePasses.isNotEmpty()
        activePasses = if (enableUpscale) basePasses + upscalePasses else basePasses
        outputWidth = if (enableUpscale) this.inputWidth * 2 else this.inputWidth
        outputHeight = if (enableUpscale) this.inputHeight * 2 else this.inputHeight
        rebuildIntermediateSlots()
        return Size(outputWidth, outputHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        if (activePasses.isEmpty()) return

        val prevFbo = IntArray(1)
        GLES20.glGetIntegerv(GLES20.GL_FRAMEBUFFER_BINDING, prevFbo, 0)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)

        val liveTextures = HashMap<String, TextureSlot>()
        liveTextures["MAIN"] = TextureSlot(
            name = "MAIN",
            texId = inputTexId,
            fboId = 0,
            width = inputWidth,
            height = inputHeight,
        )

        val lastIndex = activePasses.lastIndex
        for ((index, compiled) in activePasses.withIndex()) {
            val isFinal = index == lastIndex
            val targetSlot: TextureSlot?
            if (isFinal) {
                targetSlot = null
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, prevFbo[0])
                GLES20.glViewport(0, 0, outputWidth, outputHeight)
            } else {
                val saveName = compiled.pass.saveTarget
                val currentForSave = liveTextures[saveName]
                val slotKey = if (currentForSave != null && compiled.pass.binds.contains(saveName)) {
                    if (currentForSave.name.endsWith("_ALT")) saveName else "${saveName}_ALT"
                } else {
                    saveName
                }
                val slot = slots[slotKey]
                    ?: error("Missing intermediate texture slot for $slotKey")
                targetSlot = slot
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, slot.fboId)
                GLES20.glViewport(0, 0, slot.width, slot.height)
            }

            GLES20.glUseProgram(compiled.program)

            for ((unit, bindName) in compiled.pass.binds.withIndex()) {
                val tex = liveTextures[bindName] ?: liveTextures["MAIN"]
                    ?: error("Missing bound texture $bindName")
                GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + unit)
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex.texId)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
                compiled.samplerLocs[bindName]?.let { loc ->
                    if (loc >= 0) GLES20.glUniform1i(loc, unit)
                }
                compiled.sizeLocs[bindName]?.let { loc ->
                    if (loc >= 0) GLES20.glUniform2f(loc, tex.width.toFloat(), tex.height.toFloat())
                }
                compiled.ptLocs[bindName]?.let { loc ->
                    if (loc >= 0) GLES20.glUniform2f(loc, 1f / tex.width.toFloat(), 1f / tex.height.toFloat())
                }
            }

            vertexBuffer.position(0)
            GLES20.glEnableVertexAttribArray(compiled.positionLoc)
            GLES20.glVertexAttribPointer(compiled.positionLoc, 2, GLES20.GL_FLOAT, false, 0, vertexBuffer)
            texCoordBuffer.position(0)
            GLES20.glEnableVertexAttribArray(compiled.texCoordLoc)
            GLES20.glVertexAttribPointer(compiled.texCoordLoc, 2, GLES20.GL_FLOAT, false, 0, texCoordBuffer)

            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

            GLES20.glDisableVertexAttribArray(compiled.positionLoc)
            GLES20.glDisableVertexAttribArray(compiled.texCoordLoc)
            for (unit in compiled.pass.binds.indices) {
                GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + unit)
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
            }

            if (targetSlot != null) {
                liveTextures[compiled.pass.saveTarget] = targetSlot
            }
        }

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, prevFbo[0])
        GlUtil.checkGlError()
    }

    override fun release() {
        releaseIntermediateSlots()
        (basePasses + upscalePasses).forEach { GLES20.glDeleteProgram(it.program) }
        super.release()
    }

    private fun rebuildIntermediateSlots() {
        releaseIntermediateSlots()
        if (activePasses.size <= 1) return

        val lastIndex = activePasses.lastIndex
        val liveNames = HashSet<String>().apply { add("MAIN") }
        val needed = LinkedHashMap<String, Pair<Int, Boolean>>()

        for ((index, compiled) in activePasses.withIndex()) {
            if (index == lastIndex) break
            val saveName = compiled.pass.saveTarget
            val scale = compiled.pass.scaleFactor
            val w = inputWidth * scale
            val h = inputHeight * scale
            val highPrecision = compiled.pass.highPrecision && saveName != "MAIN" && saveName != "STATSMAX"
            needed.putIfAbsent(saveName, (w to h).let { scale } to highPrecision)
            if (liveNames.contains(saveName) && compiled.pass.binds.contains(saveName)) {
                needed.putIfAbsent("${saveName}_ALT", scale to highPrecision)
            }
            liveNames.add(saveName)
        }

        for ((slotKey, spec) in needed) {
            val (scale, wantHighPrecision) = spec
            val w = inputWidth * scale
            val h = inputHeight * scale
            slots[slotKey] = allocateTextureSlot(slotKey, w, h, wantHighPrecision)
        }
    }

    private fun allocateTextureSlot(
        key: String,
        width: Int,
        height: Int,
        wantHighPrecision: Boolean,
    ): TextureSlot {
        val useHp = wantHighPrecision && (supportsHalfFloatFbo != false)
        var texId = GlUtil.createTexture(width, height, useHp)
        var fboId = GlUtil.createFboForTexture(texId)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fboId)
        val status = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER)
        if (status != GLES20.GL_FRAMEBUFFER_COMPLETE && useHp) {
            supportsHalfFloatFbo = false
            GLES20.glDeleteFramebuffers(1, intArrayOf(fboId), 0)
            GlUtil.deleteTexture(texId)
            texId = GlUtil.createTexture(width, height, false)
            fboId = GlUtil.createFboForTexture(texId)
        } else if (useHp && supportsHalfFloatFbo == null) {
            supportsHalfFloatFbo = status == GLES20.GL_FRAMEBUFFER_COMPLETE
        }
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        return TextureSlot(name = key, texId = texId, fboId = fboId, width = width, height = height)
    }

    private fun releaseIntermediateSlots() {
        if (slots.isEmpty()) return
        val fbos = slots.values.map { it.fboId }.toIntArray()
        GLES20.glDeleteFramebuffers(fbos.size, fbos, 0)
        slots.values.forEach { GlUtil.deleteTexture(it.texId) }
        slots.clear()
    }

    private fun loadAndCompile(context: Context, assetName: String): List<CompiledPass> {
        val source = context.assets.open("anime4k/$assetName").bufferedReader().use { it.readText() }
        val passes = parsePasses(source)
        return passes.mapIndexed { idx, pass ->
            val isFinalPassCandidate = idx == passes.lastIndex
            compilePass(pass, forceClampAlpha = pass.saveTarget == "MAIN" || isFinalPassCandidate)
        }
    }

    private fun compilePass(pass: ParsedPass, forceClampAlpha: Boolean): CompiledPass {
        val vertexShader = """
            #version 300 es
            in vec2 aPosition;
            in vec2 aTexCoord;
            out vec2 vTexCoord;
            void main() {
                gl_Position = vec4(aPosition, 0.0, 1.0);
                vTexCoord = aTexCoord;
            }
        """.trimIndent()

        val fragmentShader = buildFragmentShader(pass, clampRgbAndAlpha = forceClampAlpha && pass.saveTarget == "MAIN")
        val program = createProgram(vertexShader, fragmentShader)
        val positionLoc = GLES20.glGetAttribLocation(program, "aPosition")
        val texCoordLoc = GLES20.glGetAttribLocation(program, "aTexCoord")
        val samplerLocs = LinkedHashMap<String, Int>()
        val sizeLocs = LinkedHashMap<String, Int>()
        val ptLocs = LinkedHashMap<String, Int>()
        for (bind in pass.binds) {
            samplerLocs[bind] = GLES20.glGetUniformLocation(program, "uTex_$bind")
            sizeLocs[bind] = GLES20.glGetUniformLocation(program, "uSize_$bind")
            ptLocs[bind] = GLES20.glGetUniformLocation(program, "uPt_$bind")
        }
        return CompiledPass(
            pass = pass,
            program = program,
            positionLoc = positionLoc,
            texCoordLoc = texCoordLoc,
            samplerLocs = samplerLocs,
            sizeLocs = sizeLocs,
            ptLocs = ptLocs,
        )
    }

    private fun buildFragmentShader(pass: ParsedPass, clampRgbAndAlpha: Boolean): String {
        val uniformsAndMacros = StringBuilder()
        for (bind in pass.binds) {
            uniformsAndMacros.appendLine("uniform sampler2D uTex_$bind;")
            uniformsAndMacros.appendLine("uniform vec2 uSize_$bind;")
            uniformsAndMacros.appendLine("uniform vec2 uPt_$bind;")
            uniformsAndMacros.appendLine("#define ${bind}_pos vTexCoord")
            uniformsAndMacros.appendLine("#define ${bind}_size uSize_$bind")
            uniformsAndMacros.appendLine("#define ${bind}_pt uPt_$bind")
            uniformsAndMacros.appendLine("#define ${bind}_tex(pos) texture(uTex_$bind, (pos))")
            uniformsAndMacros.appendLine("#define ${bind}_texOff(off) texture(uTex_$bind, vTexCoord + vec2(off) * uPt_$bind)")
            if (bind == "MAIN") {
                uniformsAndMacros.appendLine("#define HOOKED_pos vTexCoord")
                uniformsAndMacros.appendLine("#define HOOKED_size uSize_MAIN")
                uniformsAndMacros.appendLine("#define HOOKED_pt uPt_MAIN")
                uniformsAndMacros.appendLine("#define HOOKED_tex(pos) texture(uTex_MAIN, (pos))")
                uniformsAndMacros.appendLine("#define HOOKED_texOff(off) texture(uTex_MAIN, vTexCoord + vec2(off) * uPt_MAIN)")
            }
        }
        val mainBody = if (clampRgbAndAlpha) {
            "void main() { vec4 _res = hook(); fragColor = vec4(clamp(_res.rgb, 0.0, 1.0), 1.0); }"
        } else {
            "void main() { fragColor = hook(); }"
        }
        return """
            #version 300 es
            precision highp float;
            in vec2 vTexCoord;
            out vec4 fragColor;
            $uniformsAndMacros
            ${pass.body}
            $mainBody
        """.trimIndent()
    }

    private fun parsePasses(source: String): List<ParsedPass> {
        val blocks = ArrayList<MutableList<String>>()
        var current: MutableList<String>? = null
        for (rawLine in source.lineSequence()) {
            val trimmed = rawLine.trim()
            if (trimmed.startsWith("//!DESC")) {
                current = ArrayList()
                blocks.add(current)
            }
            current?.add(rawLine)
        }
        return blocks.map { lines ->
            val binds = ArrayList<String>()
            var saveTarget = "MAIN"
            var scaleFactor = 1
            var components = 4
            val bodyLines = ArrayList<String>()

            for (line in lines) {
                val trimmed = line.trim()
                if (trimmed.startsWith("//!")) {
                    val parts = trimmed.removePrefix("//!").trim().split(Regex("\\s+"))
                    when (parts.firstOrNull()?.uppercase(Locale.US)) {
                        "BIND" -> {
                            val rawBind = parts.getOrNull(1)
                            if (!rawBind.isNullOrBlank()) {
                                val normalized = if (rawBind == "HOOKED") "MAIN" else rawBind
                                if (!binds.contains(normalized)) binds.add(normalized)
                            }
                        }
                        "SAVE" -> {
                            val rawSave = parts.getOrNull(1)
                            if (!rawSave.isNullOrBlank()) {
                                saveTarget = if (rawSave == "HOOKED") "MAIN" else rawSave
                            }
                        }
                        "WIDTH" -> {
                            if (parts.contains("2") && parts.contains("*")) {
                                scaleFactor = 2
                            }
                        }
                        "COMPONENTS" -> {
                            components = parts.getOrNull(1)?.toIntOrNull() ?: 4
                        }
                    }
                } else {
                    bodyLines.add(line)
                }
            }
            if (!binds.contains("MAIN") && bodyLines.any { it.contains("MAIN_") || it.contains("HOOKED_") }) {
                binds.add(0, "MAIN")
            }
            ParsedPass(
                binds = binds,
                saveTarget = saveTarget,
                scaleFactor = scaleFactor,
                highPrecision = components == 4 && saveTarget != "MAIN" && saveTarget != "STATSMAX",
                body = bodyLines.joinToString("\n"),
            )
        }
    }

    private fun createProgram(vertex: String, fragment: String): Int {
        val vertexShader = compileShader(GLES20.GL_VERTEX_SHADER, vertex)
        val fragmentShader = compileShader(GLES20.GL_FRAGMENT_SHADER, fragment)
        val result = GLES20.glCreateProgram()
        GLES20.glAttachShader(result, vertexShader)
        GLES20.glAttachShader(result, fragmentShader)
        GLES20.glLinkProgram(result)
        val linked = IntArray(1)
        GLES20.glGetProgramiv(result, GLES20.GL_LINK_STATUS, linked, 0)
        GLES20.glDeleteShader(vertexShader)
        GLES20.glDeleteShader(fragmentShader)
        check(linked[0] != 0) { GLES20.glGetProgramInfoLog(result) }
        return result
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val compiled = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0)
        check(compiled[0] != 0) { GLES20.glGetShaderInfoLog(shader) }
        return shader
    }

    private fun createFloatBuffer(values: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(values.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(values)
                position(0)
            }

    private companion object {
        const val MAX_UPSCALE_INPUT_EDGE = 1920
    }
}
