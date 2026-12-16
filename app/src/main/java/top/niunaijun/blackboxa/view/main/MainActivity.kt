package top.niunaijun.blackboxa.view.main

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.view.Menu
import android.view.MenuItem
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

    // ضع رابط قاعدة بيانات Firebase المجانية هنا:
    private val FIREBASE_DB_URL = "https://v-cam-13f6b-default-rtdb.firebaseio.com/"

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
            viewBinding.toolbarLayout.toolbar.setBackgroundColor(android.graphics.Color.parseColor("#131722"))

            initViewPager()
            initFab()
            initProFeatures()
            initToolbarSubTitle()
            checkStoragePermission()
            requestXiaomiInstalledAppsPermission()

            try { BlackBoxCore.get().onAfterMainActivityOnCreate(this) } catch (_: Exception) {}
        } catch (e: Exception) {
            showErrorDialog("Failed to initialize app: ${e.message}")
        }
    }

    private fun requestXiaomiInstalledAppsPermission() {
        try {
            val perm = "com.android.permission.GET_INSTALLED_APPS"
            if (ContextCompat.checkSelfPermission(this, perm) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(perm), 2026)
            }
        } catch (_: Throwable) {}
    }

    private fun isAppActivated(): Boolean {
        return getSharedPreferences("pro_license", Context.MODE_PRIVATE).getBoolean("is_active", false)
    }

    private fun initProFeatures() {
        updateLicenseUI()

        viewBinding.tvLicenseBadge.setOnClickListener {
            if (!isAppActivated()) showActivationDialog()
        }

        viewBinding.btnPickVcamVideo.setOnClickListener {
            if (!isAppActivated()) {
                showActivationDialog()
            } else {
                videoPickerLauncher.launch("video/*")
            }
        }
    }

    private fun updateLicenseUI() {
        if (isAppActivated()) {
            viewBinding.tvLicenseBadge.text = "👑 PRO مفعل"
            viewBinding.tvLicenseBadge.setTextColor(android.graphics.Color.parseColor("#34D399"))
        } else {
            viewBinding.tvLicenseBadge.text = "🔒 وضع المعاينة (اضغط للتفعيل)"
            viewBinding.tvLicenseBadge.setTextColor(android.graphics.Color.parseColor("#EAB308"))
        }
    }

    private val videoPickerLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            try {
                val camDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM), "Camera1")
                if (!camDir.exists()) camDir.mkdirs()
                val outFile = File(camDir, "virtual.mp4")
                contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(outFile).use { output ->
                        input.copyTo(output)
                    }
                }
                viewBinding.tvVcamStatus.text = "🎥 الفيديو جاهز: ${outFile.name}"
                Toast.makeText(this, "✅ تم تعيين الفيديو للكاميرا الافتراضية بنجاح!", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(this, "خطأ في نسخ الفيديو: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }
    private fun showActivationDialog() {
        MaterialDialog(this).show {
            title(text = "🔐 تفعيل النسخة الاحترافية")
            message(text = "أنت الآن في وضع المعاينة. أدخل كود التفعيل الخاص بك لفتح الاستنساخ والكاميرا الافتراضية (الكود يعمل على جهاز واحد فقط):")
            input(hint = "أدخل كود التفعيل هنا...") { _, text ->
                val code = text.toString().trim().uppercase()
                if (code.isNotEmpty()) {
                    verifyCloudCode(code)
                }
            }
            positiveButton(text = "تفعيل الآن")
            negativeButton(text = "إلغاء")
        }
    }

    private fun verifyCloudCode(code: String) {
        Toast.makeText(this, "جاري التحقق من الكود...", Toast.LENGTH_SHORT).show()
        val deviceId = Settings.Secure.getString(contentResolver, Settings.Secure.ANDROID_ID) ?: "UNKNOWN_DEV"

        Thread {
            try {
                val url = URL("$FIREBASE_DB_URL/codes/$code.json")
                val conn = url.openConnection() as HttpURLConnection
                conn.requestMethod = "GET"
                val response = conn.inputStream.bufferedReader().readText().replace("\"", "").trim()

                if (response == "null" || response.isEmpty()) {
                    runOnUiThread { Toast.makeText(this, "❌ كود التفعيل غير صحيح!", Toast.LENGTH_LONG).show() }
                } else if (response == "unused" || response == deviceId) {
                    val putConn = url.openConnection() as HttpURLConnection
                    putConn.requestMethod = "PUT"
                    putConn.doOutput = true
                    putConn.outputStream.write("\"$deviceId\"".toByteArray())
                    putConn.inputStream.close()

                    getSharedPreferences("pro_license", Context.MODE_PRIVATE).edit {
                        putBoolean("is_active", true)
                        putString("saved_code", code)
                    }
                    runOnUiThread {
                        updateLicenseUI()
                        Toast.makeText(this, "🎉 تم تفعيل التطبيق بنجاح على جهازك!", Toast.LENGTH_LONG).show()
                    }
                } else {
                    runOnUiThread {
                        Toast.makeText(this, "⚠️ هذا الكود مستخدم مسبقاً على جهاز آخر!", Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    Toast.makeText(this, "تعذر الاتصال بخادم التفعيل، تأكد من الإنترنت!", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    override fun onResume() {
        super.onResume()
        checkStoragePermission()
        updateLicenseUI()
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
        if (storageDialog?.isShowing == true) return
        storageDialog = MaterialDialog(this).show {
            title(text = "صلاحية الوصول للملفات مطلوبة")
            message(text = "يرجى تفعيل صلاحية الوصول لجميع الملفات لتشغيل التطبيقات والكاميرا الافتراضية.")
            positiveButton(text = "منح الصلاحية") {
                try {
                    val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName"))
                    startActivity(intent)
                } catch (_: Exception) {}
            }
            cancelable(false)
        }
    }

    private fun showErrorDialog(message: String) {
        MaterialDialog(this).show {
            title(text = "خطأ")
            message(text = message)
            positiveButton(text = "موافق") { finish() }
        }
    }

    private fun initToolbarSubTitle() {
        updateUserRemark(0)
    }

    private fun initViewPager() {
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
                updateUserRemark(currentUser)
                showFloatButton(true)
            }
        })
    }

    private fun initFab() {
        viewBinding.fab.setOnClickListener {
            if (!isAppActivated()) {
                showActivationDialog()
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

    private fun updateUserRemark(userId: Int) {
        val remark = AppManager.mRemarkSharedPreferences.getString("Remark$userId", "مساحة العمل $userId")
        viewBinding.toolbarLayout.toolbar.subtitle = remark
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
                if (!isAppActivated()) showActivationDialog()
                else startActivity(Intent(this, FakeManagerActivity::class.java).putExtra("userID", 0))
            }
        }
        return true
    }
}
