package ve.cobrolab.app;
import android.app.job.*;
import android.content.*;
public class PaymentCleanupJob extends JobService {
    static void schedule(Context c){
        JobScheduler scheduler=c.getSystemService(JobScheduler.class);
        if(scheduler!=null)scheduler.schedule(new JobInfo.Builder(3001,new ComponentName(c,PaymentCleanupJob.class)).setPeriodic(86400000L).setPersisted(BuildConfig.AUTO_CAPTURE).build());
    }
    @Override public boolean onStartJob(JobParameters p){PaymentRepository r=PaymentRepository.get(this);r.worker.execute(()->{try{r.pruneNow();}finally{jobFinished(p,false);}});return true;}
    @Override public boolean onStopJob(JobParameters p){return true;}
}
