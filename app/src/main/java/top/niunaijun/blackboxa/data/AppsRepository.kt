package top.niunaijun.blackboxa.data

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.util.Log
import android.webkit.URLUtil
import androidx.lifecycle.MutableLiveData
import top.niunaijun.blackbox.BlackBoxCore
import top.niunaijun.blackboxa.R
import top.niunaijun.blackboxa.app.App
import top.niunaijun.blackboxa.app.AppManager
import top.niunaijun.blackboxa.bean.AppInfo
import top.niunaijun.blackboxa.bean.InstalledAppBean
import top.niunaijun.blackboxa.util.getString

class AppsRepository {
    val TAG: String = "AppsRepository"
    private var mInstalledList = mutableListOf<AppInfo>()

    private fun safeLoadAppLabel(applicationInfo: ApplicationInfo): String {
        return try {
            App.getContext().packageManager.getApplicationLabel(applicationInfo).toString()
        } catch (e: Exception) {
            applicationInfo.packageName
        }
    }

    private fun safeLoadAppIcon(applicationInfo: ApplicationInfo): android.graphics.drawable.Drawable? {
        return try {
            App.getContext().packageManager.getApplicationIcon(applicationInfo)
        } catch (e: Exception) {
            null
        }
    }

    fun previewInstallList() {
        try {
            synchronized(mInstalledList) {
                val pm = App.getContext().packageManager
                val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
                    addCategory(Intent.CATEGORY_LAUNCHER)
                }
                val resolveInfos = pm.queryIntentActivities(mainIntent, 0)
                val installedList = mutableListOf<AppInfo>()
                val addedPkgs = HashSet<String>()

                for (resolveInfo in resolveInfos) {
                    try {
                        val pkg = resolveInfo.activityInfo.packageName
                        if (pkg == App.getContext().packageName || addedPkgs.contains(pkg)) continue
                        if (BlackBoxCore.get().isBlackBoxApp(pkg)) continue
                        addedPkgs.add(pkg)

                        val appInfo = pm.getApplicationInfo(pkg, 0)
                        val info = AppInfo(
                            safeLoadAppLabel(appInfo),
                            safeLoadAppIcon(appInfo),
                            pkg,
                            appInfo.sourceDir,
                            false
                        )
                        installedList.add(info)
                    } catch (e: Exception) {
                        Log.e(TAG, "Error processing app: ${e.message}")
                    }
                }
                this.mInstalledList.clear()
                this.mInstalledList.addAll(installedList)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error in previewInstallList: ${e.message}")
        }
    }

    fun getInstalledAppList(
        userID: Int,
        loadingLiveData: MutableLiveData<Boolean>,
        appsLiveData: MutableLiveData<List<InstalledAppBean>>
    ) {
        try {
            loadingLiveData.postValue(true)
            if (mInstalledList.isEmpty()) previewInstallList()
            synchronized(mInstalledList) {
                val blackBoxCore = BlackBoxCore.get()
                val newInstalledList = mInstalledList.map {
                    InstalledAppBean(
                        it.name,
                        it.icon,
                        it.packageName,
                        it.sourceDir,
                        blackBoxCore.isInstalled(it.packageName, userID)
                    )
                }
                appsLiveData.postValue(newInstalledList)
                loadingLiveData.postValue(false)
            }
        } catch (e: Exception) {
            loadingLiveData.postValue(false)
            appsLiveData.postValue(emptyList())
        }
    }

    fun getVmInstallList(userId: Int, appsLiveData: MutableLiveData<List<AppInfo>>) {
        try {
            val blackBoxCore = BlackBoxCore.get()
            val sortListData = AppManager.mRemarkSharedPreferences.getString("AppList$userId", "")
            val sortList = sortListData?.split(",")
            val applicationList = blackBoxCore.getInstalledApplications(0, userId) ?: emptyList()
            val appInfoList = mutableListOf<AppInfo>()

            val sortedApplicationList = if (!sortList.isNullOrEmpty()) {
                try { applicationList.sortedWith(AppsSortComparator(sortList)) } catch (_: Exception) { applicationList }
            } else applicationList

            for (applicationInfo in sortedApplicationList) {
                if (applicationInfo == null || applicationInfo.packageName.isNullOrBlank()) continue
                appInfoList.add(
                    AppInfo(
                        safeLoadAppLabel(applicationInfo),
                        safeLoadAppIcon(applicationInfo),
                        applicationInfo.packageName,
                        applicationInfo.sourceDir ?: "",
                        false
                    )
                )
            }
            appsLiveData.postValue(appInfoList)
        } catch (e: Exception) {
            appsLiveData.postValue(emptyList())
        }
    }

    fun installApk(source: String, userId: Int, resultLiveData: MutableLiveData<String>) {
        try {
            val blackBoxCore = BlackBoxCore.get()
            val installResult = if (source.startsWith("content://") || source.startsWith("file://")) {
                blackBoxCore.installPackageAsUser(Uri.parse(source), userId)
            } else {
                val res = blackBoxCore.installPackageAsUser(source, userId)
                if (!res.success) {
                    val appInfo = App.getContext().packageManager.getApplicationInfo(source, 0)
                    blackBoxCore.installPackageAsUser(appInfo.sourceDir, userId)
                } else {
                    res
                }
            }
            if (installResult.success) {
                updateAppSortList(userId, installResult.packageName, true)
                resultLiveData.postValue(getString(R.string.install_success))
            } else {
                resultLiveData.postValue(getString(R.string.install_fail, installResult.msg))
            }
            scanUser()
        } catch (e: Exception) {
            resultLiveData.postValue("Installation failed: ${e.message}")
        }
    }

    fun unInstall(packageName: String, userID: Int, resultLiveData: MutableLiveData<String>) {
        try {
            BlackBoxCore.get().uninstallPackageAsUser(packageName, userID)
            updateAppSortList(userID, packageName, false)
            scanUser()
            resultLiveData.postValue(getString(R.string.uninstall_success))
        } catch (e: Exception) {
            resultLiveData.postValue("Uninstallation failed: ${e.message}")
        }
    }

    fun launchApk(packageName: String, userId: Int, launchLiveData: MutableLiveData<Boolean>) {
        try {
            val result = BlackBoxCore.get().launchApk(packageName, userId)
            launchLiveData.postValue(result)
        } catch (e: Exception) {
            launchLiveData.postValue(false)
        }
    }

    fun clearApkData(packageName: String, userID: Int, resultLiveData: MutableLiveData<String>) {
        try {
            BlackBoxCore.get().clearPackage(packageName, userID)
            resultLiveData.postValue(getString(R.string.clear_success))
        } catch (e: Exception) {
            resultLiveData.postValue("Clear failed: ${e.message}")
        }
    }

    private fun scanUser() {
        try {
            val blackBoxCore = BlackBoxCore.get()
            val userList = blackBoxCore.users
            if (userList.isEmpty()) return
            val id = userList.last().id
            if (blackBoxCore.getInstalledApplications(0, id).isEmpty()) {
                blackBoxCore.deleteUser(id)
                AppManager.mRemarkSharedPreferences.edit().apply {
                    remove("Remark$id")
                    remove("AppList$id")
                    apply()
                }
                scanUser()
            }
        } catch (_: Exception) {}
    }

    private fun updateAppSortList(userID: Int, pkg: String, isAdd: Boolean) {
        try {
            val savedSortList = AppManager.mRemarkSharedPreferences.getString("AppList$userID", "")
            val sortList = linkedSetOf<String>()
            if (savedSortList != null) sortList.addAll(savedSortList.split(","))
            if (isAdd) sortList.add(pkg) else sortList.remove(pkg)
            AppManager.mRemarkSharedPreferences.edit().apply {
                putString("AppList$userID", sortList.joinToString(","))
                apply()
            }
        } catch (_: Exception) {}
    }

    fun updateApkOrder(userID: Int, dataList: List<AppInfo>) {
        try {
            AppManager.mRemarkSharedPreferences.edit().apply {
                putString("AppList$userID", dataList.joinToString(",") { it.packageName })
                apply()
            }
        } catch (_: Exception) {}
    }
}
