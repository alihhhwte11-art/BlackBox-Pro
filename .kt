package top.niunaijun.blackboxa.view.list

import android.content.Intent
import androidx.lifecycle.MutableLiveData
import top.niunaijun.blackboxa.app.App
import top.niunaijun.blackboxa.bean.InstalledAppBean
import top.niunaijun.blackboxa.data.AppsRepository
import top.niunaijun.blackboxa.view.base.BaseViewModel

class ListViewModel(private val repo: AppsRepository) : BaseViewModel() {

    val appsLiveData = MutableLiveData<List<InstalledAppBean>>()
    val loadingLiveData = MutableLiveData<Boolean>()

    fun previewInstalledList() {
        launchOnUI { repo.previewInstallList() }
    }

    fun getInstallAppList(userID: Int) {
        launchOnUI {
            loadingLiveData.postValue(true)
            try {
                val pm = App.getContext().packageManager
                val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
                    addCategory(Intent.CATEGORY_LAUNCHER)
                }
                val resolveInfos = pm.queryIntentActivities(mainIntent, 0)
                val list = mutableListOf<InstalledAppBean>()
                val addedPkgs = HashSet<String>()

                for (info in resolveInfos) {
                    val pkg = info.activityInfo.packageName
                    if (pkg == App.getContext().packageName || addedPkgs.contains(pkg)) continue
                    addedPkgs.add(pkg)
                    val appInfo = pm.getApplicationInfo(pkg, 0)
                    val label = pm.getApplicationLabel(appInfo).toString()
                    val icon = pm.getApplicationIcon(appInfo)
                    list.add(InstalledAppBean(label, icon, pkg, appInfo.sourceDir, false))
                }
                appsLiveData.postValue(list)
            } catch (e: Exception) {
                repo.getInstalledAppList(userID, loadingLiveData, appsLiveData)
            } finally {
                loadingLiveData.postValue(false)
            }
        }
    }
}
