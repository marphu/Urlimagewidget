package ru.zhjwrbq.widgetimage

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.bumptech.glide.Glide
import kotlin.math.roundToInt

class SettingsActivity : AppCompatActivity() {

    private lateinit var urlInput: EditText
    private lateinit var cropTopInput: EditText
    private lateinit var cropBottomInput: EditText
    private lateinit var cropLeftInput: EditText
    private lateinit var cropRightInput: EditText
    private lateinit var intervalGroup: RadioGroup
    private lateinit var colorInput: EditText
    private lateinit var sizeDisplay: TextView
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
        cropTopInput = findViewById(R.id.crop_top_input)
        cropBottomInput = findViewById(R.id.crop_bottom_input)
        cropLeftInput = findViewById(R.id.crop_left_input)
        cropRightInput = findViewById(R.id.crop_right_input)
        intervalGroup = findViewById(R.id.interval_group)
        colorInput = findViewById(R.id.color_input)
        sizeDisplay = findViewById(R.id.size_display)
        preview = findViewById(R.id.preview_image)
        previewContainer = findViewById(R.id.preview_container)

        // Загружаем текущие настройки в UI
        urlInput.setText(WidgetSettings.getUrl(this))
        colorInput.setText(formatColor(WidgetSettings.getBackgroundColor(this)))
        val savedCrop = WidgetSettings.getCropValues(this)
        cropTopInput.setText(savedCrop.top.toString())
        cropBottomInput.setText(savedCrop.bottom.toString())
        cropLeftInput.setText(savedCrop.left.toString())
        cropRightInput.setText(savedCrop.right.toString())
        intervalGroup.check(idForInterval(WidgetSettings.getUpdateIntervalMinutes(this)))

        // Автообновление превью при любом изменении (с небольшой задержкой)
        urlInput.addTextChangedListener(simpleWatcher { schedulePreview() })
        colorInput.addTextChangedListener(simpleWatcher { schedulePreview() })
        listOf(cropTopInput, cropBottomInput, cropLeftInput, cropRightInput)
            .forEach { it.addTextChangedListener(simpleWatcher { schedulePreview() }) }

        findViewById<Button>(R.id.save_button).setOnClickListener { saveAndApply() }

        updateSizeDisplay()
        schedulePreview()
    }

    override fun onResume() {
        super.onResume()
        // Размер виджета мог измениться, пока настройки были закрыты
        updateSizeDisplay()
    }

    private fun idForInterval(minutes: Long): Int =
        when (minutes) {
            15L -> R.id.interval_15
            30L -> R.id.interval_30
            60L -> R.id.interval_60
            180L -> R.id.interval_180
            360L -> R.id.interval_360
            720L -> R.id.interval_720
            else -> R.id.interval_1440
        }

    private fun getSelectedIntervalMinutes(): Long =
        when (intervalGroup.checkedRadioButtonId) {
            R.id.interval_15 -> 15L
            R.id.interval_30 -> 30L
            R.id.interval_60 -> 60L
            R.id.interval_180 -> 180L
            R.id.interval_360 -> 360L
            R.id.interval_720 -> 720L
            else -> 1440L
        }

    private fun simpleWatcher(after: () -> Unit): TextWatcher =
        object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) = after()
        }

    private fun EditText.cropValue(): Int =
        text.toString().trim().toIntOrNull()?.coerceAtLeast(0) ?: 0

    private fun currentCrop(): CropValues = CropValues(
        top = cropTopInput.cropValue(),
        bottom = cropBottomInput.cropValue(),
        left = cropLeftInput.cropValue(),
        right = cropRightInput.cropValue()
    )

    /** Показывает текущий размер поля картинки виджета (px и dp). */
    private fun updateSizeDisplay() {
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            sizeDisplay.text = "Размер поля картинки: неизвестен (откройте настройки через виджет)"
            return
        }
        val awm = AppWidgetManager.getInstance(this)
        val (w, h) = MyWidgetProvider.widgetFrameSizePx(this, awm, appWidgetId)
        val density = resources.displayMetrics.density
        sizeDisplay.text = String.format(
            "Размер поля картинки: %d×%d px (%d×%d dp)",
            w, h, (w / density).roundToInt(), (h / density).roundToInt()
        )
    }

    private fun schedulePreview() {
        previewHandler.removeCallbacks(previewRunnable)
        previewHandler.postDelayed(previewRunnable, 800)
    }

    private fun updatePreview() {
        val url = urlInput.text.toString().trim()
        if (url.isEmpty()) return

        val frameW = preview.width
        val frameH = preview.height
        if (frameW <= 0 || frameH <= 0) {
            // preview ещё не разметлен — повторим после следующего прохода layout
            preview.post { updatePreview() }
            return
        }

        val bgColor = parseColor(colorInput.text.toString())
        previewContainer.setBackgroundColor(bgColor)
        preview.setBackgroundColor(bgColor)

        // Превью прогоняем через тот же конвейер, что и виджет:
        // обрезка -> вписать с фоном -> растянуть до размера поля превью
        Glide.with(this)
            .asBitmap()
            .load(url)
            .transform(ImageProcessor.transformation(currentCrop(), frameW, frameH, bgColor))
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
        WidgetSettings.setCropValues(this, currentCrop())
        WidgetSettings.setUpdateIntervalMinutes(this, getSelectedIntervalMinutes())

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
