package com.tomer.draw

import android.app.Application
import android.content.Context
import android.os.StrictMode
import com.tomer.draw.utils.AppLanguage

/**
 * DrawEverywhere
 * Created by Tomer Rosenfeld on 7/28/17.
 */
class DrawApp : Application() {
	override fun attachBaseContext(base: Context) {
		super.attachBaseContext(AppLanguage.wrap(base))
	}

	override fun onCreate() {
		super.onCreate()
		val vmpolicyBuilder = StrictMode.VmPolicy.Builder()
		StrictMode.setVmPolicy(vmpolicyBuilder.build())
	}
}
