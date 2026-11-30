package pt.dudu.futebol;
import android.app.job.*;import android.content.*;import java.util.concurrent.*;
public class RefreshJob extends JobService {
 static final int PERIODIC=1001,NOW=1002;final ConcurrentHashMap<Integer,Future<?>> tasks=new ConcurrentHashMap<>();
 static JobScheduler scheduler(Context c){return (JobScheduler)c.getSystemService(JOB_SCHEDULER_SERVICE);}
 static void schedule(Context c){JobScheduler s=scheduler(c);JobInfo previous=s.getPendingJob(PERIODIC);if(previous==null||previous.getIntervalMillis()!=60*60000L)s.schedule(new JobInfo.Builder(PERIODIC,new ComponentName(c,RefreshJob.class)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPeriodic(60*60000L).setPersisted(true).setRequiresBatteryNotLow(true).build());}
 static void cancelPeriodic(Context c){scheduler(c).cancel(PERIODIC);}
 static void now(Context c){try{JobScheduler s=scheduler(c);if(s!=null&&s.getPendingJob(NOW)==null)s.schedule(new JobInfo.Builder(NOW,new ComponentName(c,RefreshJob.class)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setMinimumLatency(0).build());}catch(RuntimeException ex){android.util.Log.w("FutebolDudu","Refresh scheduling failed",ex);News.prefs(c).edit().putString("status:"+News.region(c),"Atualização indisponível — tente novamente").apply();News.notifyReaders();}}
 @Override public boolean onStartJob(JobParameters p){FutureTask<Void> f=new FutureTask<>(()->{String initial=News.region(getApplicationContext());try{News.refresh(getApplicationContext());}finally{if(!Thread.currentThread().isInterrupted()){tasks.remove(p.getJobId());jobFinished(p,false);if(!initial.equals(News.region(getApplicationContext())))new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(()->now(getApplicationContext()),1500);}}return null;});tasks.put(p.getJobId(),f);News.IO.execute(f);return true;}
 @Override public boolean onStopJob(JobParameters p){Future<?> f=tasks.remove(p.getJobId());if(f!=null)f.cancel(true);return true;}
}
