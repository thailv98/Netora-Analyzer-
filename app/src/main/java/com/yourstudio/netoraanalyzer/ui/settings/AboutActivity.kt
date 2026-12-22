package com.yourstudio.netoraanalyzer.ui.settings

import android.os.Bundle
import android.widget.TextView
import com.yourstudio.netoraanalyzer.R
import com.yourstudio.netoraanalyzer.base.BaseActivity

class AboutActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_about)
        setupToolbar(R.string.title_about)
        val version = packageManager.getPackageInfo(packageName, 0).versionName
        findViewById<TextView>(R.id.txtVersion).text = getString(R.string.about_version, version)
    }
}
