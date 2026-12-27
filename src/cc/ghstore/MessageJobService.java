package cc.ghstore;

import android.app.job.JobParameters;
import android.app.job.JobService;

/** 后台轮询定向消息，找到新通知时发系统通知。 */
public class MessageJobService extends JobService {
    @Override public boolean onStartJob(final JobParameters params) {
        new Thread(new Runnable() {
            public void run() {
                MessageNotifier.checkSync(MessageJobService.this);
                jobFinished(params, false);
            }
        }).start();
        return true;
    }
    @Override public boolean onStopJob(JobParameters params) { return false; }
}
