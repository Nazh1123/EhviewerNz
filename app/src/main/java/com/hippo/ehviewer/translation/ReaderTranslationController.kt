package com.hippo.ehviewer.translation

import android.view.View
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.hippo.android.resource.AttrResources
import com.hippo.ehviewer.R
import com.hippo.ehviewer.BuildConfig
import com.hippo.ehviewer.client.data.GalleryInfo
import com.hippo.ehviewer.gallery.GalleryProvider2
import com.hippo.ehviewer.widget.ReaderProgressLayout
import com.hippo.lib.image.Image
import java.io.File

/** Detachable reader controls and progress for an application-owned translation session. */
class ReaderTranslationController @JvmOverloads constructor(
    private val activity: AppCompatActivity,
    private val provider: GalleryProvider2,
    private val button: ImageButton,
    private val galleryInfo: GalleryInfo? = null,
    private val progressLayout: ReaderProgressLayout = ReaderProgressLayout(activity),
) : AutoCloseable {
    private val context = activity.applicationContext
    internal val session = TranslationTasks.acquire(context, provider, galleryInfo)
    private val activeOptions get() = session.activeOptions
    private val states get() = session.states
    private val timings get() = session.timings
    private val progressPanel = activity.findViewById<View>(R.id.translation_progress_panel)
    private val pageProgressBar = progressPanel?.findViewById<ProgressBar>(R.id.translation_page_progress_bar)
    private val progressBar = progressPanel?.findViewById<ProgressBar>(R.id.translation_progress_bar)
    private val resultStatus = progressPanel?.findViewById<TextView>(R.id.translation_result_status)
    private val pageProgress get() = session.pageProgress
    private val current get() = session.current
    private val enabled get() = session.enabled
    private val activeRequest get() = session.activePage
    private var closed = false
    private val resultChanged = Runnable { if (!closed) updateFloatingControl() }
    private val observer = object : GalleryTranslationSession.Reader {
        override val overlayLimit get() = provider.translationCacheBytes
        override fun pageProgressChanged() { if (!closed) updatePageProgress() }
        override fun changed() {
            if (!closed) {
                if (button.isSelected != enabled) updateUi()
                else {
                    updatePageProgress()
                    updateQueueProgress()
                }
            }
        }
        override fun hasTranslatedPage(page: Int) = provider.hasTranslatedPage(page)
        override fun display(page: Int, image: Image) = provider.setTranslationOverlay(page, image)
        override fun clearTranslations() = provider.clearTranslatedPages()
    }

    init {
        provider.addResultStateListener(resultChanged)
        session.attach(observer)
        button.setImageResource(R.drawable.v_translate_x24)
        button.setOnClickListener { toggle() }
        button.setOnLongClickListener { showMenu(current); true }
        progressPanel?.let { panel ->
            panel.setOnClickListener {
                if (!closed && (enabled || provider.isPreferExistingResults)) provider.toggleTranslationOverlay(current)
            }
        }
        updateUi()
    }

    fun onPageChanged(page: Int) {
        if (!closed) session.onPageChanged(page)
    }

    fun onPageReady(page: Int) {
        if (!closed && session.inWindow(page)) {
            updatePageProgress()
            updateQueueProgress()
            session.enqueue(page, false)
        }
    }

    fun onQuickSettingsPositionChanged(visible: Boolean, bottom: Float) {
        if (closed) return
        progressLayout.onQuickSettingsPositionChanged(visible, bottom)
    }

    fun onPageReload(page: Int) {
        // A refreshed source must never receive a result from its previous bytes.
        disable()
        session.invalidateResult(page)
        states.remove(page)
        timings.remove(page)
        provider.removeTranslatedPage(page)
    }

    @JvmOverloads fun pause(leavingGallery: Boolean = false) {
        if (!closed) {
            if (leavingGallery) session.detach(observer) else session.setBrowsing(false)
        }
    }

    fun resume() {
        if (!closed) session.setBrowsing(true)
    }

    fun isTranslating() = enabled
    fun resumeTranslation() { if (!enabled) enable() }

    fun toggle() {
        if (closed) return
        if (enabled) disable() else enable()
    }

    private fun enable(after: () -> Unit = {}) {
        if (closed) return
        com.hippo.ehviewer.gallery.ArchiveResultPermission.withAccess(activity, provider,
            session.settings.read().persistDownloaded, Runnable {
                if (!closed) {
                    if (!session.enable()) showSettings()
                    else { updateUi(); after() }
                }
            })
    }

    private fun disable() {
        session.disable()
        updateUi()
    }

    private fun isPageSettled(page: Int) = session.isPageSettled(page)

    private fun updateUi() {
        progressLayout.setTranslationEnabled(enabled && !closed)
        if (button.isSelected != enabled) provider.setShowTranslations(enabled)
        // textColorSecondary is a ColorStateList in reader themes, not a raw color.
        button.imageTintList = android.content.res.ColorStateList.valueOf(
            AttrResources.getAttrColor(activity,
                if (enabled) R.attr.drawableColorPrimary else android.R.attr.textColorSecondary))
        button.isSelected = enabled
        button.contentDescription = activity.getString(R.string.translation_accessibility,
            activity.getString(if (enabled) R.string.translation_enabled else R.string.translation_disabled))
        button.alpha = if (enabled) 1f else 0.65f
        updatePageProgress()
        updateQueueProgress()
    }

    private fun updatePageProgress() {
        updateFloatingControl()
        resultStatus?.apply {
            val message = when (states[current]) {
                R.string.translation_partial -> R.string.translation_partial_short
                R.string.translation_models_required -> R.string.translation_models_required_short
                else -> null
            }
            visibility = if (message == null) View.GONE else View.VISIBLE
            if (message != null) setText(message)
        }
        if (!enabled || closed || session.total == 0) return
        val active = activeRequest
        val page = active ?: session.firstUnsettled() ?: current
        // Between requests the next pending page keeps the distance indicator's meaning stable.
        val distance = current - page
        val showsDistance = distance in 1..2
        val maximum = if (showsDistance) 3 else 1000
        val value = if (showsDistance) distance else if (active != null) {
            // A running request owns its progress; browsing or restoring reader images cannot reset it.
            if (states[page] in listOf(R.string.translation_done, R.string.translation_partial, R.string.translation_no_text,
                    R.string.translation_animation)) 1000 else pageProgress.value
        } else if (isPageSettled(page) && states[page] !in listOf(R.string.translation_failed, R.string.translation_models_required)) 1000 else 0
        val direction = if (showsDistance) -1f else 1f
        val description = if (showsDistance)
            activity.getString(R.string.translation_progress_page_distance, distance)
        else activity.getString(R.string.translation_current_progress, page + 1, value / 10)
        pageProgressBar?.apply {
            if (max != maximum) max = maximum
            if (progress != value) setProgress(value, false)
            if (scaleX != direction) scaleX = direction
            if (contentDescription != description) contentDescription = description
        }
    }

    private fun updateFloatingControl() {
        val available = !closed && !enabled && provider.isPreferExistingResults && provider.hasTranslatedPage(current)
        progressLayout.setTranslationResultAvailable(available)
        if (available) {
            progressPanel?.contentDescription = activity.getString(if (provider.getTranslationOverlay(current) == null)
                R.string.reader_show_translation_result else R.string.reader_show_original)
        }
        progressPanel?.findViewById<View>(R.id.translation_progress_icon)?.alpha =
            if (available && provider.getTranslationOverlay(current) == null) .5f else 1f
    }

    private fun updateQueueProgress() {
        if (!enabled || closed) return
        // Count a fixed reading window. Advancing the worker must not shrink the range or reset the bar.
        val total = session.total
        if (total == 0) return
        val settled = session.queueCompleted()
        progressBar?.apply {
            if (max != total) max = total
            if (progress != settled) setProgress(settled, false)
            val description = activity.getString(R.string.translation_queue_progress, settled, total)
            if (contentDescription != description) contentDescription = description
        }
    }

    fun showMenu(page: Int) {
        if (closed) return
        val partial = states[page] == R.string.translation_partial
        val needsModels = states[page] == R.string.translation_models_required
        val importPosition = 4 + (if (BuildConfig.DEBUG) 1 else 0) + (if (needsModels) 1 else 0)
        val pageTitle = activity.getString(R.string.page_menu_title, page + 1)
        val title = "$pageTitle · ${activity.getString(R.string.settings_translation)}"
        AlertDialog.Builder(activity).setTitle(title)
            .setItems((listOf(
                activity.getString(if (enabled) R.string.translation_hide else R.string.translation_show),
                activity.getString(if (partial) R.string.translation_retry_missing else R.string.translation_retry),
                activity.getString(if (session.fullGallery) R.string.translation_stop_full else R.string.translation_full_gallery),
                activity.getString(R.string.translation_source),
            ) + (if (BuildConfig.DEBUG) listOf(activity.getString(R.string.translation_timings)) else emptyList()) +
                (if (needsModels) listOf(activity.getString(R.string.translation_settings)) else emptyList()) +
                activity.getString(R.string.result_import))
                .toTypedArray()) { _, which ->
                if (which == importPosition) {
                    com.hippo.ehviewer.gallery.GalleryResultImportDialog.show(activity, provider, galleryInfo)
                    return@setItems
                }
                if (needsModels && which == (if (BuildConfig.DEBUG) 5 else 4)) {
                    showSettings()
                    return@setItems
                }
                when (which) {
                    0 -> toggle()
                    1 -> {
                        if (partial) {
                            enable { session.enqueue(page, true, retryMissing = true) }
                        } else {
                            disable()
                            // Keep the last usable overlay visible until a successful replacement.
                            timings.remove(page)
                            enable { session.enqueue(page, true) }
                        }
                    }
                    3 -> showSourceLanguage()
                    4 -> {
                        val stats = timings[page]
                        val message = if (stats == null) activity.getString(R.string.translation_timings_unavailable)
                        else activity.getString(R.string.translation_timings_report,
                            stats.wallMs / 1000.0, stats.detectMs / 1000.0, stats.ocrMs / 1000.0,
                            stats.translateMs / 1000.0, stats.inpaintMs / 1000.0, stats.renderMs / 1000.0)
                        AlertDialog.Builder(activity).setTitle(R.string.translation_timings)
                            .setMessage(message).setPositiveButton(android.R.string.ok, null).show()
                    }
                    2 -> {
                        if (session.fullGallery) disable()
                        else {
                            enable { session.translateFullGallery() }
                        }
                    }
                }
            }.show()
    }

    private fun showSourceLanguage() {
        val configured = session.settings.read()
        val languages = TranslationLanguages.sources
        val locale = activity.resources.configuration.locales[0]
        val labels = languages.map {
            if (it == TranslationLanguages.AUTO_SOURCE) activity.getString(R.string.translation_source_auto)
            else TranslationLanguages.displayName(it, locale)
        }.toTypedArray()
        AlertDialog.Builder(activity).setTitle(R.string.translation_source)
            .setSingleChoiceItems(labels, languages.indexOf(configured.source)) { dialog, which ->
                val source = languages[which]
                val currentOptions = session.settings.read()
                if (source != currentOptions.source) {
                    val wasEnabled = enabled
                    val wasFullGallery = session.fullGallery
                    disable()
                    session.settings.save(currentOptions.copy(source = source))
                    if (wasEnabled) {
                        enable { if (wasFullGallery) session.translateFullGallery() }
                    }
                }
                dialog.dismiss()
            }.setNegativeButton(android.R.string.cancel, null).show()
    }

    private fun showSettings() {
        disable()
        activity.startActivity(android.content.Intent(activity, com.hippo.ehviewer.ui.SettingsActivity::class.java)
            .putExtra(com.hippo.ehviewer.ui.SettingsActivity.EXTRA_TRANSLATION, true))
    }

    override fun close() = close(true)

    fun close(leavingGallery: Boolean) {
        if (closed) return
        closed = true
        provider.removeResultStateListener(resultChanged)
        progressLayout.setTranslationResultAvailable(false)
        progressLayout.setTranslationEnabled(false)
        session.detach(observer, leavingGallery)
        if (!enabled && session.reader == null) TranslationTasks.release(session)
        progressPanel?.visibility = View.GONE
    }

    companion object {
        internal fun decodeBounded(file: File) = GalleryTranslationSession.decodeBounded(file)
    }
}
