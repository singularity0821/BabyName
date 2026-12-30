package fr.hnit.babyname

import android.app.Application
import com.google.android.material.color.DynamicColors

class BabyNameApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        DynamicColors.applyToActivitiesIfAvailable(this)
        NameMeaningDatabase.preload(this)
    }
}
