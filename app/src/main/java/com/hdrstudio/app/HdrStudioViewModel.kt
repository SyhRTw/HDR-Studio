package com.hdrstudio.app

import android.content.pm.ActivityInfo
import android.app.Application
import android.content.ContentValues
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hdrstudio.app.data.SettingsStore
import com.hdrstudio.app.device.DeviceProbe
import com.hdrstudio.app.image.EncodeRequest
import com.hdrstudio.app.image.ExifHelper
import com.hdrstudio.app.image.FileFormatDetector
import com.hdrstudio.app.image.HdrPreview
import com.hdrstudio.app.image.HistogramComputer
import com.hdrstudio.app.image.HistogramData
import com.hdrstudio.app.image.HdrProcessor
import com.hdrstudio.app.image.HdrTagCodec
import com.hdrstudio.app.image.IccCodec
import com.hdrstudio.app.image.IccProfiles
import com.hdrstudio.app.image.ImageFileInspector
import com.hdrstudio.app.image.ImageLoader
import com.hdrstudio.app.image.ImageSizing
import com.hdrstudio.app.image.IptcCodec
import com.hdrstudio.app.image.JpegScanner
import com.hdrstudio.app.image.RenderTarget
import com.hdrstudio.app.image.UltraHdrEncoder
import com.hdrstudio.app.image.XmpSanitizer
import com.hdrstudio.app.model.APP_VERSION
import com.hdrstudio.app.model.ConvertedTags
import com.hdrstudio.app.model.DeviceProfile
import com.hdrstudio.app.model.ExportResult
import com.hdrstudio.app.model.HdrParams
import com.hdrstudio.app.model.HdrProbeSnapshot
import com.hdrstudio.app.model.HdrTagSource
import com.hdrstudio.app.model.HdrTags
import com.hdrstudio.app.model.IccConfig
import com.hdrstudio.app.model.IccMode
import com.hdrstudio.app.model.IptcFields
import com.hdrstudio.app.model.MainTab
import com.hdrstudio.app.model.MetadataOptions
import com.hdrstudio.app.model.SourceSummary
import com.hdrstudio.app.model.SubScreen
import com.hdrstudio.app.model.UltraHdrInspection
import com.hdrstudio.app.model.toEffectiveTags
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.pow

data class HdrUiState(
    val tab: MainTab = MainTab.EDIT,
    val subScreen: SubScreen = SubScreen.NONE,
    val params: HdrParams = HdrParams(),
    val metadataOptions: MetadataOptions = MetadataOptions(),
    val iccConfig: IccConfig = IccConfig(),
    val iptc: IptcFields = IptcFields(),
    val prefix: String = "HDR",
    val sourceSummary: SourceSummary? = null,
    val sourceInspection: com.hdrstudio.app.image.FileInspection? = null,
    val previewSdr: Bitmap? = null,
    val previewHdr: Bitmap? = null,
    val histogramSdr: HistogramData? = null,
    val histogramHdr: HistogramData? = null,
    val activeTags: com.hdrstudio.app.model.EffectiveHdrTags? = null,
    val activeShapeGamma: Float = 1f,
    val activeSource: HdrTagSource = HdrTagSource.GENERATED,
    val rendering: Boolean = false,
    val loadingSource: Boolean = false,
    val detecting: Boolean = false,
    val exportInProgress: Boolean = false,
    val exportResult: ExportResult? = null,
    val importedTags: HdrTags? = null,
    val importedTagsName: String? = null,
    val importedTagError: String? = null,
    val useImportedTags: Boolean = false,
    val deviceProfile: DeviceProfile? = null,
    val hdrProbe: HdrProbeSnapshot? = null,
    val ultraDetect: UltraHdrInspection? = null,
    val ultraDetectName: String? = null,
    val previewShowHdr: Boolean = true,
    val hdrTestSdr: Bitmap? = null,
    val hdrTestPattern: Bitmap? = null,
)

object FileNames {
    private val illegal = Regex("[\\\\/:*?\"<>|\\p{Cntrl}]")

    fun cleanPrefix(raw: String): String =
        raw.trim().replace(illegal, "_").trim(' ', '.', '_').take(32)

    fun cleanBase(name: String): String {
        val base = name.substringBeforeLast('.', name).replace(illegal, "_").trim(' ', '.', '_')
        return base.take(32).ifBlank { "image" }
    }

    fun exportName(prefix: String, originalName: String, now: Date = Date()): String {
        val p = cleanPrefix(prefix).ifBlank { "HDR" }
        val base = cleanBase(originalName)
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(now)
        return "${p}_${base}_${stamp}.jpg"
    }
}

class HdrStudioViewModel(app: Application) : AndroidViewModel(app) {
    private val appContext: Application get() = getApplication()
    private val store = SettingsStore(app)
    private val _state = MutableStateFlow(buildInitialState())
    val state: StateFlow<HdrUiState> = _state.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private var sourceFile: File? = null
    private var previewSource: Bitmap? = null
    private var previewJob: Job? = null
    private var loadJob: Job? = null
    private var detectJob: Job? = null
    private var previewGeneration = 0L

    private data class PreviewOutput(
        val sdr: Bitmap,
        val hdr: Bitmap,
        val histogramSdr: HistogramData,
        val histogramHdr: HistogramData,
    )

    private fun buildInitialState(): HdrUiState {
        val params = store.params()
        val meta = store.metadataOptions()
        var icc = store.iccConfig()
        if (icc.mode == IccMode.CUSTOM) {
            val file = icc.customPath?.let { File(it) } ?: IccProfiles.customProfileFile(appContext)
            val bytes = if (file.isFile) runCatching { file.readBytes() }.getOrNull() else null
            if (bytes == null || IccCodec.supportsRgb(bytes).not()) {
                icc = IccConfig()
                store.saveIccConfig(icc)
            } else if (icc.customPath != file.absolutePath) {
                icc = icc.copy(customPath = file.absolutePath)
                store.saveIccConfig(icc)
            }
        }
        val imported = store.importedTags()
        val importedError = validateImportedTags(imported)
        var useImported = store.useImportedTags() && imported != null && importedError == null
        if (store.useImportedTags() != useImported) {
            store.saveImportedTags(imported, store.importedTagsName(), useImported)
        }
        val active = resolveActive(params, imported, useImported)
        val profile = DeviceProbe.profile(appContext, ActivityInfo.COLOR_MODE_DEFAULT)
        val probe = DeviceProbe.probe(appContext, ActivityInfo.COLOR_MODE_DEFAULT)
        return HdrUiState(
            params = params,
            metadataOptions = meta,
            iccConfig = icc,
            prefix = FileNames.cleanPrefix(store.prefix).ifBlank { "HDR" },
            importedTags = imported,
            importedTagsName = store.importedTagsName(),
            importedTagError = importedError,
            useImportedTags = useImported,
            activeTags = active.tags,
            activeShapeGamma = active.shapeGamma,
            activeSource = active.source,
            deviceProfile = profile,
            hdrProbe = probe,
        )
    }

    private fun validateImportedTags(tags: HdrTags?): String? {
        if (tags == null) return null
        if (!tags.hasGainMetadata()) return "没有找到 hdrgm GainMap 字段。"
        if (tags.baseRenditionIsHdr == true) {
            return "该标签声明 BaseRenditionIsHDR=True，不能套用到由 SDR 基底生成的增益图上。"
        }
        if (tags.gainMapMax == null) return "缺少必需的 GainMapMax。"
        if (tags.toEffective() == null) {
            return "标签范围无效：需要 GainMapMax > GainMapMin、Gamma > 0、HDRCapacityMax > HDRCapacityMin。"
        }
        return null
    }

    private fun resolveActive(params: HdrParams, imported: HdrTags?, useImported: Boolean): ConvertedTags {
        val validImported = if (useImported) imported?.toEffective() else null
        return if (validImported != null) {
            ConvertedTags(
                tags = validImported,
                shapeGamma = validImported.gamma.coerceIn(0.05f, 4f),
                source = HdrTagSource.IMPORTED,
            )
        } else {
            val generated = params.toEffectiveTags()
            ConvertedTags(
                tags = generated,
                shapeGamma = params.gamma.coerceIn(0.3f, 2.5f),
                source = HdrTagSource.GENERATED,
            )
        }
    }

    private fun activeTagsForCurrentState(): ConvertedTags {
        val s = _state.value
        return resolveActive(s.params, s.importedTags, s.useImportedTags)
    }

    // ------------------------------------------------------------------ navigation

    fun selectTab(tab: MainTab) {
        _state.update { it.copy(tab = tab, subScreen = SubScreen.NONE) }
    }

    fun openSubScreen(screen: SubScreen) {
        val mode = _state.value.hdrProbe?.windowColorMode ?: ActivityInfo.COLOR_MODE_DEFAULT
        refreshWindowState(mode)
        _state.update { it.copy(subScreen = screen) }
    }

    fun goBack() {
        val s = _state.value
        if (s.subScreen != SubScreen.NONE) {
            _state.update { it.copy(subScreen = SubScreen.NONE) }
        } else if (s.tab != MainTab.EDIT) {
            _state.update { it.copy(tab = MainTab.EDIT) }
        }
    }

    fun setPreviewShowHdr(showHdr: Boolean) {
        _state.update { it.copy(previewShowHdr = showHdr) }
    }

    // ------------------------------------------------------------------ source loading

    fun loadImage(uri: Uri) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _state.update { it.copy(loadingSource = true, exportResult = null) }
            var pendingFile: File? = null
            try {
                val resolver = appContext.contentResolver
                val name = withContext(Dispatchers.IO) { ImageLoader.queryDisplayName(resolver, uri) } ?: "image"
                val file = withContext(Dispatchers.IO) { ImageLoader.copyToCache(appContext, uri, name) }
                pendingFile = file
                val inspection = withContext(Dispatchers.IO) { ImageFileInspector.inspect(file, name) }
                val preview = withContext(Dispatchers.Default) { ImageLoader.decodePreview(file) }
                if (preview == null) {
                    file.delete()
                    error("无法解码所选图片，可能是不支持的图片格式。")
                }
                val width = preview.width
                val height = preview.height
                val (exportW, exportH) = ImageSizing.exportSize(width, height)
                val exif = inspection.exif
                val camera = listOfNotNull(exif.make, exif.model).joinToString(" ").ifBlank { null }
                val summary = SourceSummary(
                    fileName = name,
                    width = width,
                    height = height,
                    format = inspection.format,
                    sourceIsUltraHdr = inspection.ultraHdr.isUltraHdr,
                    hasGps = exif.hasGps,
                    captureTime = exif.dateTime,
                    camera = camera,
                    hasXmp = inspection.primaryXmp != null,
                    hasIptc = inspection.iptc != null,
                    hasIcc = inspection.iccInfo != null,
                    exportWidth = exportW,
                    exportHeight = exportH,
                    wasDownscaled = exportW != width || exportH != height,
                )
                pendingFile = null
                val oldFile = sourceFile
                sourceFile = file
                previewSource = preview
                if (oldFile != null && oldFile.absolutePath != file.absolutePath) oldFile.delete()
                _state.update {
                    it.copy(
                        loadingSource = false,
                        sourceSummary = summary,
                        sourceInspection = inspection,
                        iptc = inspection.iptc ?: IptcFields(),
                        previewSdr = null,
                        previewHdr = null,
                        histogramSdr = null,
                        histogramHdr = null,
                        exportResult = null,
                    )
                }
                toast("已载入 ${name}")
                renderPreview(immediate = true)
            } catch (ce: CancellationException) {
                pendingFile?.delete()
                throw ce
            } catch (t: Throwable) {
                pendingFile?.delete()
                _state.update { it.copy(loadingSource = false, rendering = false) }
                toast("图片载入失败：${t.message ?: "未知错误"}")
            }
        }
    }

    // ------------------------------------------------------------------ preview rendering

    private fun renderPreview(immediate: Boolean = false) {
        previewJob?.cancel()
        val snapshot = _state.value
        val source = previewSource
        val active = activeTagsForCurrentState()
        val gen = ++previewGeneration
        _state.update {
            it.copy(
                activeTags = active.tags,
                activeShapeGamma = active.shapeGamma,
                activeSource = active.source,
                rendering = source != null,
            )
        }
        if (source == null) return
        val params = snapshot.params
        previewJob = viewModelScope.launch {
            try {
                if (!immediate) delay(45)
                val output = withContext(Dispatchers.Default) {
                    val processed = HdrProcessor.process(
                        source = source,
                        params = params,
                        tags = active.tags,
                        shapeGamma = active.shapeGamma,
                        target = RenderTarget.SRGB,
                        gainMapScale = 2,
                    )
                    val hdr = HdrPreview.withGainMap(processed)
                    val resolution = IccProfiles.resolve(appContext, snapshot.iccConfig)
                    val customActive = snapshot.iccConfig.mode == IccMode.CUSTOM && resolution.bytes != null
                    val hist = if (customActive) {
                        HistogramComputer.build(
                            processed = processed,
                            target = RenderTarget.SRGB,
                            colorSpaceLabel = "自定义 ICC",
                            colorSpaceNote = "自定义 ICC 仅作为标记写入，像素未转换；直方图按 sRGB 统计。",
                        )
                    } else {
                        HistogramComputer.build(
                            processed = processed,
                            target = resolution.target,
                            colorSpaceLabel = resolution.label,
                            colorSpaceNote = if (snapshot.iccConfig.mode == IccMode.CUSTOM) resolution.warning else null,
                        )
                    }
                    PreviewOutput(processed.base, hdr, hist.first, hist.second)
                }
                if (gen != previewGeneration) return@launch
                _state.update {
                    it.copy(
                        previewSdr = output.sdr,
                        previewHdr = output.hdr,
                        histogramSdr = output.histogramSdr,
                        histogramHdr = output.histogramHdr,
                        rendering = false,
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                if (gen == previewGeneration) {
                    _state.update { it.copy(rendering = false) }
                    toast("预览生成失败：${t.message ?: "未知错误"}")
                }
            }
        }
    }

    fun updateParams(params: HdrParams) {
        val clean = params.copy(
            quality = params.quality.coerceIn(50, 100),
            gamma = params.gamma.coerceIn(0.5f, 2.0f),
            brightnessEv = params.brightnessEv.coerceIn(-2f, 2f),
            sdrHdrRatio = params.sdrHdrRatio.coerceIn(1f, 8f),
            contrast = params.contrast.coerceIn(0.5f, 2.0f),
        )
        _state.update { it.copy(params = clean, exportResult = null) }
        store.saveParams(clean)
        renderPreview()
    }

    fun updateQuality(quality: Int) {
        val clean = _state.value.params.copy(quality = quality.coerceIn(50, 100))
        _state.update { it.copy(params = clean, exportResult = null) }
        store.saveParams(clean)
    }

    fun resetParams() {
        updateParams(HdrParams())
        toast("参数已重置")
    }

    fun setPreviewQualityOnly() { /* quality is consumed at export time */ }

    // ------------------------------------------------------------------ settings

    fun updateMetadataOptions(options: MetadataOptions) {
        _state.update { it.copy(metadataOptions = options, exportResult = null) }
        store.saveMetadataOptions(options)
    }

    fun setPrefix(raw: String) {
        val clean = FileNames.cleanPrefix(raw).ifBlank { "HDR" }
        _state.update { it.copy(prefix = clean, exportResult = null) }
        store.prefix = clean
    }

    fun updateIptc(fields: IptcFields) {
        _state.update { it.copy(iptc = fields, exportResult = null) }
    }

    // ------------------------------------------------------------------ ICC

    fun setIccMode(mode: IccMode) {
        val current = _state.value.iccConfig
        if (mode == IccMode.CUSTOM) {
            val file = current.customPath?.let { File(it) }
            if (file == null || !file.isFile) {
                toast("请先选择一个 .icc 配置文件")
                return
            }
        }
        val next = current.copy(mode = mode)
        _state.update { it.copy(iccConfig = next, exportResult = null) }
        store.saveIccConfig(next)
        renderPreview()
    }

    fun importCustomIcc(uri: Uri) {
        viewModelScope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) { readLimited(appContext.contentResolver, uri, 4_000_000) }
                    ?: error("无法读取 ICC 文件")
                val info = IccProfiles.validateCustom(bytes)
                    ?: error("不是可用的 RGB ICC 配置文件")
                val name = withContext(Dispatchers.IO) {
                    ImageLoader.queryDisplayName(appContext.contentResolver, uri)
                } ?: "custom.icc"
                val file = IccProfiles.customProfileFile(appContext)
                withContext(Dispatchers.IO) { file.writeBytes(bytes) }
                val config = IccConfig(
                    mode = IccMode.CUSTOM,
                    customName = name,
                    customDescription = info.description,
                    customPath = file.absolutePath,
                )
                _state.update { it.copy(iccConfig = config, exportResult = null) }
                store.saveIccConfig(config)
                renderPreview()
                toast("已导入 ICC：${info.description}")
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                toast("ICC 导入失败：${t.message ?: "未知错误"}")
            }
        }
    }

    // ------------------------------------------------------------------ HDR tag import

    fun importHdrTags(uri: Uri) {
        viewModelScope.launch {
            var temp: File? = null
            try {
                val name = withContext(Dispatchers.IO) {
                    ImageLoader.queryDisplayName(appContext.contentResolver, uri)
                } ?: "hdr-tags"
                temp = withContext(Dispatchers.IO) { ImageLoader.copyToCache(appContext, uri, name) }
                val file = temp
                val (format, _) = withContext(Dispatchers.IO) { FileFormatDetector.detect(file) }
                val tags: HdrTags = if (format == "JPEG" || format == "PNG" || format == "WebP" || format.startsWith("HEIF") || format == "AVIF") {
                    val inspection = withContext(Dispatchers.IO) { ImageFileInspector.inspect(file, name) }
                    inspection.ultraHdr.tags ?: HdrTags(version = inspection.ultraHdr.primaryHdrVersion)
                } else {
                    val text = withContext(Dispatchers.IO) { readLimited(appContext.contentResolver, uri, 2_000_000) }
                        ?.toString(Charsets.UTF_8)
                        ?: error("无法读取标签文件")
                    HdrTagCodec.parse(text)
                }
                applyImportedTags(tags, name)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                toast("HDR 标签导入失败：${t.message ?: "未知错误"}")
            } finally {
                temp?.delete()
            }
        }
    }

    fun importHdrTagsFromCurrentImage() {
        val tags = _state.value.sourceInspection?.ultraHdr?.tags
        if (tags == null) {
            toast("当前图片中没有可读取的 HDR 标签")
            return
        }
        applyImportedTags(tags, "当前图片 HDR 标签")
    }

    private fun applyImportedTags(tags: HdrTags, name: String) {
        val error = validateImportedTags(tags)
        val use = error == null
        _state.update {
            it.copy(
                importedTags = tags,
                importedTagsName = name,
                importedTagError = error,
                useImportedTags = use,
                exportResult = null,
            )
        }
        store.saveImportedTags(tags, name, use)
        renderPreview()
        if (error != null) {
            toast("标签已读取，但无法应用：$error")
        } else {
            toast("已导入 HDR 标签：${name.take(40)}")
        }
    }

    fun setUseImportedTags(enabled: Boolean) {
        val s = _state.value
        if (enabled && s.importedTags == null) {
            toast("还没有导入 HDR 标签")
            return
        }
        if (enabled && validateImportedTags(s.importedTags) != null) {
            toast("导入的标签无法应用，请查看错误提示")
            return
        }
        _state.update { it.copy(useImportedTags = enabled, exportResult = null) }
        store.saveImportedTags(s.importedTags, s.importedTagsName, enabled)
        renderPreview()
    }

    fun clearImportedTags() {
        _state.update {
            it.copy(
                importedTags = null, importedTagsName = null, importedTagError = null,
                useImportedTags = false, exportResult = null,
            )
        }
        store.saveImportedTags(null, null, false)
        renderPreview()
    }

    // ------------------------------------------------------------------ device / HDR probe

    fun refreshWindowState(windowColorMode: Int) {
        val profile = DeviceProbe.profile(appContext, windowColorMode)
        val probe = DeviceProbe.probe(appContext, windowColorMode)
        _state.update { it.copy(deviceProfile = profile, hdrProbe = probe) }
    }

    // ------------------------------------------------------------------ Ultra HDR detection

    fun detectUltraHdr(uri: Uri) {
        detectJob?.cancel()
        detectJob = viewModelScope.launch {
            _state.update { it.copy(detecting = true) }
            var temp: File? = null
            try {
                val name = withContext(Dispatchers.IO) {
                    ImageLoader.queryDisplayName(appContext.contentResolver, uri)
                } ?: "image"
                temp = withContext(Dispatchers.IO) { ImageLoader.copyToCache(appContext, uri, name) }
                val inspection = withContext(Dispatchers.IO) {
                    viaSystemGainMap(temp, ImageFileInspector.inspect(temp, name).ultraHdr)
                }
                _state.update {
                    it.copy(detecting = false, ultraDetect = inspection, ultraDetectName = name)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _state.update { it.copy(detecting = false) }
                toast("Ultra HDR 检测失败：${t.message ?: "未知错误"}")
            } finally {
                temp?.delete()
            }
        }
    }

    fun detectCurrentImage() {
        val file = sourceFile
        if (file == null) {
            toast("请先在「修改」页选择图片")
            return
        }
        val name = _state.value.sourceSummary?.fileName ?: "当前图片"
        detectJob?.cancel()
        detectJob = viewModelScope.launch {
            _state.update { it.copy(detecting = true) }
            try {
                val inspection = withContext(Dispatchers.IO) {
                    viaSystemGainMap(file, ImageFileInspector.inspect(file, name).ultraHdr)
                }
                _state.update {
                    it.copy(detecting = false, ultraDetect = inspection, ultraDetectName = name)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _state.update { it.copy(detecting = false) }
                toast("Ultra HDR 检测失败：${t.message ?: "未知错误"}")
            }
        }
    }

    private fun viaSystemGainMap(file: File, inspection: UltraHdrInspection): UltraHdrInspection {
        if (Build.VERSION.SDK_INT < 34) return inspection.copy(systemGainMapDetected = null)
        val detected = runCatching {
            val source = android.graphics.ImageDecoder.createSource(file)
            val bitmap = android.graphics.ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val w = info.size.width
                val h = info.size.height
                val maxSide = maxOf(w, h)
                if (maxSide > 512) {
                    val s = 512f / maxSide
                    decoder.setTargetSize(maxOf(1, (w * s).toInt()), maxOf(1, (h * s).toInt()))
                }
                decoder.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
            }
            val has = bitmap.hasGainmap()
            bitmap.recycle()
            has
        }.getOrNull()
        return inspection.copy(systemGainMapDetected = detected)
    }

    // ------------------------------------------------------------------ HDR check pattern

    /**
     * A Coolapk-style side-by-side check: a plain SDR panel and an HDR panel with
     * the same kind of bright white label. On a working HDR display the right
     * label is visibly brighter because its gain map reaches beyond SDR white.
     */
    fun ensureHdrTestPattern() {
        if (_state.value.hdrTestPattern != null && _state.value.hdrTestSdr != null) return
        viewModelScope.launch {
            val pair = runCatching {
                withContext(Dispatchers.Default) {
                    val sdrPanel = drawTestPanel("STANDARD", "SDR", false)
                    val hdrSource = drawTestPanel("HDR STUDIO", "HDR", true)
                    val params = HdrParams(sdrHdrRatio = 4f)
                    val processed = HdrProcessor.process(
                        source = hdrSource,
                        params = params,
                        tags = params.toEffectiveTags(),
                        shapeGamma = 1f,
                        target = RenderTarget.SRGB,
                    )
                    val hdrPanel = HdrPreview.withGainMap(processed)
                    hdrSource.recycle()
                    processed.base.recycle()
                    sdrPanel to hdrPanel
                }
            }.getOrNull()
            if (pair != null) {
                _state.update {
                    if (it.hdrTestPattern == null || it.hdrTestSdr == null) {
                        it.copy(hdrTestSdr = pair.first, hdrTestPattern = pair.second)
                    } else it
                }
            }
        }
    }

    private fun drawTestPanel(topLabel: String, bigLabel: String, withGlow: Boolean): Bitmap {
        val w = 720
        val h = 430
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        paint.shader = android.graphics.LinearGradient(
            0f, 0f, w.toFloat(), h.toFloat(),
            if (withGlow) {
                intArrayOf(0xFF060D18.toInt(), 0xFF0C223D.toInt(), 0xFF163A66.toInt())
            } else {
                intArrayOf(0xFF0B0E14.toInt(), 0xFF161C26.toInt(), 0xFF1F2632.toInt())
            },
            floatArrayOf(0f, 0.5f, 1f),
            android.graphics.Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        if (withGlow) {
            paint.shader = android.graphics.RadialGradient(
                w * 0.5f, h * 0.42f, 320f,
                intArrayOf(0x55FFFFFF, 0x2247C7FF, 0x00000000),
                floatArrayOf(0f, 0.45f, 1f),
                android.graphics.Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(w * 0.5f, h * 0.42f, 320f, paint)
        }
        paint.shader = null
        paint.textAlign = android.graphics.Paint.Align.CENTER
        paint.color = 0xFFB9C7DA.toInt()
        paint.textSize = 34f
        paint.typeface = android.graphics.Typeface.DEFAULT
        canvas.drawText(topLabel, w / 2f, h * 0.33f, paint)

        paint.color = 0xFFFFFFFF.toInt()
        paint.textSize = 112f
        paint.typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
        canvas.drawText(bigLabel, w / 2f, h * 0.61f, paint)

        paint.typeface = android.graphics.Typeface.DEFAULT
        paint.textSize = 28f
        paint.color = 0xFFD5E4F5.toInt()
        canvas.drawText(if (withGlow) "4× peak · gain map" else "100% · SDR white", w / 2f, h * 0.80f, paint)
        return bitmap
    }

    // ------------------------------------------------------------------ export

    fun exportImage() {
        if (_state.value.exportInProgress) return
        val file = sourceFile
        if (file == null) {
            toast("请先选择一张图片")
            return
        }
        val snapshot = _state.value
        viewModelScope.launch {
            _state.update { it.copy(exportInProgress = true, exportResult = null) }
            var decoded: Bitmap? = null
            var processed: com.hdrstudio.app.image.ProcessedImage? = null
            var verifyFile: File? = null
            var exportSourceCopy: File? = null
            try {
                val resolvedIcc = IccProfiles.resolve(appContext, snapshot.iccConfig)
                if (snapshot.iccConfig.mode == IccMode.CUSTOM && resolvedIcc.bytes == null) {
                    error("自定义 ICC 文件不可用，请在 ICC 配置中重新选择")
                }
                val converted = resolveActive(snapshot.params, snapshot.importedTags, snapshot.useImportedTags)
                val result = withContext(Dispatchers.IO) {
                    val workDir = File(appContext.cacheDir, "work").apply { mkdirs() }
                    val stableSource = File(workDir, "export_src_${System.nanoTime()}.jpg").also { dest ->
                        file.copyTo(dest, overwrite = true)
                    }
                    exportSourceCopy = stableSource
                    val sourceBitmap = ImageLoader.decodeExport(stableSource)
                        ?: error("无法按导出分辨率解码图片")
                    decoded = sourceBitmap
                    val proc = HdrProcessor.process(
                        source = sourceBitmap,
                        params = snapshot.params,
                        tags = converted.tags,
                        shapeGamma = converted.shapeGamma,
                        target = resolvedIcc.target,
                        gainMapScale = 2,
                    )
                    processed = proc
                    val exifPayload = ExifHelper.buildPayload(
                        context = appContext,
                        sourceFile = stableSource,
                        options = snapshot.metadataOptions,
                        width = proc.width,
                        height = proc.height,
                    )
                    val iptcPayload = IptcCodec.buildPhotoshopPayload(snapshot.iptc)
                    val encoded = UltraHdrEncoder.encode(
                        EncodeRequest(
                            base = proc.base,
                            gainMap = proc.gainMap,
                            tags = proc.tags,
                            quality = snapshot.params.quality,
                            iccBytes = resolvedIcc.bytes,
                            exifPayload = exifPayload,
                            iptcPayload = iptcPayload,
                            sourceXmp = if (preserveSourceXmp(snapshot.metadataOptions)) snapshot.sourceInspection?.primaryXmp else null,
                            preserveXmp = preserveSourceXmp(snapshot.metadataOptions),
                        )
                    )
                    val outputName = FileNames.exportName(snapshot.prefix, snapshot.sourceSummary?.fileName ?: "image")
                    val savedUri = saveToGallery(outputName, encoded.bytes)
                    val verify = writeVerifyTemp(encoded.bytes)
                    verifyFile = verify
                    val verifiedInspection = ImageFileInspector.inspect(verify, outputName).ultraHdr
                    val metadataParts = ArrayList<String>()
                    if (exifPayload != null) metadataParts += "EXIF"
                    if (encoded.xmpPreserved) metadataParts += "XMP"
                    if (iptcPayload != null) metadataParts += "IPTC"
                    metadataParts += "ICC ${resolvedIcc.label}"
                    val export = ExportResult(
                        fileName = outputName,
                        displayPath = "Pictures/HDR Studio/$outputName",
                        width = proc.width,
                        height = proc.height,
                        bytes = encoded.bytes.size,
                        maxRatio = proc.tags.maxDisplayRatio,
                        verifiedUltraHdr = verifiedInspection.isUltraHdr,
                        savedUri = savedUri,
                        iccSummary = resolvedIcc.label,
                        metadataSummary = metadataParts.joinToString(" · "),
                    )
                    Triple(export, encoded.xmpPreserved, resolvedIcc.warning)
                }
                _state.update {
                    it.copy(
                        exportInProgress = false,
                        exportResult = result.first,
                    )
                }
                val warning = result.third
                toast(
                    buildString {
                        append("已保存到相册：Pictures/HDR Studio/")
                        append(result.first.fileName)
                        if (!result.first.verifiedUltraHdr) append("（结构校验未通过）")
                        if (warning != null) append(" · $warning")
                    }
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _state.update { it.copy(exportInProgress = false) }
                toast("导出失败：${t.message ?: "未知错误"}")
            } finally {
                runCatching { verifyFile?.delete() }
                runCatching { exportSourceCopy?.delete() }
                // Recycling is safe here: encoding and verification are finished.
                runCatching { decoded?.recycle() }
                runCatching { processed?.base?.recycle() }
                runCatching { processed?.gainMap?.recycle() }
            }
        }
    }

    /**
     * XMP can hide extra timestamp/location/camera fields. To keep the
     * per-group privacy toggles honest, only carry source XMP across when all
     * three metadata groups are allowed.
     */
    private fun preserveSourceXmp(options: MetadataOptions): Boolean =
        options.preserveMetadata && options.preserveTime && options.preserveLocation && options.preserveCamera

    private fun writeVerifyTemp(bytes: ByteArray): File {
        val file = File(File(appContext.cacheDir, "work").apply { mkdirs() }, "verify_${System.nanoTime()}.jpg")
        file.writeBytes(bytes)
        return file
    }

    private fun saveToGallery(displayName: String, bytes: ByteArray): String {
        val resolver = appContext.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/HDR Studio")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.insert(collection, values) ?: error("无法在相册中创建文件")
        try {
            resolver.openOutputStream(uri)?.use { out ->
                out.write(bytes)
                out.flush()
            } ?: error("无法写入相册文件")
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } catch (t: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw t
        }
        return uri.toString()
    }

    private fun readLimited(resolver: android.content.ContentResolver, uri: Uri, limit: Int): ByteArray? {
        return resolver.openInputStream(uri)?.use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            var total = 0
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                total += n
                if (total > limit) error("文件过大（上限 ${limit / 1_000_000} MB）")
                out.write(buffer, 0, n)
            }
            out.toByteArray()
        }
    }

    private fun toast(message: String) {
        _messages.tryEmit(message)
    }

    override fun onCleared() {
        previewJob?.cancel()
        loadJob?.cancel()
        detectJob?.cancel()
        previewSource = null
        sourceFile = null
    }
}
