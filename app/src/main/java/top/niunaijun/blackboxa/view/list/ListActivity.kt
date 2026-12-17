package top.niunaijun.blackboxa.view.list

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.inputmethod.InputMethodManager
import androidx.activity.result.contract.ActivityResultContracts
import androidx.recyclerview.widget.LinearLayoutManager
import cbfg.rvadapter.RVAdapter
import com.ferfalk.simplesearchview.SimpleSearchView
import top.niunaijun.blackbox.BlackBoxCore
import top.niunaijun.blackboxa.R
import top.niunaijun.blackboxa.bean.InstalledAppBean
import top.niunaijun.blackboxa.databinding.ActivityListBinding
import top.niunaijun.blackboxa.util.inflate
import top.niunaijun.blackboxa.view.base.BaseActivity

class ListActivity : BaseActivity() {

    private val viewBinding: ActivityListBinding by inflate()
    private lateinit var mAdapter: RVAdapter<InstalledAppBean>
    private var appList: List<InstalledAppBean> = ArrayList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(viewBinding.root)

        initToolbar(viewBinding.toolbarLayout.toolbar, R.string.installed_app, true)

        mAdapter = RVAdapter<InstalledAppBean>(this, ListAdapter())
            .bind(viewBinding.recyclerView)
            .setItemClickListener { _, item, _ -> finishWithResult(item.packageName) }

        viewBinding.recyclerView.layoutManager = LinearLayoutManager(this)

        initSearchView()
        loadAllAppsInBackground()
    }

    private fun loadAllAppsInBackground() {
        viewBinding.stateView.showLoading()
        val userID = intent.getIntExtra("userID", 0)

        Thread {
            val result = mutableListOf<InstalledAppBean>()
            try {
                val pm = packageManager
                val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
                    addCategory(Intent.CATEGORY_LAUNCHER)
                }
                val resolveInfos = pm.queryIntentActivities(mainIntent, 0)
                val addedPkgs = HashSet<String>()
                val core = BlackBoxCore.get()

                for (info in resolveInfos) {
                    val pkg = info.activityInfo.packageName
                    if (pkg == packageName || addedPkgs.contains(pkg)) continue
                    addedPkgs.add(pkg)
                    try {
                        val appInfo = pm.getApplicationInfo(pkg, 0)
                        val label = info.loadLabel(pm).toString()
                        val icon = info.loadIcon(pm)
                        result.add(
                            InstalledAppBean(
                                label,
                                icon,
                                pkg,
                                appInfo.sourceDir,
                                core.isInstalled(pkg, userID)
                            )
                        )
                    } catch (_: Exception) {}
                }
            } catch (_: Exception) {}

            val sorted = result.sortedBy { it.name.lowercase() }
            runOnUiThread {
                if (!isFinishing && !isDestroyed) {
                    this.appList = sorted
                    mAdapter.setItems(sorted)
                    viewBinding.stateView.showContent()
                }
            }
        }.start()
    }

    private fun initSearchView() {
        viewBinding.searchView.setOnQueryTextListener(
            object : SimpleSearchView.OnQueryTextListener {
                override fun onQueryTextChange(newText: String): Boolean {
                    filterApp(newText)
                    return true
                }
                override fun onQueryTextCleared(): Boolean = true
                override fun onQueryTextSubmit(query: String): Boolean = true
            }
        )
    }

    private fun filterApp(newText: String) {
        val newList = this.appList.filter {
            it.name.contains(newText, true) || it.packageName.contains(newText, true)
        }
        mAdapter.setItems(newList)
    }

    private val openDocumentedResult =
        registerForActivityResult(ActivityResultContracts.GetContent()) {
            it?.run { finishWithResult(it.toString()) }
        }

    private fun finishWithResult(source: String) {
        intent.putExtra("source", source)
        setResult(Activity.RESULT_OK, intent)
        val imm: InputMethodManager = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        window.peekDecorView()?.run { imm.hideSoftInputFromWindow(windowToken, 0) }
        finish()
    }

    override fun onBackPressed() {
        if (viewBinding.searchView.isSearchOpen) {
            viewBinding.searchView.closeSearch()
        } else {
            super.onBackPressed()
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == R.id.list_choose) {
            openDocumentedResult.launch("application/vnd.android.package-archive")
        }
        return true
    }

    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        menuInflater.inflate(R.menu.menu_list, menu)
        val item = menu!!.findItem(R.id.list_search)
        viewBinding.searchView.setMenuItem(item)
        return true
    }

    companion object {
        fun start(context: Context) {
            val intent = Intent(context, ListActivity::class.java)
            context.startActivity(intent)
        }
    }
}
