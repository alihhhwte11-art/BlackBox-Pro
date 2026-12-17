package top.niunaijun.blackboxa.view.main

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.net.VpnService
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.util.Log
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

    // ضع رابط قاعدة بيانات Firebase أو Cloudflare الخاص بك هنا:
    private val FIREBASE_DB_URL = "https://firebaseio.com"

    companion object {
        private const val TAG = "MainActivity"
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
            initViewPager()
            initFab()
            initToolbarSubTitle()
            checkStoragePermission()
            setupProControlBar()

            try { BlackBoxCore.get().onAfterMainActivityOnCreate(this) } catch (_: Exception) {}
        } catch (e: Exception) {
            Log.e(TAG, "Critical error in onCreate: ${e.message}")
            showErrorDialog("Failed to initialize app: ${e.message}")
        }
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
                positiveButton(text = "Grant Permission") { openAllFilesAccessSettings() }
                negativeButton(text = "Exit") { finishAffinity() }
                cancelable(false)
            }
        } catch (_: Exception) { openAllFilesAccessSettings() }
    }

    private fun openAllFilesAccessSettings() {
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName"))
                storagePermissionResult.launch(intent)
            }
        } catch (_: Exception) {}
    }

    private val storagePermissionResult = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        checkStoragePermission()
    }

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
        updateUserRemark(0)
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
                    super.onPageSelected(position)
                    currentUser = fragmentList[position].userID
                    updateUserRemark(currentUser)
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

    private fun updateUserRemark(userId: Int) {
        val remark = AppManager.mRemarkSharedPreferences.getString("Remark$userId", "User $userId") ?: "User $userId"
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
                if (!isProActivated()) showProActivationDialog()
                else startActivity(Intent(this, FakeManagerActivity::class.java).putExtra("userID", 0))
            }
        }
        return true
    }

    // --- إضافات النسخة الاحترافية (التفعيل + اختيار الفيديو + إذن شاومي) ---
    private fun setupProControlBar() {
        try {
            val perm = "com.android.permission.GET_INSTALLED_APPS"
            if (ContextCompat.checkSelfPermission(this, perm) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(perm), 2026)
            }
        } catch (_: Throwable) {}

        updateLicenseBadge()
        viewBinding.tvLicenseBadge.setOnClickListener {
            if (!isProActivated()) showProActivationDialog()
        }
        viewBinding.btnPickVcamVideo.setOnClickListener {
            if (!isProActivated()) showProActivationDialog()
            else pickVcamVideoLauncher.launch("video/*")
        }
    }

    private fun isProActivated(): Boolean {
        return getSharedPreferences("pro_license", Context.MODE_PRIVATE).getBoolean("is_active", false)
    }

    private fun updateLicenseBadge() {
        try {
            if (isProActivated()) {
                viewBinding.tvLicenseBadge.text = "👑 PRO مفعل"
                viewBinding.tvLicenseBadge.setTextColor(android.graphics.Color.parseColor("#34D399"))
            } else {
                viewBinding.tvLicenseBadge.text = "🔒 وضع المعاينة (اضغط للتفعيل)"
                viewBinding.tvLicenseBadge.setTextColor(android.graphics.Color.parseColor("#EAB308"))
            }
        } catch (_: Throwable) {}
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
                viewBinding.tvVcamStatus.text = "🎥 الفيديو جاهز: ${outFile.name}"
                Toast.makeText(this, "✅ تم تعيين الفيديو للكاميرا الافتراضية!", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(this, "خطأ: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun showProActivationDialog() {
        MaterialDialog(this).show {
            title(text = "🔐 تفعيل النسخة الاحترافية")
            message(text = "أدخل كود التفعيل الخاص بك لفتح الاستنساخ والكاميرا الافتراضية (الكود يعمل على جهاز واحد فقط):")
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
        Thread {
            try {
                val url = URL("$FIREBASE_DB_URL/codes/$code.json")
                val conn = url.openConnection() as HttpURLConnection
                conn.requestMethod = "GET"
                val response = conn.inputStream.bufferedReader().readText().replace("\"", "").trim()
                if (response == "unused" || response == deviceId) {
                    val putConn = url.openConnection() as HttpURLConnection
                    putConn.requestMethod = "PUT"
                    putConn.doOutput = true
                    putConn.outputStream.write("\"$deviceId\"".toByteArray())
                    putConn.inputStream.close()
                    getSharedPreferences("pro_license", Context.MODE_PRIVATE).edit {
                        putBoolean("is_active", true)
                    }
                    runOnUiThread {
                        updateLicenseBadge()
                        Toast.makeText(this, "🎉 تم تفعيل النسخة بنجاح!", Toast.LENGTH_LONG).show()
                    }
                } else {
                    runOnUiThread { Toast.makeText(this, "❌ الكود غير صحيح أو مستخدم مسبقاً!", Toast.LENGTH_LONG).show() }
                }
            } catch (_: Exception) {
                runOnUiThread { Toast.makeText(this, "تعذر الاتصال بخادم التفعيل!", Toast.LENGTH_LONG).show() }
            }
        }.start()
    }
}
