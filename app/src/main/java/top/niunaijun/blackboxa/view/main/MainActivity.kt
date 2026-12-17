package top.niunaijun.blackboxa.view.main

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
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
import java.net.URL

class MainActivity : LoadingActivity() {

    private val viewBinding: ActivityMainBinding by inflate()
    private lateinit var mViewPagerAdapter: ViewPagerAdapter
    private val fragmentList = mutableListOf<AppsFragment>()
    private var currentUser = 0

    private val CLOUDFLARE_WORKER_URL = "https://" + "curly-silence-2a8f.alihhhwte11.workers.dev"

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
            viewBinding.toolbarLayout.toolbar.setTitleTextColor(Color.parseColor("#EAB308"))
            viewBinding.toolbarLayout.toolbar.setSubtitleTextColor(Color.parseColor("#94A3B8"))

            injectGoldProBar()
            initViewPager()
            initFab()
            initToolbarSubTitle()
            checkStoragePermission()
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
} else {
    startService(Intent(this, top.niunaijun.blackboxa.service.FloatingVcamService::class.java))
}


            try { BlackBoxCore.get().onAfterMainActivityOnCreate(this) } catch (_: Exception) {}
        } catch (e: Exception) {
            showErrorDialog("Error: ${e.stackTraceToString().take(300)}")
        }
    }
    private fun injectGoldProBar() {
        val rootGroup = viewBinding.root as? ViewGroup ?: return
        rootGroup.setBackgroundColor(Color.parseColor("#090B10"))
        viewBinding.viewPager.setBackgroundColor(Color.parseColor("#090B10"))
        viewBinding.fab.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#EAB308"))

        val vpParams = viewBinding.viewPager.layoutParams as? ViewGroup.MarginLayoutParams
        vpParams?.topMargin = 360
        viewBinding.viewPager.layoutParams = vpParams

        val proBar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#131722"))
            setPadding(36, 24, 36, 24)
        }

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        tvVcamStatus = TextView(this).apply {
            text = "🎥 الكاميرا الافتراضية: جاهزة"
            setTextColor(Color.parseColor("#F8FAFC"))
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        tvLicenseBadge = TextView(this).apply {
            text = "🔒 وضع المعاينة"
            setTextColor(Color.parseColor("#EAB308"))
            setBackgroundColor(Color.parseColor("#26EAB308"))
            setPadding(20, 8, 20, 8)
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setOnClickListener { if (!isProActivated()) showProActivationDialog() }
        }

        topRow.addView(tvVcamStatus)
        topRow.addView(tvLicenseBadge)
        proBar.addView(topRow)

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            val lpRow = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lpRow.topMargin = 20
            layoutParams = lpRow
        }

        val pickBtn = TextView(this).apply {
            text = "📂 اختيار فيديو"
            setTextColor(Color.parseColor("#14120C"))
            setBackgroundColor(Color.parseColor("#EAB308"))
            gravity = Gravity.CENTER
            setPadding(16, 22, 16, 22)
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.3f)
            setOnClickListener {
                if (!isProActivated()) showProActivationDialog()
                else pickVcamVideoLauncher.launch("video/*")
            }
        }

        val settingsBtn = TextView(this).apply {
            text = "⚙️ إعدادات الكاميرا"
            setTextColor(Color.parseColor("#EAB308"))
            setBackgroundColor(Color.parseColor("#1E293B"))
            gravity = Gravity.CENTER
            setPadding(16, 22, 16, 22)
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            lp.marginStart = 16
            layoutParams = lp
            setOnClickListener {
                if (!isProActivated()) showProActivationDialog()
                else showCameraSettingsDialog()
            }
        }

        btnRow.addView(pickBtn)
        btnRow.addView(settingsBtn)
        proBar.addView(btnRow)

        val lpMain = ViewGroup.MarginLayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lpMain.topMargin = 160
        lpMain.leftMargin = 24
        lpMain.rightMargin = 24
        rootGroup.addView(proBar, lpMain)
        updateLicenseBadge()
    }

    private fun showCameraSettingsDialog() {
        val camDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM), "Camera1")
        if (!camDir.exists()) camDir.mkdirs()

        val disableFile = File(camDir, "disable.jpg")
        val soundFile = File(camDir, "no-silent.jpg")
        val toastFile = File(camDir, "no_toast.jpg")

        val options = arrayOf(
            if (disableFile.exists()) "🔴 الكاميرا الافتراضية: متوقفة (اضغط للتشغيل)" else "🟢 الكاميرا الافتراضية: تعمل (اضغط للإيقاف)",
            if (soundFile.exists()) "🔊 صوت الفيديو: مفعل (اضغط للكتم)" else "🔇 صوت الفيديو: مكتوم (اضغط للتفعيل)",
            if (toastFile.exists()) "🔕 إشعارات الكاميرا: مخفية (اضغط للإظهار)" else "🔔 إشعارات الكاميرا: ظاهرة (اضغط للإخفاء)"
        )

        android.app.AlertDialog.Builder(this)
            .setTitle("⚙️ إعدادات الكاميرا الافتراضية")
            .setItems(options) { _, index ->
                when (index) {
                    0 -> if (disableFile.exists()) disableFile.delete() else disableFile.createNewFile()
                    1 -> if (soundFile.exists()) soundFile.delete() else soundFile.createNewFile()
                    2 -> if (toastFile.exists()) toastFile.delete() else toastFile.createNewFile()
                }
                Toast.makeText(this@MainActivity, "✅ تم تحديث الإعداد!", Toast.LENGTH_SHORT).show()
            }
            .setPositiveButton("إغلاق", null)
            .show()
    }
    private fun isProActivated(): Boolean {
        return getSharedPreferences("pro_license", Context.MODE_PRIVATE).getBoolean("is_active", false)
    }

    private fun updateLicenseBadge() {
        if (isProActivated()) {
            tvLicenseBadge?.text = "👑 PRO مفعل"
            tvLicenseBadge?.setTextColor(Color.parseColor("#34D399"))
        } else {
            tvLicenseBadge?.text = "🔒 وضع المعاينة (اضغط للتفعيل)"
            tvLicenseBadge?.setTextColor(Color.parseColor("#EAB308"))
        }
    }

    private val pickVcamVideoLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            try {
                val camDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM), "Camera1")
                if (!camDir.exists()) camDir.mkdirs()
                val outFile = File(camDir, "virtual.mp4")
                contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(outFile).use { output -> input.copyTo(output) }
                }
                tvVcamStatus?.text = "🎥 الفيديو جاهز: ${outFile.name}"
                Toast.makeText(this, "✅ تم تعيين الفيديو للكاميرا الافتراضية!", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(this, "خطأ: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun showProActivationDialog() {
        MaterialDialog(this).show {
            title(text = "🔐 تفعيل النسخة الاحترافية")
            message(text = "أدخل كود التفعيل الخاص بك لفتح الاستنساخ والكاميرا الافتراضية (يعمل لجهاز واحد فقط):")
            input(hint = "أدخل الكود هنا...") { _, text ->
                val code = text.toString().trim().uppercase()
                if (code.isNotEmpty()) verifyCloudCode(code)
            }
            positiveButton(text = "تفعيل الآن")
            negativeButton(text = "إلغاء")
        }
    }

    private fun verifyCloudCode(code: String) {
        Toast.makeText(this, "جاري التحقق...", Toast.LENGTH_SHORT).show()
        val deviceId = Settings.Secure.getString(contentResolver, Settings.Secure.ANDROID_ID) ?: "UNKNOWN"
        val checkUrl = "$CLOUDFLARE_WORKER_URL/?action=verify&code=$code&device=$deviceId"
        Thread {
            try {
                val response = URL(checkUrl).readText().trim()
                if (response == "OK") {
                    getSharedPreferences("pro_license", Context.MODE_PRIVATE).edit {
                        putBoolean("is_active", true)
                    }
                    runOnUiThread {
                        updateLicenseBadge()
                        Toast.makeText(this, "🎉 تم تفعيل النسخة بنجاح!", Toast.LENGTH_LONG).show()
                    }
                } else if (response == "USED") {
                    runOnUiThread { Toast.makeText(this, "⚠️ هذا الكود مستخدم مسبقاً على جهاز آخر!", Toast.LENGTH_LONG).show() }
                } else {
                    runOnUiThread { Toast.makeText(this, "❌ كود التفعيل غير صحيح!", Toast.LENGTH_LONG).show() }
                }
            } catch (_: Exception) {
                runOnUiThread { Toast.makeText(this, "تعذر الاتصال بخادم التفعيل!", Toast.LENGTH_LONG).show() }
            }
        }.start()
    }

    override fun onResume() {
        super.onResume()
        checkStoragePermission()
        updateLicenseBadge()
    }

    private var storageDialog: MaterialDialog? = null

    private fun isStoragePermissionGranted(): Boolean {
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(this, android.Manifest.permission.WRITE_EXTERNAL_STORAGE) == android.content.pm.PackageManager.PERMISSION_GRANTED
        }
    }

    private fun checkStoragePermission() {
        try {
            if (isStoragePermissionGranted()) {
                storageDialog?.dismiss()
                storageDialog = null
                try { com.mundo.core.env.BEnvironment.load() } catch (_: Throwable) {}
                checkVpnPermission()
                return
            }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                showStoragePermissionDialog()
            } else {
                ActivityCompat.requestPermissions(this, arrayOf(android.Manifest.permission.READ_EXTERNAL_STORAGE, android.Manifest.permission.WRITE_EXTERNAL_STORAGE), STORAGE_PERMISSION_REQUEST_CODE)
            }
        } catch (_: Exception) {}
    }

    private fun showStoragePermissionDialog() {
        try {
            if (storageDialog?.isShowing == true) return
            storageDialog = MaterialDialog(this).show {
                title(text = "Storage Permission Required")
                message(text = "Please enable 'Allow access to manage all files' on the next screen.")
                positiveButton(text = "Grant Permission") {
                    try {
                        val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName"))
                        storagePermissionResult.launch(intent)
                    } catch (_: Exception) {}
                }
                cancelable(false)
            }
        } catch (_: Exception) {}
    }

    private val storagePermissionResult = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { checkStoragePermission() }
    private fun checkVpnPermission() {
        try {
            val vpnIntent = VpnService.prepare(this)
            if (vpnIntent != null) vpnPermissionResult.launch(vpnIntent)
        } catch (_: Exception) {}
    }
    private val vpnPermissionResult = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {}

    private fun showErrorDialog(message: String) {
        try {
            MaterialDialog(this).show {
                title(text = "Error")
                message(text = message)
                positiveButton(text = "OK") { finish() }
            }
        } catch (_: Exception) { finish() }
    }

    private fun initToolbarSubTitle() {
        viewBinding.toolbarLayout.toolbar.subtitle = "النسخة الاحترافية"
    }

    private fun initViewPager() {
        try {
            val userList = BlackBoxCore.get().users
            userList.forEach { fragmentList.add(AppsFragment.newInstance(it.id)) }
            currentUser = userList.firstOrNull()?.id ?: 0
            fragmentList.add(AppsFragment.newInstance(userList.size))

            mViewPagerAdapter = ViewPagerAdapter(this)
            mViewPagerAdapter.replaceData(fragmentList)
            viewBinding.viewPager.adapter = mViewPagerAdapter
            viewBinding.dotsIndicator.setViewPager2(viewBinding.viewPager)
            viewBinding.viewPager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
                override fun onPageSelected(position: Int) {
                    currentUser = fragmentList[position].userID
                    showFloatButton(true)
                }
            })
        } catch (_: Exception) {}
    }

    private fun initFab() {
        viewBinding.fab.setOnClickListener {
            if (!isProActivated()) {
                showProActivationDialog()
            } else {
                val userId = viewBinding.viewPager.currentItem
                val intent = Intent(this, ListActivity::class.java)
                intent.putExtra("userID", userId)
                apkPathResult.launch(intent)
            }
        }
    }

    fun showFloatButton(show: Boolean) {
        val tranY: Float = Resolution.convertDpToPixel(120F, App.getContext())
        if (show) viewBinding.fab.animate().translationY(0f).alpha(1f).setDuration(200L).start()
        else viewBinding.fab.animate().translationY(tranY).alpha(0f).setDuration(200L).start()
    }

    fun scanUser() {
        val userList = BlackBoxCore.get().users
        if (fragmentList.size == userList.size) fragmentList.add(AppsFragment.newInstance(fragmentList.size))
        else if (fragmentList.size > userList.size + 1) fragmentList.removeLast()
        mViewPagerAdapter.notifyDataSetChanged()
    }

    private val apkPathResult = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == RESULT_OK) {
            it.data?.let { data ->
                val userId = data.getIntExtra("userID", 0)
                val source = data.getStringExtra("source")
                if (source != null) fragmentList[userId].installApk(source)
            }
        }
    }

    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        menuInflater.inflate(R.menu.menu_main, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.main_setting -> SettingActivity.start(this)
            R.id.fake_location -> {
                if (!isProActivated()) showProActivationDialog()
                else startActivity(Intent(this, FakeManagerActivity::class.java).putExtra("userID", 0))
            }
        }
        return true
    }
}
    private fun isProActivated(): Boolean {
        return getSharedPreferences("pro_license", Context.MODE_PRIVATE).getBoolean("is_active", false)
    }

    private fun updateLicenseBadge() {
        if (isProActivated()) {
            tvLicenseBadge?.text = "👑 PRO مفعل"
            tvLicenseBadge?.setTextColor(Color.parseColor("#34D399"))
        } else {
            tvLicenseBadge?.text = "🔒 وضع المعاينة (اضغط للتفعيل)"
            tvLicenseBadge?.setTextColor(Color.parseColor("#EAB308"))
        }
    }

    private val pickVcamVideoLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            try {
                val camDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM), "Camera1")
                if (!camDir.exists()) camDir.mkdirs()
                val outFile = File(camDir, "virtual.mp4")
                contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(outFile).use { output -> input.copyTo(output) }
                }
                tvVcamStatus?.text = "🎥 الفيديو جاهز: ${outFile.name}"
                Toast.makeText(this, "✅ تم تعيين الفيديو للكاميرا الافتراضية!", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(this, "خطأ: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun showProActivationDialog() {
        MaterialDialog(this).show {
            title(text = "🔐 تفعيل النسخة الاحترافية")
            message(text = "أدخل كود التفعيل الخاص بك لفتح الاستنساخ والكاميرا الافتراضية (يعمل لجهاز واحد فقط):")
            input(hint = "أدخل الكود هنا...") { _, text ->
                val code = text.toString().trim().uppercase()
                if (code.isNotEmpty()) verifyCloudCode(code)
            }
            positiveButton(text = "تفعيل الآن")
            negativeButton(text = "إلغاء")
        }
    }

    private fun verifyCloudCode(code: String) {
        Toast.makeText(this, "جاري التحقق...", Toast.LENGTH_SHORT).show()
        val deviceId = Settings.Secure.getString(contentResolver, Settings.Secure.ANDROID_ID) ?: "UNKNOWN"
        val checkUrl = "$CLOUDFLARE_WORKER_URL/?action=verify&code=$code&device=$deviceId"
        Thread {
            try {
                val response = URL(checkUrl).readText().trim()
                if (response == "OK") {
                    getSharedPreferences("pro_license", Context.MODE_PRIVATE).edit {
                        putBoolean("is_active", true)
                    }
                    runOnUiThread {
                        updateLicenseBadge()
                        Toast.makeText(this, "🎉 تم تفعيل النسخة بنجاح!", Toast.LENGTH_LONG).show()
                    }
                } else if (response == "USED") {
                    runOnUiThread { Toast.makeText(this, "⚠️ هذا الكود مستخدم مسبقاً على جهاز آخر!", Toast.LENGTH_LONG).show() }
                } else {
                    runOnUiThread { Toast.makeText(this, "❌ كود التفعيل غير صحيح!", Toast.LENGTH_LONG).show() }
                }
            } catch (_: Exception) {
                runOnUiThread { Toast.makeText(this, "تعذر الاتصال بخادم التفعيل!", Toast.LENGTH_LONG).show() }
            }
        }.start()
    }

    override fun onResume() {
        super.onResume()
        checkStoragePermission()
        updateLicenseBadge()
    }

    private var storageDialog: MaterialDialog? = null

    private fun isStoragePermissionGranted(): Boolean {
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(this, android.Manifest.permission.WRITE_EXTERNAL_STORAGE) == android.content.pm.PackageManager.PERMISSION_GRANTED
        }
    }

    private fun checkStoragePermission() {
        try {
            if (isStoragePermissionGranted()) {
                storageDialog?.dismiss()
                storageDialog = null
                try { com.mundo.core.env.BEnvironment.load() } catch (_: Throwable) {}
                checkVpnPermission()
                return
            }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                showStoragePermissionDialog()
            } else {
                ActivityCompat.requestPermissions(this, arrayOf(android.Manifest.permission.READ_EXTERNAL_STORAGE, android.Manifest.permission.WRITE_EXTERNAL_STORAGE), STORAGE_PERMISSION_REQUEST_CODE)
            }
        } catch (_: Exception) {}
    }

    private fun showStoragePermissionDialog() {
        try {
            if (storageDialog?.isShowing == true) return
            storageDialog = MaterialDialog(this).show {
                title(text = "Storage Permission Required")
                message(text = "Please enable 'Allow access to manage all files' on the next screen.")
                positiveButton(text = "Grant Permission") {
                    try {
                        val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName"))
                        storagePermissionResult.launch(intent)
                    } catch (_: Exception) {}
                }
                cancelable(false)
            }
        } catch (_: Exception) {}
    }

    private val storagePermissionResult = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { checkStoragePermission() }
    private fun checkVpnPermission() {
        try {
            val vpnIntent = VpnService.prepare(this)
            if (vpnIntent != null) vpnPermissionResult.launch(vpnIntent)
        } catch (_: Exception) {}
    }
    private val vpnPermissionResult = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {}

    private fun showErrorDialog(message: String) {
        try {
            MaterialDialog(this).show {
                title(text = "Error")
                message(text = message)
                positiveButton(text = "OK") { finish() }
            }
        } catch (_: Exception) { finish() }
    }

    private fun initToolbarSubTitle() {
        viewBinding.toolbarLayout.toolbar.subtitle = "النسخة الاحترافية"
    }

    private fun initViewPager() {
        try {
            val userList = BlackBoxCore.get().users
            userList.forEach { fragmentList.add(AppsFragment.newInstance(it.id)) }
            currentUser = userList.firstOrNull()?.id ?: 0
            fragmentList.add(AppsFragment.newInstance(userList.size))

            mViewPagerAdapter = ViewPagerAdapter(this)
            mViewPagerAdapter.replaceData(fragmentList)
            viewBinding.viewPager.adapter = mViewPagerAdapter
            viewBinding.dotsIndicator.setViewPager2(viewBinding.viewPager)
            viewBinding.viewPager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
                override fun onPageSelected(position: Int) {
                    currentUser = fragmentList[position].userID
                    showFloatButton(true)
                }
            })
        } catch (_: Exception) {}
    }

    private fun initFab() {
        viewBinding.fab.setOnClickListener {
            if (!isProActivated()) {
                showProActivationDialog()
            } else {
                showFastAppPickerDialog()
            }
        }
    }

    fun showFloatButton(show: Boolean) {
        val tranY: Float = Resolution.convertDpToPixel(120F, App.getContext())
        if (show) viewBinding.fab.animate().translationY(0f).alpha(1f).setDuration(200L).start()
        else viewBinding.fab.animate().translationY(tranY).alpha(0f).setDuration(200L).start()
    }

    fun scanUser() {
        val userList = BlackBoxCore.get().users
        if (fragmentList.size == userList.size) fragmentList.add(AppsFragment.newInstance(fragmentList.size))
        else if (fragmentList.size > userList.size + 1) fragmentList.removeLast()
        mViewPagerAdapter.notifyDataSetChanged()
    }

        private val apkPathResult = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == RESULT_OK) {
            it.data?.let { data ->
                val userId = data.getIntExtra("userID", 0)
                val source = data.getStringExtra("source")
                if (source != null) fragmentList[userId].installApk(source)
            }
        }
    }

    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        menuInflater.inflate(R.menu.menu_main, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.main_setting -> SettingActivity.start(this)
            R.id.fake_location -> {
                if (!isProActivated()) showProActivationDialog()
                else startActivity(Intent(this, FakeManagerActivity::class.java).putExtra("userID", 0))
            }
        }
        return true
    }
}
