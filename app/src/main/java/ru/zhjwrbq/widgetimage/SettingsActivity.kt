package ru.zhjwrbq.widgetimage

import com.bumptech.glide.load.engine.DiskCacheStrategy
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.bumptech.glide.Glide
import kotlin.math.roundToInt

class SettingsActivity : AppCompatActivity() {

    private lateinit var urlInput: EditText
    private lateinit var intervalSpinner: Spinner
    private lateinit var cropTopInput: EditText
    private lateinit var cropBottomInput: EditText
    private lateinit var cropLeftInput: EditText
    private lateinit var cropRightInput: EditText
    private lateinit var stretchCheck: CheckBox
    private lateinit var colorInput: EditText
    private lateinit var sizeLabel: TextView
    private lateinit var preview: ImageView
    private lateinit var previewContainer: FrameLayout

    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID
    private var isConfigure: Boolean = false

    private val previewHandler = Handler(Looper.getMainLooper())
    private val previewRunnable = Runnable { updatePreview() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        // Определяем, запущены ли мы как configure-activity (при добавлении виджета)
        intent?.let {
            appWidgetId = it.getIntExtra(
                AppWidgetManager.EXTRA_APPWIDGET_ID,
                AppWidgetManager.INVALID_APPWIDGET_ID
            )
            isConfigure = appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID
        }
        // По умолчанию — CANCELED. Виджет добавится только если нажать «Сохранить»
        if (isConfigure) {
            setResult(RESULT_CANCELED)
        }

        urlInput = findViewById(R.id.url_input)
        intervalSpinner = findViewById(R.id.interval_spinner)
        cropTopInput = findViewById(R.id.crop_top_input)
        cropBottomInput = findViewById(R.id.crop_bottom_input)
        cropLeftInput = findViewById(R.id.crop_left_input)
        cropRightInput = findViewById(R.id.crop_right_input)
        stretchCheck = findViewById(R.id.stretch_check)
        colorInput = findViewById(R.id.color_input)
        sizeLabel = findViewById(R.id.size_label)
        preview = findViewById(R.id.preview_image)
        previewContainer = findViewById(R.id.preview_container)

        // Загружаем текущие настройки в UI
        urlInput.setText(WidgetSettings.getUrl(this))
        colorInput.setText(formatColor(WidgetSettings.getBackgroundColor(this)))

        val intervals = longArrayOf(15, 30, 60, 180, 360, 720, 1440)
        val adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_item,
            resources.getStringArray(R.array.interval_entries)
        )
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        intervalSpinner.adapter = adapter
        intervalSpinner.setSelection(
            intervals.indexOf(WidgetSettings.getUpdateIntervalMinutes(this)).coerceAtLeast(0)
        )

        cropTopInput.setText(WidgetSettings.getCropTop(this).toString())
        cropBottomInput.setText(WidgetSettings.getCropBottom(this).toString())
        cropLeftInput.setText(WidgetSettings.getCropLeft(this).toString())
        cropRightInput.setText(WidgetSettings.getCropRight(this).toString())
        stretchCheck.isChecked = WidgetSettings.isStretch(this)

        // Автообновление превью при любом изменении (с небольшой задержкой)
        urlInput.addTextChangedListener(simpleWatcher { schedulePreview() })
        colorInput.addTextChangedListener(simpleWatcher { schedulePreview() })
        cropTopInput.addTextChangedListener(simpleWatcher { schedulePreview() })
        cropBottomInput.addTextChangedListener(simpleWatcher { schedulePreview() })
        cropLeftInput.addTextChangedListener(simpleWatcher { schedulePreview() })
        cropRightInput.addTextChangedListener(simpleWatcher { schedulePreview() })
        stretchCheck.setOnCheckedChangeListener { _, _ -> schedulePreview() }
        intervalSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {}
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        findViewById<Button>(R.id.save_button).setOnClickListener { saveAndApply() }

        schedulePreview()
    }

    override fun onResume() {
        super.onResume()
        // Размеры сохраняются провайдером при каждом обновлении виджета
        updateSizeLabel()
    }

    private fun updateSizeLabel() {
        val widgetW = WidgetSettings.getWidgetWidthPx(this)
        val widgetH = WidgetSettings.getWidgetHeightPx(this)
        val frameW = WidgetSettings.getFrameWidthPx(this)
        val frameH = WidgetSettings.getFrameHeightPx(this)
        sizeLabel.text = if (widgetW > 0 && widgetH > 0 && frameW > 0 && frameH > 0) {
            getString(R.string.size_format, widgetW, widgetH, frameW, frameH)
        } else {
            getString(R.string.size_unknown)
        }
    }

    private fun simpleWatcher(after: () -> Unit): TextWatcher =
        object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) = after()
        }

    private fun parseCrop(input: EditText): Int =
        input.text.toString().trim().toIntOrNull()?.coerceAtLeast(0) ?: 0

    private fun schedulePreview() {
        previewHandler.removeCallbacks(previewRunnable)
        previewHandler.postDelayed(previewRunnable, 800)
    }

    private fun updatePreview() {
        val url = urlInput.text.toString().trim()
        if (url.isEmpty()) return

        val bgColor = parseColor(colorInput.text.toString())
        previewContainer.setBackgroundColor(bgColor)

        // Размер рамки — тот же, что использует виджет (сохранён провайдером).
        // Тогда превью и виджет выглядят одинаково: один конвейер, одни пропорции.
        val frameW = WidgetSettings.getFrameWidthPx(this)
        val frameH = WidgetSettings.getFrameHeightPx(this)
        if (frameW <= 0 || frameH <= 0) return // виджет ещё ни разу не обновлялся

        val containerW = previewContainer.width
        val containerH = previewContainer.height
        if (containerW == 0 || containerH == 0) {
            previewContainer.post { schedulePreview() }
            return
        }

        // Вписываем рамку с пропорциями поля виджета в область превью
        val aspect = frameW.toFloat() / frameH
        var pw = containerW
        var ph = (pw / aspect).roundToInt()
        if (ph > containerH) {
            ph = containerH
            pw = (ph * aspect).roundToInt()
        }
        preview.layoutParams = preview.layoutParams.apply {
            width = pw
            height = ph
        }
        preview.requestLayout()

        Glide.with(this)
            .asBitmap()
            .load(url)
            .transform(
                ImageProcessor.transformation(
                    parseCrop(cropTopInput),
                    parseCrop(cropBottomInput),
                    parseCrop(cropLeftInput),
                    parseCrop(cropRightInput),
                    pw, ph,
                    bgColor,
                    stretchCheck.isChecked
                )
            )
            .diskCacheStrategy(DiskCacheStrategy.NONE) // без кэша: URL может отдавать новую картинку
            .skipMemoryCache(true)
            .into(preview)
    }

    private fun saveAndApply() {
        val url = urlInput.text.toString().trim()
        if (url.isEmpty()) {
            Toast.makeText(this, "Введите URL", Toast.LENGTH_SHORT).show()
            return
        }

        WidgetSettings.setUrl(this, url)
        WidgetSettings.setBackgroundColor(this, parseColor(colorInput.text.toString()))
        WidgetSettings.setCrop(
            this,
            parseCrop(cropTopInput),
            parseCrop(cropBottomInput),
            parseCrop(cropLeftInput),
            parseCrop(cropRightInput)
        )
        WidgetSettings.setStretch(this, stretchCheck.isChecked)

        val intervals = longArrayOf(15, 30, 60, 180, 360, 720, 1440)
        WidgetSettings.setUpdateIntervalMinutes(this, intervals[intervalSpinner.selectedItemPosition])

        MyWidgetProvider.refreshAllWidgets(this)
        MyWidgetProvider.schedulePeriodicUpdate(this)

        // Возвращаем RESULT_OK, чтобы система добавила виджет (в режиме configure)
        if (isConfigure) {
            val resultValue = Intent().putExtra(
                AppWidgetManager.EXTRA_APPWIDGET_ID,
                appWidgetId
            )
            setResult(RESULT_OK, resultValue)
        }

        Toast.makeText(this, "Сохранено, виджет обновляется", Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun formatColor(color: Int): String =
        String.format("#%08X", color)

    private fun parseColor(input: String): Int {
        val cleaned = input.trim().removePrefix("#")
        return try {
            when (cleaned.length) {
                6 -> (0xFF000000.toInt() or cleaned.toLong(16).toInt())
                8 -> cleaned.toLong(16).toInt()
                else -> WidgetSettings.DEFAULT_BG_COLOR
            }
        } catch (e: NumberFormatException) {
            WidgetSettings.DEFAULT_BG_COLOR
        }
    }
}
