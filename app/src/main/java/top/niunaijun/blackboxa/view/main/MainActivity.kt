package top.niunaijun.blackboxa.view.main

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.net.VpnService
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.view.Gravity
import android.view.Menu
import android.view.MenuItem
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.viewpager2.widget.ViewPager2
import com.afollestad.materialdialogs.MaterialDialog
import com.afollestad.materialdialogs.input.input
import top.niunaijun.blackbox.BlackBoxCore
import top.niunaijun.blackboxa.R
import top.niunaijun.blackboxa.app.App
import top.niunaijun.blackboxa.app.AppManager
import top.niunaijun.blackboxa.databinding.ActivityMainBinding
import top.niunaijun.blackboxa.util.Resolution
import top.niunaijun.blackboxa.util.inflate
import top.niunaijun.blackboxa.view.apps.AppsFragment
import top.niunaijun.blackboxa.view.base.LoadingActivity
import top.niunaijun.blackboxa.view.fake.FakeManagerActivity
import top.niunaijun.blackboxa.view.list.ListActivity
import top.niunaijun.blackboxa.view.setting.SettingActivity
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : LoadingActivity() {

    private val viewBinding: ActivityMainBinding by inflate()
    private lateinit var mViewPagerAdapter: ViewPagerAdapter
    private val fragmentList = mutableListOf<AppsFragment>()
    private var currentUser = 0

    // ضع رابط قاعدة بيانات Firebase أو Cloudflare الخاص بك هنا:
    private val FIREBASE_DB_URL = "https://firebaseio.com"

    private var tvLicenseBadge: TextView? = null
    private var tvVcamStatus: TextView? = null

    companion object {
        private const val STORAGE_PERMISSION_REQUEST_CODE = 1001

        fun start(context: Context) {
            val intent = Intent(context, MainActivity::class.java)
            context.startActivity(intent)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        try {
            super.onCreate(savedInstanceState)
            try { BlackBoxCore.get().onBeforeMainActivityOnCreate(this) } catch (_: Exception) {}

            setContentView(viewBinding.root)
            initToolbar(viewBinding.toolbarLayout.toolbar, R.string.app_name)
            viewBinding.toolbarLayout.toolbar.setBackgroundColor(Color.parseColor("#131722"))

            injectGoldProBar()
            initViewPager()
            initFab()
            initToolbarSubTitle()
            checkStoragePermission()
            requestXiaomiAppsPermission()

            try { BlackBoxCore.get().onAfterMainActivityOnCreate(this) } catch (_: Exception) {}
        } catch (e: Exception) {
            showErrorDialog("Error: ${e.stackTraceToString().take(300)}")
        }
    }

    // بناء الشريط الأسود والذهبي برمجياً دون الحاجة لتعديل XML معقد
    private fun injectGoldProBar() {
        val rootGroup = viewBinding.root as? ViewGroup ?: return
        val proBar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#131722"))
            setPadding(36, 28, 36, 28)
        }

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        tvVcamStatus = TextView(this).apply {
            text = "🎥 الكاميرا الافتراضية: جاهزة"
            setTextColor(Color.parseColor("#F8FAFC"))
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        tvLicenseBadge = TextView(this).apply {
            text = "🔒 وضع المعاينة"
            setTextColor(Color.parseColor("#EAB308"))
            setBackgroundColor(Color.parseColor("#26EAB308"))
            setPadding(24, 10, 24, 10)
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setOnClickListener { if (!isProActivated()) showProActivationDialog() }
        }

        topRow.addView(tvVcamStatus)
        topRow.addView(tvLicenseBadge)
        proBar.addView(topRow)

        val pickBtn = TextView(this).apply {
            text = "📂 اختيار فيديو للكاميرا الافتراضية"
            setTextColor(Color.parseColor("#14120C"))
            setBackgroundColor(Color.parseColor("#EAB308"))
            gravity = Gravity.CENTER
            setPadding(20, 26, 20, 26)
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.topMargin = 24
            layoutParams = lp
            setOnClickListener {
                if (!isProActivated()) showProActivationDialog()
                else pickVcamVideoLauncher.launch("video/*")
            }
        }
        proBar.addView(pickBtn)

        // إضافة الشريط أسفل التولبار مباشرة
        val lpMain = ViewGroup.MarginLayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lpMain.topMargin = 160
        lpMain.leftMargin = 24
        lpMain.rightMargin = 24
        rootGroup.addView(proBar, lpMain)
        updateLicenseBadge()
    }
