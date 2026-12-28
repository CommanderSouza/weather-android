package local.weather.android

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import local.weather.core.Settings

/** Looks at the first place while nobody has the app open, so that Escale has a forecast, and warnings and rain are told. */
class LookJob : JobService() {
    private var scope: CoroutineScope? = null

    override fun onStartJob(params: JobParameters): Boolean {
        Station.init(this)
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default).also { own ->
            own.launch {
                try {
                    Station.lookAtFirst()?.let { (place, weather) -> News.afterLook(this@LookJob, Station.state.value, place, weather, now()) }
                } finally {
                    jobFinished(params, false)
                }
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        scope?.cancel()
        return true
    }

    companion object {
        fun plan(context: Context, settings: Settings) {
            val jobs = context.getSystemService(JobScheduler::class.java)
            if (settings.hours <= 0) return jobs.cancel(1)
            jobs.schedule(
                JobInfo.Builder(1, ComponentName(context, LookJob::class.java)).setPeriodic(settings.hours * 3_600_000L).setPersisted(true)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setRequiresBatteryNotLow(true).build(),
            )
        }

        /** After an update of the app or a first start; one that is waiting keeps its time. */
        fun keep(context: Context, settings: Settings) {
            if (context.getSystemService(JobScheduler::class.java).getPendingJob(1) == null) plan(context, settings)
        }
    }
}
