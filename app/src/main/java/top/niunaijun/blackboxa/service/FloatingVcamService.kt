package top.niunaijun.blackboxa.service

import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.io.File

class FloatingVcamService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var floatingLayout: LinearLayout
    private var isExpanded = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        val camDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM), "Camera1")
        if (!camDir.exists()) camDir.mkdirs()
        val disableFile = File(camDir, "disable.jpg")
        val soundFile = File(camDir, "no-silent.jpg")

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 40
            y = 300
        }

        floatingLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E6131722"))
                cornerRadius = 60f
                setStroke(3, Color.parseColor("#EAB308"))
            }
            setPadding(18, 14, 18, 14)
        }

        // الدائرة الرئيسية (أيقونة الكاميرا الذهبية)
        val mainBubble = TextView(this).apply {
            text = "🎥"
            textSize = 20f
            gravity = Gravity.CENTER
            setPadding(10, 6, 10, 6)
        }

        // حاوية الأزرار المخفية (تظهر عند الضغط على الدائرة)
        val controlsBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            visibility = View.GONE
        }

        // زر التشغيل والإيقاف
        val btnToggleCam = TextView(this).apply {
            text = if (disableFile.exists()) "▶️ تشغيل" else "⏸️ إيقاف"
            setTextColor(Color.parseColor("#EAB308"))
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setPadding(20, 10, 20, 10)
            setOnClickListener {
                if (disableFile.exists()) {
                    disableFile.delete()
                    text = "⏸️ إيقاف"
                    Toast.makeText(context, "🟢 تم تشغيل الكاميرا الافتراضية", Toast.LENGTH_SHORT).show()
                } else {
                    disableFile.createNewFile()
                    text = "▶️ تشغيل"
                    Toast.makeText(context, "🔴 تم إيقاف الكاميرا الافتراضية", Toast.LENGTH_SHORT).show()
                }
            }
        }

        // زر الصوت والكتم
        val btnToggleSound = TextView(this).apply {
            text = if (soundFile.exists()) "🔊 صوت" else "🔇 صامت"
            setTextColor(Color.parseColor("#F8FAFC"))
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setPadding(20, 10, 20, 10)
            setOnClickListener {
                if (soundFile.exists()) {
                    soundFile.delete()
                    text = "🔇 صامت"
                    Toast.makeText(context, "🔇 تم كتم صوت الفيديو", Toast.LENGTH_SHORT).show()
                } else {
                    soundFile.createNewFile()
                    text = "🔊 صوت"
                    Toast.makeText(context, "🔊 تم تفعيل صوت الفيديو", Toast.LENGTH_SHORT).show()
                }
            }
        }

        controlsBox.addView(btnToggleCam)
        controlsBox.addView(btnToggleSound)
        floatingLayout.addView(mainBubble)
        floatingLayout.addView(controlsBox)

        // دعم السحب والضغط على الدائرة
        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f

        mainBubble.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initialX + (event.rawX - initialTouchX).toInt()
                    params.y = initialY + (event.rawY - initialTouchY).toInt()
                    windowManager.updateViewLayout(floatingLayout, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val moved = Math.abs(event.rawX - initialTouchX) > 10 || Math.abs(event.rawY - initialTouchY) > 10
                    if (!moved) {
                        isExpanded = !isExpanded
                        controlsBox.visibility = if (isExpanded) View.VISIBLE else View.GONE
                    }
                    true
                }
                else -> false
            }
        }

        windowManager.addView(floatingLayout, params)
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::floatingLayout.isInitialized) windowManager.removeView(floatingLayout)
    }
}
