package io.github.picuncontrol.update

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context

/** Background update check about twice a day, only on a network connection. */
class UpdateJobService : JobService() {
  @Volatile private var worker: Thread? = null

  override fun onStartJob(params: JobParameters): Boolean {
    worker = Thread({
      val result = Updater.checkNow(applicationContext, prompt = true)
      if (result is UpdateState.Available) Updater.notifyAvailable(applicationContext, result.version)
      jobFinished(params, false)
    }, "picun-update-check").apply { start() }
    return true
  }

  override fun onStopJob(params: JobParameters): Boolean {
    worker?.interrupt()
    return true
  }

  companion object {
    private const val JOB_ID = 4201
    private const val PERIOD_MS = 12L * 60 * 60 * 1000

    fun schedule(context: Context) {
      val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
      if (scheduler.getPendingJob(JOB_ID) != null) return
      val job = JobInfo.Builder(JOB_ID, ComponentName(context, UpdateJobService::class.java))
        .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
        .setPeriodic(PERIOD_MS)
        .setPersisted(false)
        .build()
      runCatching { scheduler.schedule(job) }
    }

    fun cancel(context: Context) {
      context.getSystemService(JobScheduler::class.java)?.cancel(JOB_ID)
    }
  }
}
